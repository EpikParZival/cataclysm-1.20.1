package parzival.cataclysm.character.build.power.morphing;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.server.network.ServerPlayerEntity;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleType;
import virtuoel.pehkui.api.ScaleTypes;

/**
 * The parts of being a different size that a box cannot express.
 *
 * <h2>The box is copied, not scaled</h2>
 * <p>The form's hitbox and eye height are the mob's own, copied exactly by
 * {@code PlayerEntityMorphMixin} — that is what {@code F3+B} draws and what the server tests against.
 * Pehkui was tried for those too and it is the wrong tool for them: it reaches the same numbers by
 * multiplying a player's box, which rounds on the way and splits one fact across two systems.</p>
 *
 * <h2>What is left for Pehkui, and why it is worth a dependency</h2>
 * <p>Everything about being small that is not the box. The third-person camera sits a player's length
 * behind the head; the view bobs a player's stride; the step height lifts a player's step, so a chicken
 * walks up a kerb it should have to hop. None of those read the hitbox — they are their own constants —
 * and all of them are what made a small form feel, in the word that started this, goofy.</p>
 *
 * <p><b>Never the model.</b> Pehkui's width and height also scale the drawn model, and the body on screen
 * is not the player's model but the form's own entity, drawn at its natural size. Only the leaves that
 * have nothing to do with drawing are touched.</p>
 */
public final class MorphScaling {

    /** The player's own height, which every scale here is measured against. */
    private static final float PLAYER_HEIGHT = 1.8F;

    /**
     * What follows the form's height: the camera behind it, the bob of its walk, the step it can take.
     *
     * <p>All three are a player's by default and none of them asks the hitbox, which is exactly why they
     * have to be told.</p>
     */
    private static final ScaleType[] FOLLOWS_HEIGHT = {
            ScaleTypes.VIEW_BOBBING, ScaleTypes.STEP_HEIGHT
    };

    /**
     * How the third-person camera's distance follows the form, and the shape of that curve.
     *
     * <p>Not a straight ratio. A chicken at a straight ratio pulls the camera to a third of a block behind
     * its own head, which is inside it; a ghast pushes it through the hillside behind. The exponent flattens
     * both ends and the clamp stops them outright, and the floor is what keeps a small form's camera outside
     * its own model.</p>
     */
    private static final float DISTANCE_EXPONENT = 0.8F;
    private static final float MIN_DISTANCE_SCALE = 0.25F;
    private static final float MAX_DISTANCE_SCALE = 3.0F;

    /**
     * Scales an earlier build set and this one does not — held at 1 rather than left alone.
     *
     * <p>Pehkui keeps a scale in the entity's own data, so a value written by a build that has since
     * changed its mind outlives it: anybody who wore a mob form while the box was Pehkui's still carries
     * that box multiplier, on top of the exact box the form now copies. It shows as being wrong-sized and
     * zoomed into your own model, and as a hitbox that settles a moment after a change and then goes wrong
     * again as the stale scale interpolates. Setting them back costs one packet each, once.</p>
     */
    private static final ScaleType[] RETIRED = {
            ScaleTypes.HITBOX_WIDTH, ScaleTypes.HITBOX_HEIGHT,
            ScaleTypes.INTERACTION_BOX_WIDTH, ScaleTypes.INTERACTION_BOX_HEIGHT,
            ScaleTypes.EYE_HEIGHT, ScaleTypes.WIDTH, ScaleTypes.HEIGHT
    };

    private MorphScaling() {
    }

    /**
     * Sizes what is not the box for the form {@code player} is becoming, over {@code ticks}.
     *
     * <p>Interpolated rather than snapped, so the camera travels with the change instead of jumping at its
     * end — the same reasoning as the name wipe. A form with no size of its own resets to a player's.</p>
     */
    public static void apply(ServerPlayerEntity player, MorphState state, int ticks) {
        // Whatever an earlier build left on this player, every time: a form is applied on join and on
        // respawn as well, so this reaches anybody who logs in carrying one without a migration of its own.
        for (ScaleType retired : RETIRED) set(player, retired, 1.0F, 0);

        EntityType<?> type = state.kind() == MorphState.Kind.ENTITY ? state.entityType() : null;
        EntityDimensions dimensions = type == null ? null : type.getDimensions();

        if (dimensions == null) {
            reset(player, ticks);
            return;
        }

        float height = dimensions.height / PLAYER_HEIGHT;
        for (ScaleType scale : FOLLOWS_HEIGHT) set(player, scale, height, ticks);

        set(player, ScaleTypes.THIRD_PERSON, distanceScale(height), ticks);

        // Pace is deliberately NOT Pehkui's. It was, for one build: MOTION moves the body without telling
        // the game the player is fast, which fixes the lens — and made walking jitter, because the server
        // validates movement against a speed the client is no longer using. Between a stretched lens and
        // a body that rubber-bands, the lens is the one to fix elsewhere: the speed attribute is back in
        // MorphTraits, and MobFormFovMixin pins the field of view instead.
    }

    /** The camera's distance for a form this many players tall. See the constants above. */
    private static float distanceScale(float height) {
        return net.minecraft.util.math.MathHelper.clamp((float) Math.pow(height, DISTANCE_EXPONENT),
                MIN_DISTANCE_SCALE, MAX_DISTANCE_SCALE);
    }

    /**
     * Back to a player's — every scale this class sets, not some of them.
     *
     * <p>Listed from the same place they are set for exactly one reason: the third-person distance was set
     * in {@code apply} and reset nowhere, so unmorphing left the camera wherever the form had put it — a
     * hand's width behind your head after something small, and halfway to the horizon after the ender
     * dragon. Anything added to {@code apply} belongs here in the same edit.</p>
     */
    public static void reset(ServerPlayerEntity player, int ticks) {
        for (ScaleType scale : FOLLOWS_HEIGHT) set(player, scale, 1.0F, ticks);
        for (ScaleType retired : RETIRED) set(player, retired, 1.0F, 0);

        set(player, ScaleTypes.THIRD_PERSON, 1.0F, ticks);

        // Reset even though nothing sets it any more: one build did, and Pehkui keeps a scale in the
        // player's own data until something puts it back.
        set(player, ScaleTypes.MOTION, 1.0F, ticks);
    }

    private static void set(ServerPlayerEntity player, ScaleType type, float scale, int ticks) {
        ScaleData data = type.getScaleData(player);

        // Nothing to say, and saying it anyway costs a sync packet per type per call.
        if (Math.abs(data.getTargetScale() - scale) < 1.0e-4F) return;

        data.setScaleTickDelay(Math.max(0, ticks));
        data.setTargetScale(scale);
        data.markForSync(true);
    }
}
