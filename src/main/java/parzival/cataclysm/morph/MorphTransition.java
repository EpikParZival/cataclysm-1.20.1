package parzival.cataclysm.morph;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.MathHelper;

/**
 * A form changing into another form, over time.
 *
 * <h2>Why this is a state and not an animation</h2>
 * <p>Changing form used to be a cut: {@code MorphManager.apply} swapped the state, the box was
 * rebuilt, and the next frame drew a different body. Playing an effect over the top of that would
 * still be a cut with decoration on it — the body would already have changed before the first
 * particle drew. A transformation that reads as one has to be a period the player is <em>in</em>,
 * with the swap happening inside it rather than before it.</p>
 *
 * <h2>The swap is a single tick, at the midpoint</h2>
 * <p>Before it the player is mechanically the {@link #from} form; after it, the {@link #to} form.
 * Hitbox, eye height, traits and pace all change together on that one tick, so there is never a
 * frame where the mechanics disagree with themselves — and it is the tick least likely to be
 * noticed, because by then roughly half the old body has dissolved and half the new one has
 * arrived.</p>
 *
 * <h2>It travels as a start, not as a stream</h2>
 * <p>The packet carries {@code (from, to, duration)} once and nothing per tick. Both sides then
 * count their own ticks, which is the same reasoning the Bloodspark chain uses: a value both ends
 * can derive is not worth twenty packets per viewer to send. {@link #advance()} is called once per
 * tick on each side and {@link #progress(float)} interpolates for the draw.</p>
 *
 * <p>Held on {@link MorphHolder} beside the form, for the reason the form is held there: the size
 * and eye-height hooks are common code running on both sides, so both write the same field and the
 * hooks just read it.</p>
 *
 * <p>Never null; a player who is not transforming holds {@link #NONE}.</p>
 */
public final class MorphTransition {

    /** A player's height, the fallback for forms that declare none — player forms and {@code NONE}. */
    public static final float PLAYER_HEIGHT = 1.8F;

    /**
     * Extra reach beyond the taller hitbox, in blocks, so the sweep clears what a box does not
     * measure: a held weapon above the head, a helmet, an elytra. Without it those are never swept
     * and are cut away instantly when the transformation ends.
     */
    public static final float EXTRA_REACH = 1.0F;

    /**
     * How fast the rims travel, in blocks per tick — and it is the <b>speed</b> that is fixed here
     * rather than the duration.
     *
     * <p>Duration was a constant twenty ticks until the sweep had to start clearing held items,
     * which more than doubled the distance it covers. The rims then crossed the same body in the
     * same time from twice as far away, so the whole effect visibly sped up while nothing about its
     * timing had been touched. Pinning the speed instead means a transformation looks identical
     * whatever is being worn, and a bigger form simply takes longer — which is the right way round.</p>
     *
     * <p>Calibrated so an ordinary player-sized change still runs at the pace the first build had.</p>
     */
    public static final float RIM_SPEED = 0.065F;

    /**
     * Bounds on the <b>reveal</b> phase alone — the consume phase is always run at
     * {@link #RIM_SPEED} and is never compressed.
     *
     * <p>Capping the whole duration was wrong and produced a very specific failure: a giant needs
     * some twelve blocks of travel, the cap allowed seventy ticks, and the rims moved at a fixed
     * speed — so they covered barely a third of the body, the envelope faded them out, and
     * everything they had not reached was cut away in one frame at the end. The distance and the
     * time have to agree, so whichever is bounded, the other follows.</p>
     */
    private static final int MIN_REVEAL_TICKS = 4;
    private static final int MAX_REVEAL_TICKS = 30;

    /**
     * Bounds on the consume phase.
     *
     * <p>The <b>floor</b> is the important one, and is what the original bug needed: without it a
     * transformation into something enormous ate the old body within a few ticks, taking the helmet
     * and boots first. The ceiling is mere restraint — a giant is seven blocks of body to consume,
     * which at the calibrated pace is five and a half seconds of standing still.</p>
     */
    private static final int MIN_CONSUME_TICKS = 20;
    private static final int MAX_CONSUME_TICKS = 45;

    /** Not transforming. */
    public static final MorphTransition NONE =
            new MorphTransition(MorphState.NONE, MorphState.NONE, 0, 0);

    private final MorphState from;
    private final MorphState to;
    private final int duration;

    /** The tick the form swaps on — when the body being left has been fully consumed. */
    private final int swapTick;

    /** Distance to clear the old body, and to clear both. Derived once; the forms cannot change. */
    private final float consumeReach;
    private final float totalReach;

    /**
     * Ticks elapsed. Mutable because this is the one thing that changes, and giving each tick a new
     * object would mean re-reading the holder on both sides twenty times a transformation to store
     * a number that only ever goes up by one.
     */
    private int ticks;

