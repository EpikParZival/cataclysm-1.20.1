package parzival.cataclysm.character.build.power.morphing.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;

/**
 * The label over a body that is halfway through becoming something else.
 *
 * <h2>The same idea as the band, applied to text</h2>
 * <p>The transformation's rule is that <b>behind the travelling edge the appearance has already
 * changed</b>. A name is the one part of the disguise that is not geometry, and cutting it over on the
 * swap tick was the last hard cut left in the effect — the body dissolves across a second and a half
 * and the label above it snaps.</p>
 *
 * <p>So the name is wiped left to right in step with the transformation: every character position left
 * of the wipe already reads as the new name, everything right of it still reads as the old one. No fade
 * and no alpha, because the band has none either — the whole look is a hard edge with the change
 * already complete behind it.</p>
 *
 * <p>Length differences fall out for free. The wipe runs across whichever name is longer, and a
 * position past the end of the name that owns it contributes nothing, so a short name grows into a long
 * one and a long one is eaten back rather than either being padded.</p>
 *
 * <h2>Only when the name actually changes</h2>
 * <p>A mob or block form keeps the wearer's own label, so a change into one has identical names on both
 * sides and is left completely alone — no wipe, no work, and nothing for a viewer to notice happening
 * to a name that was never going to move.</p>
 */
public final class MorphNameTransition {

    /**
     * How much of the transformation the wipe uses before it is finished.
     *
     * <p>Run across the full duration the name crawled: the rim covers the body early and then spends
     * the rest of the transformation on the extremities, so a label pacing itself against the clock
     * lagged visibly behind the edge it is supposed to belong to. Seven tenths was the first step back
     * from that and still trailed; a half puts the name finished by the middle of the change, which is
     * about when the body reads as having become the other thing.</p>
     *
     * <p>Tuning, not derivation. Anchoring it to the swap tick was considered and rejected: that ratio
     * is not fixed — a change with a long consume and a short reveal puts the swap past two thirds —
     * so tying the label to it would have made some transformations slower rather than all of them
     * faster.</p>
     *
     * <p>It is a fraction of the duration rather than a speed, so it holds for a two-second change into
     * another player and a much longer one into something enormous — a fixed speed would finish the
     * first before it started and still be crawling through the second.</p>
     */
    private static final float WIPE_FRACTION = 0.5F;

    private MorphNameTransition() {
    }

    /**
     * The label to draw for this player right now, or null if there is no transformation to show and
     * the caller should fall back to its normal answer.
     */
    @Nullable
    public static Text labelFor(PlayerEntity player) {
        if (!(player instanceof MorphHolder holder)) return null;

        MorphTransition transition = holder.cataclysm$getTransition();
        if (transition == null || !transition.isRunning()) return null;

        String from = nameOf(transition.from(), player);
        String to = nameOf(transition.to(), player);
        if (from.equals(to)) return null;

        // The renderer runs between ticks, so the wipe has to be read at the same sub-tick position
        // the body is, or the label steps while the band glides.
        float progress = transition.progress(MinecraftClient.getInstance().getTickDelta());

        return Text.literal(wipe(from, to, Math.min(1.0F, progress / WIPE_FRACTION)));
    }

    /**
     * How high to hang the label while a transformation runs, or {@code fallback} when none is.
     *
     * <h2>Why it must not follow the body</h2>
     * <p>Vanilla hangs a label off {@code getNameLabelHeight}, which reads the entity's live box — and
     * that box is <b>swapped on a single tick</b> in the middle of a transformation, by design. So the
     * label teleports mid-effect: turning into a zombie drops it to knee height partway through, and
     * turning back throws it up again. Everything else about the change is continuous, which is exactly
     * what makes the one discontinuity read as broken.</p>
     *
     * <p>It is pinned to <b>whichever form owns the name</b> rather than to the departing one. Those are
     * the same thing when becoming a mob, and opposite when coming back from one: a label that typed
     * itself in at zombie height and then jumped to the head would swap one piece of jank for another.
     * A name belongs to the form that has one, so it sits at that form's height for the whole
     * transformation and never moves.</p>
     */
    public static float labelHeightFor(PlayerEntity player, float fallback) {
        if (!(player instanceof MorphHolder holder)) return fallback;

        MorphTransition transition = holder.cataclysm$getTransition();
        if (transition == null || !transition.isRunning()) return fallback;

        MorphState named = named(transition.to(), transition.from());
        if (named == null) return fallback;

        // The same half-block clearance vanilla adds above the box.
        return MorphTransition.heightOf(named) + 0.5F;
    }

