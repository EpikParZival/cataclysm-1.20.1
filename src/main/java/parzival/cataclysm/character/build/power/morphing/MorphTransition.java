package parzival.cataclysm.character.build.power.morphing;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;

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
     * Extra reach beyond the hitbox, so the sweep clears what a box does not measure: a held weapon
     * above the head, a helmet, an elytra. Without it those are never swept and are cut away instantly
     * when the transformation ends.
     *
     * <h2>It has to scale, and not scaling it is what the abrupt ending was</h2>
     * <p>One flat block is right for a player, whose model sits inside its box with a helmet's worth of
     * slack. It is nowhere near enough for a ghast, whose tentacles hang a couple of blocks
     * <em>below</em> the box entirely — so the rims finished their travel a block under the body,
     * everything past that was never swept, and when the transformation ended the legs vanished in a
     * single frame with no rim anywhere near them. That is the ghast and the giant both, and it is why
     * raising the durations and easing the curve did not touch it: the rims were arriving exactly where
     * they had been told to, and where they had been told to was short of the model.</p>
     *
     * <p><b>Measured from a player upward, not from zero.</b> A player's flat block is the floor and
     * stays exactly that for anything player-sized or smaller, so an ordinary transformation is not
     * lengthened by any of this; only the height a form has <em>beyond</em> a player's earns more. Half
     * the form's height was the first version of that and was still short — the ghast's legs were
     * almost reached — because it charged the allowance against the whole body rather than against the
     * part that overhangs.</p>
     *
     * <p>Erring long is close to free and erring short is the bug. A sweep that overshoots spends its
     * last ticks crossing empty air, where there is no geometry to band and the curve is at its
     * slowest anyway; a sweep that stops short cuts a body in one frame. So the fraction is generous
     * and the cap is only there to stop a giant sweeping half the sky.</p>
     */
    public static final float EXTRA_REACH = 1.0F;
    private static final float OVERHANG_FRACTION = 0.75F;
    private static final float MAX_EXTRA_REACH = 4.0F;

    /**
     * The larger of the two forms' allowances — how far outside the boxes anything may still be drawn.
     *
     * <p>Whatever the sweep is allowed to reach, the band has to be allowed to follow. Keeping the two
     * as separate numbers is what made a ghast's legs vanish silently: the sweep was widened and the
     * band's own "is this rim still on the body" test was left at a flat block, so the line stopped
     * being drawn a block under the box while the clip carried on eating for another two.</p>
     */
    public float overhang() {
        return Math.max(extraReachFor(from), extraReachFor(to));
    }

    /** The allowance for this form's model hanging outside its box. See {@link #EXTRA_REACH}. */
    public static float extraReachFor(MorphState state) {
        float beyondAPlayer = Math.max(0.0F, heightOf(state) - PLAYER_HEIGHT);
        return Math.min(EXTRA_REACH + beyondAPlayer * OVERHANG_FRACTION, MAX_EXTRA_REACH);
    }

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

    /**
     * Raised from 30 on 2026-09-27. A giant is some ten blocks of reveal, and thirty ticks of it is a
     * blur whatever curve it is run on — the ceiling has to leave the distance somewhere to go.
     */
    private static final int MAX_REVEAL_TICKS = 45;

    /**
     * Bounds on the consume phase.
     *
     * <p>The <b>floor</b> is the important one, and is what the original bug needed: without it a
     * transformation into something enormous ate the old body within a few ticks, taking the helmet
     * and boots first. The ceiling is mere restraint — a giant is seven blocks of body to consume,
     * which at the calibrated pace is five and a half seconds of standing still.</p>
     */
    private static final int MIN_CONSUME_TICKS = 20;

    /** Raised from 45 on 2026-09-27, for the same reason as the reveal ceiling above. */
    private static final int MAX_CONSUME_TICKS = 55;

    /** Not transforming. */
    public static final MorphTransition NONE =
            new MorphTransition(MorphState.NONE, MorphState.NONE, 0, 0, 0);

    private final MorphState from;
    private final MorphState to;
    private final int duration;

    /** The tick the form swaps on — when the body being left has been fully consumed. */
    private final int swapTick;

    /**
     * What makes this particular change look like itself.
     *
     * <p>Drawn once, on the server, and sent with the rest — so every viewer of one transformation
     * sees the same shape, and two transformations between the same pair of forms do not. Generated
     * rather than derived from the forms for exactly that second reason: a hash of "who into whom"
     * would give the same curl every time somebody put the same face on.</p>
     */
    private final int seed;

    /**
     * Which look this change is drawn as: a name from {@code MorphSwayConfig}'s styles, the default or
     * the Mischief God's mischief (Parzival's). Chosen once, on the server, from who is changing, and sent
     * with the rest, so every viewer draws the same one.
     */
    private String style = MorphSwayConfig.DEFAULT;

    /**
     * The changer's two colours, {@code 0xRRGGBB}, from their character's theme (2026-10-22: the line in the
     * main colour and the accent, the light in the accent); -1 for a character with none, drawn in the look's
     * own colours. Chosen on the server and sent, as the look is.
     */
    private int primary = -1;
    private int secondary = -1;

    /** Distance to clear the old body, and to clear both. Derived once; the forms cannot change. */
    private final float consumeReach;
    private final float totalReach;

    /**
     * Ticks elapsed. Mutable because this is the one thing that changes, and giving each tick a new
     * object would mean re-reading the holder on both sides twenty times a transformation to store
     * a number that only ever goes up by one.
     */
    private int ticks;

    private MorphTransition(MorphState from, MorphState to, int duration, int swapTick, int seed) {
        this.seed = seed;
        this.from = from == null ? MorphState.NONE : from;
        this.to = to == null ? MorphState.NONE : to;
        this.duration = duration;
        this.swapTick = Math.min(swapTick, duration);
        this.consumeReach = consumeReach(this.from);
        this.totalReach = reach(this.from, this.to);
    }

    public static MorphTransition of(MorphState from, MorphState to) {
        int duration = durationFor(from, to);
        return of(from, to, duration, Math.min(swapTickFor(from, to), duration),
                java.util.concurrent.ThreadLocalRandom.current().nextInt());
    }

    /**
     * A transformation as long as the key was held, with its phases kept in proportion.
     *
     * <h2>What the swap tick becomes when the length is chosen</h2>
     * <p>Normally both phases are derived: the old body is consumed at a fixed rim speed, and the new
     * one is revealed in whatever is left. Choosing the total takes that away, and the tempting answer
     * — swap at the halfway point — is a bug this code has already had. A player turning into a giant
     * has eleven blocks of reach against their own 1.8, so a halfway swap erases them in the first few
     * ticks, extremities first, which is exactly what "the armour disappears at the start" was.</p>
     *
     * <p>So the split is kept at whatever ratio the two forms imply and the whole thing is stretched
     * or compressed around it. A held change is the derived one played slower, not a different shape.</p>
     *
     * <p>Clamped here rather than at the call site, because the number arrives from a client and this
     * is the one place every caller passes through.</p>
     */
    public static MorphTransition ofHeld(MorphState from, MorphState to, int heldTicks) {
        // The floor is the length this change would have had on its own. A tap therefore gets exactly
        // the behaviour that predates holding, which is the useful default to fall back to — holding
        // only ever asks for *longer*, never for a change too quick to read.
        int natural = durationFor(from, to);
        int duration = MathHelper.clamp(heldTicks, natural, MAX_HELD_TICKS);

        int swap = natural <= 0
                ? duration
                : Math.round(duration * (swapTickFor(from, to) / (float) natural));

        return of(from, to, duration, MathHelper.clamp(swap, 1, duration),
                java.util.concurrent.ThreadLocalRandom.current().nextInt());
    }

    /**
     * Thrown out of a form rather than leaving it: broken as a block, blown up as TNT. The same
     * transformation, rims and all, split between its halves as the chosen one would be, but over in
     * {@value #EJECT_TICKS} ticks, so it reads as being knocked out of the form rather than as
     * stepping out of it at leisure. Never longer than the change would have been by itself.
     */
    public static MorphTransition ofEject(MorphState from, MorphState to) {
        int natural = durationFor(from, to);
        int duration = Math.min(natural, EJECT_TICKS);
        if (duration <= 0) return NONE;

        int swap = Math.round(duration * (swapTickFor(from, to) / (float) natural));
        return of(from, to, duration, MathHelper.clamp(swap, 1, duration),
                java.util.concurrent.ThreadLocalRandom.current().nextInt());
    }

    /** How long being ejected from a form takes: a quarter of a second. */
    public static final int EJECT_TICKS = 5;

    /**
     * The longest a held key can ask for: ten seconds.
     *
     * <p>The floor is whatever the change would have taken by itself — see {@link #ofHeld} — so
     * holding stretches a transformation and can never shorten one below the length it was designed
     * with.</p>
     */
    public static final int MAX_HELD_TICKS = 200;

    /** Rebuilds a transformation from explicit timings, with no shape of its own. */
    public static MorphTransition of(MorphState from, MorphState to, int duration, int swapTick) {
        return of(from, to, duration, swapTick, 0);
    }

    public static MorphTransition of(MorphState from, MorphState to, int duration, int swapTick,
                                     int seed) {
        if (duration <= 0) return NONE;
        return new MorphTransition(from, to, duration, swapTick, seed);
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
        return waistOf(from) + extraReachFor(from);
    }

    /**
     * How far the rims must travel to finish revealing the form being <b>taken</b>.
     *
     * <p>Measured from the same waist, which is not that form's middle — so the two directions
     * cover different distances and this is the longer of them.</p>
     */
    public static float revealReach(MorphState from, MorphState to) {
        float waist = waistOf(from);

        // Each direction takes its own form's allowance: downward is still clearing the body being
        // left, upward has to clear the one arriving.
        float tallest = heightOf(to) + extraReachFor(to);

        return Math.max(waist + extraReachFor(from), tallest - waist);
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
    public int seed() {
        return seed;
    }

    public String style() {
        return style;
    }

    /**
     * This change run at {@code pace} times its length's speed, both phases kept in proportion and the
     * seed and look kept. {@link #NONE}, and a pace of one, come back as they are.
     */
    public MorphTransition paced(float pace) {
        if (this == NONE || pace <= 0.0F || pace == 1.0F) return this;
        int length = Math.max(2, Math.round(duration / pace));
        int swap = MathHelper.clamp(Math.round(swapTick / pace), 1, length);
        MorphTransition paced = of(from, to, length, swap, seed);
        paced.style = style;
        paced.primary = primary;
        paced.secondary = secondary;
        return paced;
    }

    /** This change, drawn in a character's two colours ({@code 0xRRGGBB}). {@link #NONE} stays as it is. */
    public MorphTransition coloured(int primary, int secondary) {
        if (this != NONE) {
            this.primary = primary;
            this.secondary = secondary;
        }
        return this;
    }

    /** The changer's main colour, or -1 for the look's own. */
    public int primary() {
        return primary;
    }

    /** The changer's accent, or -1 for the look's own. */
    public int secondary() {
        return secondary;
    }

    /** This change, drawn as the look called {@code style}. {@link #NONE} stays as it is. */
    public MorphTransition styled(String style) {
        if (this != NONE && style != null && !style.isBlank()) {
            this.style = style;
        }
        return this;
    }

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
     *
     * <h2>This is no longer {@link #swapTick}, and the difference is the whole point</h2>
     * <p>{@code swapTick} is a <b>drawing</b> number: it is how long the consume rim is given to
     * cross the old body, and {@code spanBlocks} paces itself across it. Tying the change of form to
     * it meant that for any small target the change landed about nine tenths of the way through — a
     * player takes some forty ticks to be eaten, a cat needs only the four-tick reveal floor — so you
     * spent almost the whole transformation still mechanically the old thing.</p>
     *
     * <p>The first attempt at fixing that moved {@code swapTick} itself, which made the rims run
     * faster because they are paced across it. That was a visible change nobody asked for. The two
     * are separated instead: the rims keep their own pace and the <em>mechanics</em> — hitbox, eye
     * height, traits, abilities — change at {@link #FORM_CHANGES_AT} of the way through, whatever the
     * drawing is doing. Half-drawn and already the new thing is exactly what a transformation is.</p>
     */
    public boolean isPastMidpoint() {
        return ticks >= formTick();
    }

    /** The tick the mechanics change on: partway through, and never after the body is consumed. */
    private int formTick() {
        return Math.min(swapTick, Math.max(1, Math.round(duration * FORM_CHANGES_AT)));
    }

    /** How far through a transformation you stop being the old thing and start being the new one. */
    private static final float FORM_CHANGES_AT = 0.45F;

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
        return spanBlocksAt(ticks + tickDelta);
    }

    private float spanBlocksAt(float t) {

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

        // Eased at both ends rather than accelerated out of the consume phase.
        //
        // The previous curve started at exactly the speed the consume phase ended on and made up the
        // rest quadratically, to keep the rims from jolting at the changeover. It paid for that at the
        // far end: everything it had not covered by then was covered in the last few ticks, so a big
        // form arrived — or left — in one silent rush after the rim had already faded. That is the
        // "it keeps going, stops, and the rest of the mob disappears".
        //
        // Smoothstep is zero-rate at both ends. The seam gets a beat of stillness instead of a jolt,
        // which reads as the change gathering itself, and the finish arrives at a crawl instead of a
        // pop. The fast part is the middle, where there is a bright rim to explain it.
        float through = elapsed / revealTicks;
        float eased = through * through * (3.0F - 2.0F * through);

        return consumeReach + remaining * eased;
    }

    /** The form that is mechanically in force right now. */
    public MorphState currentForm() {
        return isPastMidpoint() ? to : from;
    }

    /**
     * The box in force right now, grown or shrunk across the change rather than swapped.
     *
     * <h2>Why the box eases and not only the camera</h2>
     * <p>Eye height is the camera <em>and</em> the raycast origin <em>and</em> the server's reach
     * check, so easing it on its own put the view a metre above a cat's head for most of a change
     * while the box had already swapped. Two numbers that describe one body cannot move at different
     * speeds. They both ease now, off the same progress, so nothing ever disagrees with anything: a
     * half-changed player has a half-sized box, half-height eyes, and a reach to match.</p>
     *
     * <p>The cost is that the box changes size every tick while a transformation runs. Vanilla does
     * not push <em>players</em> out of blocks when their box grows — it exempts them explicitly — so
     * the worst case is a moment of suffocation in a space too tight for the form being taken, which
     * {@code MorphManager.fits} already refuses to start.</p>
     *
     * @param own what a player of this pose would have, for a form with no opinion on size
     */
    public EntityDimensions blendedDimensions(EntityDimensions own) {
        EntityDimensions start = from.dimensions() == null ? own : from.dimensions();
        EntityDimensions end = to.dimensions() == null ? own : to.dimensions();

        float t = settling(0.0F);
        return EntityDimensions.changing(
                MathHelper.lerp(t, start.width, end.width),
                MathHelper.lerp(t, start.height, end.height));
    }

    /** The eye height in force right now, off the same progress as {@link #blendedDimensions}. */
    public float blendedEyeHeight(float start, float end, float tickDelta) {
        return MathHelper.lerp(settling(tickDelta), start, end);
    }

    /**
     * How far through the <b>body</b> is, which is not how far through the drawing is.
     *
     * <p>Spreading the size change across the whole transformation made the last part of it a very
     * slow crawl to a height that was nearly right already — the camera kept creeping after the change
     * had, to all appearances, finished. The body settles in the first {@value #BODY_SETTLES_BY} of
     * the time and the rims are left to finish on their own.</p>
     */
    public float settling(float tickDelta) {
        return MathHelper.clamp(progress(tickDelta) / BODY_SETTLES_BY, 0.0F, 1.0F);
    }

    private static final float BODY_SETTLES_BY = 0.6F;

    /**
     * How far through what is <em>left</em> after the body has settled, 0 to 1.
     *
     * <p>The mirror of {@link #settling}, for the handful of things that must wait for the body rather
     * than move with it — anything reading an attribute the change is still rewriting. See
     * {@code MorphTraits.lensMultiplier}.</p>
     */
    public float releasing() {
        return MathHelper.clamp(
                (progress(0.0F) - BODY_SETTLES_BY) / (1.0F - BODY_SETTLES_BY), 0.0F, 1.0F);
    }

    /**
     * How brightly the rims are lit, 0 to 1 — and the tail is counted in <b>ticks</b>, not in progress.
     *
     * <p>The fade used to be a fraction of the duration at both ends, which is fine while a
     * transformation is a second long and wrong as soon as one is three. A ghast's old body is consumed
     * at about nine tenths of the way through; fading across the last fifteen per cent of a
     * fifty-nine-tick change starts the rim dimming five ticks <em>before</em> the last of the body is
     * eaten, so the end of the ghast went out under a rim that was already half gone. Coming the other
     * way, the same fade took the light off the reveal before it had finished arriving.</p>
     *
     * <p>A fixed {@value #FADE_OUT_TICKS}-tick tail is the same quarter of a second whatever the change
     * costs, so the rim is lit for as long as there is body left to eat and goes out just after there
     * is not. The fade <em>in</em> stays a fraction: nothing depends on when it finishes, and a long
     * change deserves a longer opening.</p>
     */
    public float rimEnvelope(float tickDelta) {
        if (duration <= 0) return 0.0F;

        float elapsed = ticks + tickDelta;
        float in = elapsed / Math.max(1.0F, duration * FADE_IN_FRACTION);
        float out = (duration - elapsed) / FADE_OUT_TICKS;

        return MathHelper.clamp(Math.min(in, out), 0.0F, 1.0F);
    }

    private static final float FADE_IN_FRACTION = 0.15F;
    private static final float FADE_OUT_TICKS = 5.0F;

    /** Ticks until the body has finished settling, for anything that has to move with it. */
    public int settlingTicksLeft() {
        return Math.max(1, Math.round(duration * BODY_SETTLES_BY) - ticks);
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
        // The shape has to be the same for everybody watching, so it travels rather than being
        // re-rolled per client.
        buf.writeInt(seed);
        buf.writeString(style, 64);
        buf.writeInt(primary);
        buf.writeInt(secondary);
    }

    public static MorphTransition read(PacketByteBuf buf) {
        MorphState from = MorphState.read(buf);
        MorphState to = MorphState.read(buf);
        int duration = buf.readVarInt();
        int swapTick = buf.readVarInt();
        int ticks = buf.readVarInt();
        int seed = buf.readInt();
        String style = buf.readString(64);
        int primary = buf.readInt();
        int secondary = buf.readInt();

        MorphTransition transition = of(from, to, duration, swapTick, seed);
        if (transition != NONE) {
            transition.ticks = MathHelper.clamp(ticks, 0, duration);
            transition.styled(style);
            transition.coloured(primary, secondary);
        }
        return transition;
    }

    @Override
    public String toString() {
        return "MorphTransition[" + from + " -> " + to + " " + ticks + "/" + duration + "]";
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly MorphTransition
    // ------------------------------------------------------------------------------------------------

    /*
     * When a borrowed kit changes hands during a transformation.
     *
     * <h2>One handover, a quarter of the way in</h2>
     * <p>It was two halves — chest and legs, then helmet and boots and the trinkets hanging beside them —
     * and it was not worth what it cost to watch. Across a change that is usually about a second, both
     * halves land close enough together to read as one event anyway, and the split bought two ways to get
     * the timing wrong instead of one.</p>
     *
     * <h2>Why it is not hung off the body's swap, which is what broke the first attempt</h2>
     * <p>The swap tick is when the <em>old body has been fully consumed</em>, and for a player becoming a
     * player that lands at <b>83% of the change</b> — tick 20 of a 24-tick default, 166 of 200 when held.
     * Hanging the handover off it, "at the swap and then a bit later", therefore put everything at the very
     * end, which looks exactly like nothing happening at all. The handover is its own event and keeps its
     * own clock.</p>
     *
     * <p>A fraction rather than a count of ticks, so it scales with however long the key was held: a tap
     * hands over after six ticks, a ten-second hold after two and a half seconds.</p>
     *
     * <h2>What is handed over</h2>
     * <p>The whole kit, and it is not an illusion. {@code PlayerEntityMorphEquipmentMixin} runs on both
     * sides, so vanilla resolves borrowed gear the way it resolves anybody's: armour values count,
     * enchantments count, and the attribute modifiers that come with them are applied. Trinkets and
     * artifacts come through {@code MorphBorrowedTrinkets}. Both are read through this one clock so they
     * cannot arrive on different ticks.</p>
     *
     * <p><b>An earlier note here said borrowed armour had no mechanical effect.</b> That was stale and it
     * cost a round: it described the loadout packet, not the equipment mixin, and reading it led to
     * "there is nothing of armour to hand over" — which is exactly wrong.</p>
     *
     * <p>What remains true is the rule that has never moved: nothing here writes a borrowed item into the
     * wearer's real inventory. Any slot that is written as well as read cannot be lied to on the server.</p>
     */
    /** How far into a change the kit changes hands, as a fraction of its whole length. */
    public static final float HANDOVER_FRACTION = 0.25F;


    /** The tick the kit changes hands on, counted from the change's start. */
    public static int handoverTick(MorphTransition transition) {
        return Math.round(transition.duration() * HANDOVER_FRACTION);
    }

    /**
     * Whose kit the wearer has on right now.
     *
     * <h2>The old kit leaves as the new one arrives, in the same step</h2>
     * <p>Up to the handover the wearer keeps the kit they came in with, whole. Taking it off earlier
     * would switch a hat's ability off the instant somebody started transforming, for no reason a
     * player could see; taking it off later would mean a moment wearing both. One tick, both things.</p>
     *
     * <p>The same asymmetry the skin and the loadout each needed: becoming somebody is the event,
     * leaving them is not a second one.</p>
     */
    public static MorphState kitInForce(MorphTransition transition, MorphState applied) {
        if (!transition.isRunning()) return applied;

        return transition.ticks() >= handoverTick(transition) ? transition.to() : transition.from();
    }
}