    private MorphTransition(MorphState from, MorphState to, int duration, int swapTick) {
        this.from = from == null ? MorphState.NONE : from;
        this.to = to == null ? MorphState.NONE : to;
        this.duration = duration;
        this.swapTick = Math.min(swapTick, duration);
        this.consumeReach = consumeReach(this.from);
        this.totalReach = reach(this.from, this.to);
    }

    public static MorphTransition of(MorphState from, MorphState to) {
        int duration = durationFor(from, to);
        return of(from, to, duration, Math.min(swapTickFor(from, to), duration));
    }

    /** Rebuilds a transformation from explicit timings — used by {@link #read} off the wire. */
    public static MorphTransition of(MorphState from, MorphState to, int duration, int swapTick) {
        if (duration <= 0) return NONE;
        return new MorphTransition(from, to, duration, swapTick);
    }

    /**
     * The height a form is drawn at, independent of what the wearer currently measures.
     *
     * <p>{@code dimensions()} is null for a player form and for {@link MorphState#NONE} — both are
     * player-sized by definition — so those fall back to {@link #PLAYER_HEIGHT}. Deliberately not
     * the player's live height: that is swapped at the midpoint, and anything derived from it jumps
     * halfway through the transformation.</p>
     */
    public static float heightOf(MorphState state) {
        return state.dimensions() != null ? state.dimensions().height : PLAYER_HEIGHT;
    }

    /** Where the sweep opens: the middle of the body being left. */
    public static float waistOf(MorphState from) {
        return heightOf(from) * 0.5F;
    }

    /**
     * How far the rims must travel to finish consuming the form being <b>left</b>.
     *
     * <p>The sweep opens at that form's own middle, so this is simply half of it plus the margin
     * that covers what a hitbox does not measure.</p>
     */
    public static float consumeReach(MorphState from) {
        return waistOf(from) * 1.0F + EXTRA_REACH;
    }

    /**
     * How far the rims must travel to finish revealing the form being <b>taken</b>.
     *
     * <p>Measured from the same waist, which is not that form's middle — so the two directions
     * cover different distances and this is the longer of them.</p>
     */
    public static float revealReach(MorphState from, MorphState to) {
        float waist = waistOf(from);
        float tallest = heightOf(to) + EXTRA_REACH;

        return Math.max(waist + EXTRA_REACH, tallest - waist);
    }

    /** The full distance the rims travel: whichever phase reaches further. */
    public static float reach(MorphState from, MorphState to) {
        return Math.max(consumeReach(from), revealReach(from, to));
    }

    /**
     * When the form actually swaps: the moment the body being left is fully consumed.
     *
     * <p><b>Not the halfway point, and that was a real bug.</b> While the swap sat at
     * {@code duration / 2} and the rims were eased across the <em>whole</em> distance, a player
     * turning into something enormous was erased almost instantly — a giant's reach is some eleven
     * blocks, so a player's 1.8 were crossed within the first few ticks. Helmet and boots are the
     * extremities and went first, which is exactly what "the armour disappears at the start" was.</p>
     *
     * <p>Tying the swap to the distance instead means the old body always takes the same time to be
     * consumed, whatever it is turning into, and the extra distance is spent revealing the new one.</p>
     */
    public static int swapTickFor(MorphState from, MorphState to) {
        int ticks = Math.round(consumeReach(from) / RIM_SPEED);
        return MathHelper.clamp(ticks, MIN_CONSUME_TICKS, MAX_CONSUME_TICKS);
    }

    /**
     * How long the new body takes to be uncovered — bounded, unlike the consume phase.
     *
     * <p>A giant is ten blocks of reveal beyond where a player ends, and running that at the
     * calibrated speed would take some two and a half minutes. Bounding it means an enormous form
     * arrives faster than a small one, which reads as dramatic rather than wrong; bounding the
     * <em>consume</em> phase instead would eat the old body in a few ticks, which reads as broken —
     * that is what "the armour vanishes at the start" was.</p>
     */
    public static int revealTicksFor(MorphState from, MorphState to) {
        float remaining = Math.max(0.0F, reach(from, to) - consumeReach(from));
        return MathHelper.clamp(Math.round(remaining / RIM_SPEED), MIN_REVEAL_TICKS, MAX_REVEAL_TICKS);
    }

    /** The consume phase at its calibrated pace, plus a bounded reveal. */
    public static int durationFor(MorphState from, MorphState to) {
        return swapTickFor(from, to) + revealTicksFor(from, to);
    }

    /** The form being left. {@link MorphState#NONE} when morphing up from an unmorphed player. */
    public MorphState from() {
        return from;
    }