    /**
     * The first of these forms that carries a name, or null when neither does.
     *
     * <p>{@code to} is offered first so a transformation between two named forms settles on the one
     * being arrived at, which is the one that will still be there afterwards.</p>
     */
    @Nullable
    private static MorphState named(MorphState to, MorphState from) {
        if (hasName(to)) return to;
        if (hasName(from)) return from;
        return null;
    }

    private static boolean hasName(MorphState state) {
        return state.kind() == MorphState.Kind.PLAYER || state.kind() == MorphState.Kind.NONE;
    }

    /**
     * What this player is called wearing no face at all: their character's name if they play one, and
     * only otherwise their account's.
     *
     * <p>Reading the account here is what made a character's name flick to their username for the length
     * of every transformation and back again at the end of it — the wipe was crossing to a name nothing
     * else on screen was using. Somebody who plays a character <em>is</em> that character with nothing
     * on, so that is the name the unworn end of the wipe belongs to.</p>
     */
    private static String ownName(PlayerEntity player) {
        String character = ClientCharacterFaces.playedCharacterName(player.getUuid());
        return character != null ? character : player.getGameProfile().getName();
    }

    /**
     * Whether the wipe has eaten the whole name, so the label should not be drawn at all.
     *
     * <p>An empty label is not free: vanilla still paints its translucent background, which leaves a
     * small dark box hanging over a zombie's head with nothing in it. The caller cancels instead.</p>
     */
    public static boolean isWipedAway(PlayerEntity player) {
        Text label = labelFor(player);
        return label != null && label.getString().isEmpty();
    }

    /**
     * Characters left of the wipe come from {@code to}, the rest from {@code from}.
     *
     * <p>Rounded rather than truncated so the wipe reaches both ends: at progress 1 every position is
     * past the edge, which is what makes the last character actually change.</p>
     */
    private static String wipe(String from, String to, float progress) {
        int width = Math.max(from.length(), to.length());
        int edge = Math.round(progress * width);

        StringBuilder built = new StringBuilder(width);
        for (int i = 0; i < width; i++) {
            String source = i < edge ? to : from;
            if (i < source.length()) {
                built.append(source.charAt(i));
            }
        }

        return built.toString();
    }

    /**
     * What a form is called — and <b>a mob or a block is called nothing</b>.
     *
     * <p>Those forms cancel their render before vanilla reaches the label, so they genuinely carry no
     * nameplate. Reporting the wearer's own name for them would be a lie that reads as "nothing
     * changes", and the wipe would do nothing at all for the transformations where the name change is
     * most drastic.</p>
     *
     * <p>An empty name is a real value here, exactly as an empty equipment slot is in
     * {@code MorphLoadout}: becoming a zombie wipes the label away a character at a time, and coming
     * back types it in again. The name disappearing <em>is</em> the transition.</p>
     */
    private static String nameOf(MorphState state, PlayerEntity player) {
        return switch (state.kind()) {
            case PLAYER -> {
                GameProfile profile = state.profile();
                yield profile != null && profile.getName() != null
                        ? profile.getName()
                        : ownName(player);
            }
            case NONE -> ownName(player);
            // A mob or a block wears no label at all.
            default -> "";
        };
    }
}