    /** The form being taken. {@link MorphState#NONE} when reverting. */
    public MorphState to() {
        return to;
    }

    public int duration() {
        return duration;
    }

    public int ticks() {
        return ticks;
    }

    /** The tick the form changes on — when the body being left has been fully consumed. */
    public int swapTick() {
        return swapTick;
    }

    public boolean isRunning() {
        return duration > 0 && ticks < duration;
    }

    /** Advances one tick. Called on both sides; the client is not told when to. */
    public void advance() {
        if (ticks < duration) {
            ticks++;
        }
    }

    /**
     * How far through, 0 to 1, interpolated for the frame being drawn.
     *
     * <p>{@code tickDelta} matters here for the same reason it does everywhere else in this pack:
     * the dissolve is sampled per <em>frame</em> while ticks advance twenty times a second, and
     * stepping the threshold per tick would make a one-second effect visibly chunky at any
     * framerate above 20.</p>
     */
    public float progress(float tickDelta) {
        if (duration <= 0) return 1.0F;
        return MathHelper.clamp((ticks + tickDelta) / duration, 0.0F, 1.0F);
    }

    /**
     * Whether the mechanical swap has happened yet.
     *
     * <p>Deliberately reads the whole-tick count and ignores {@code tickDelta}: this answers a
     * gameplay question — which body's hitbox and traits are in force — and a gameplay answer that
     * changed part-way through a tick would differ between the render thread and the server.</p>
     */
    public boolean isPastMidpoint() {
        return ticks >= swapTick;
    }

    /**
     * How far the rims have travelled from the waist, in blocks.
     *
     * <p><b>Linear, at a fixed speed</b>, rather than eased across the whole distance. Easing was
     * fine while every transformation covered roughly the same ground, and became the problem the
     * moment they did not: spreading one eased curve over a giant's reach meant the first few ticks
     * crossed an entire player. A constant speed keeps the old body taking the same time to be
     * consumed no matter what it is becoming, and spends the remaining distance revealing.</p>
     */
    public float spanBlocks(float tickDelta) {
        float t = ticks + tickDelta;

        // Consume: proportional to the distance, which at this phase's length is exactly RIM_SPEED.
        if (t <= swapTick) {
            return swapTick <= 0 ? consumeReach : consumeReach * (t / swapTick);
        }

        // Reveal: whatever pace it takes to finish inside the bounded phase, so the rims always
        // arrive rather than being caught short and leaving a body to vanish in one frame.
        int revealTicks = duration - swapTick;
        if (revealTicks <= 0) return totalReach;

        float remaining = totalReach - consumeReach;
        float elapsed = Math.min(revealTicks, t - swapTick);

        // Accelerated out of the consume phase rather than starting at its own average speed.
        //
        // Revealing a giant covers ten blocks where consuming the player covered two, so a
        // constant-rate reveal begins some five times faster than the phase before it — and the
        // rims visibly jolted at the changeover, which is doubly obvious because the camera moves
        // to the new form's eyes on the same tick.
        //
        // Starting at exactly the speed the consume phase ended on and making up the rest
        // quadratically keeps velocity continuous across the seam: at elapsed = 0 the rate is
        // unchanged, and at elapsed = revealTicks the distance is exactly covered.
        float entrySpeed = swapTick <= 0 ? 0.0F : consumeReach / swapTick;
        float linear = entrySpeed * elapsed;
        float catchUp = remaining - entrySpeed * revealTicks;
        float through = elapsed / revealTicks;

        return consumeReach + linear + catchUp * through * through;
    }

    /** The form that is mechanically in force right now. */
    public MorphState currentForm() {
        return isPastMidpoint() ? to : from;
    }

    // -------------------------------------------------------------------------
    // Wire format
    // -------------------------------------------------------------------------

    public void write(PacketByteBuf buf) {
        from.write(buf);
        to.write(buf);
        buf.writeVarInt(duration);
        buf.writeVarInt(swapTick);
        // Sent so a viewer who starts tracking mid-transformation joins it where it actually is,
        // rather than watching it restart from the beginning.
        buf.writeVarInt(ticks);
    }

    public static MorphTransition read(PacketByteBuf buf) {
        MorphState from = MorphState.read(buf);
        MorphState to = MorphState.read(buf);
        int duration = buf.readVarInt();
        int swapTick = buf.readVarInt();
        int ticks = buf.readVarInt();

        MorphTransition transition = of(from, to, duration, swapTick);
        if (transition != NONE) {
            transition.ticks = MathHelper.clamp(ticks, 0, duration);
        }
        return transition;
    }

    @Override
    public String toString() {
        return "MorphTransition[" + from + " -> " + to + " " + ticks + "/" + duration + "]";
    }
}
