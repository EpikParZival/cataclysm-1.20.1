package parzival.cataclysm.character.build.power.morphing.client.render;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;

/**
 * The space a transformation's rims live in: the body's own, upright, whatever pose it is in.
 *
 * <h2>Why the rims did not follow poses</h2>
 * <p>The rims are two planes, level in the space they are computed in, opening from half the form's
 * standing height. That space was the entity's: level with the world, feet at zero. Standing up, that
 * is the body's space too. It stops being so the moment vanilla poses the model:</p>
 *
 * <ul>
 *   <li><b>Swimming, crawling, gliding, the riptide spin, sleeping</b> — the whole model is rotated
 *   onto its side. Level planes then cut it lengthwise, top half from bottom half, instead of running
 *   from the middle out to the head and feet.</li>
 *   <li><b>Crouching</b> — nothing is rotated, but the model is lowered an eighth of a block and folded
 *   down to about a block and a half, and the rims were still sized for 1.8.</li>
 * </ul>
 *
 * <h2>Taken from the renderer, not worked out</h2>
 * <p>Vanilla's pose rotations live in {@code setupTransforms}, and the player's override of it is a
 * page of special cases — gliding alone reads the velocity and the roll. Rebuilding that here would be
 * wrong the first time a mod changed any of it. So the matrix is read either side of the call instead,
 * for every player the world render draws, and the difference between the two <em>is</em> the pose,
 * whoever wrote it. The body's yaw is taken back out, because the rims' waves have always stood still
 * as a body turns and there is no reason for that to change.</p>
 *
 * <p>It is last frame's pose, used this frame, because the rims must be known before the body is drawn.
 * Poses change over many frames — even dropping into a crawl eases in — so one frame behind is not
 * something anybody can see. A capture older than a quarter of a second counts as no capture.</p>
 *
 * <h2>Only for player-shaped forms</h2>
 * <p>A mob form is drawn by its own renderer through a proxy entity, not by the player's, and its
 * posture is its own. The pose applies when either end of the change is a player shape, which is when
 * the player's model is actually on screen.</p>
 */
public final class MorphPoseFrame {

    private static final float DEGREES = (float) (Math.PI / 180.0);

    /** A capture older than this is from a player not being drawn any more. */
    private static final long STALE_NANOS = 250_000_000L;

    /** How far vanilla drops a crouching player's model, in blocks — {@code getPositionOffset}. */
    private static final float CROUCH_DROP = 0.125F;

    /** How tall a crouching player stands, in blocks — the crouching pose's dimensions. */
    private static final float CROUCH_HEIGHT = 1.5F;

    private static final class Capture {
        final Matrix4f before = new Matrix4f();
        final Matrix4f bodyToEntity = new Matrix4f();
        float bodyYaw;
        boolean open;
        long nanos;
    }

    private static final Map<UUID, Capture> CAPTURES = new HashMap<>();

    /** Nothing to undo: the entity's space is already the body's. */
    private static final Matrix4f IDENTITY = new Matrix4f();

    private MorphPoseFrame() {
    }

    /**
     * Where a transformation's rims are computed, and how its heights map onto the body.
     *
     * @param bodyToEntity the pose: body space to entity space
     * @param entityToBody its inverse
     * @param bottom       where a form's feet sit in body space
     * @param scale        how much of a form's standing height it has in this pose
     * @param upright      whether the body's up is still the world's, so "the floor" still means y = 0
     */
    public record Frame(Matrix4f bodyToEntity, Matrix4f entityToBody, float bottom, float scale, boolean upright) {

        /** A height on a standing form, moved to where it is on the form in this pose. */
        public float height(float standing) {
            return bottom + standing * scale;
        }
    }

    /** The frame for this frame of a player's transformation. */
    public static Frame of(PlayerEntity player, MorphTransition transition) {
        boolean fromPlayer = playerShaped(transition.from());
        boolean toPlayer = playerShaped(transition.to());

        Matrix4f bodyToEntity = IDENTITY;
        if (fromPlayer || toPlayer) {
            Capture capture = CAPTURES.get(player.getUuid());
            if (capture != null && System.nanoTime() - capture.nanos < STALE_NANOS) {
                bodyToEntity = capture.bodyToEntity;
            }
        }

        Matrix4f pose = new Matrix4f(bodyToEntity);
        Matrix4f inverse = new Matrix4f(bodyToEntity).invert();
        boolean upright = pose.m11() > 0.98F;

        // Crouching folds the model rather than turning it, so it is a matter of heights, not of space.
        // Only when both ends are player-shaped: a mob on the other end has its own height, and fitting
        // the rims to a crouch would cut that short.
        if (fromPlayer && toPlayer && upright && player.isInSneakingPose()) {
            float scale = (CROUCH_HEIGHT + CROUCH_DROP) / MorphTransition.PLAYER_HEIGHT;
            return new Frame(pose, inverse, -CROUCH_DROP, scale, true);
        }

        return new Frame(pose, inverse, 0.0F, 1.0F, upright);
    }

    private static boolean playerShaped(MorphState state) {
        return state.kind() == MorphState.Kind.NONE || state.kind() == MorphState.Kind.PLAYER;
    }

    /** From the renderer, as {@code setupTransforms} begins. */
    public static void beforeTransforms(LivingEntity entity, MatrixStack matrices, float bodyYaw) {
        // Only the world's own draw of a player. A GUI preview poses the model for the screen, with its
        // own pitch and yaw, and would overwrite the real pose with that one.
        if (!(entity instanceof PlayerEntity) || !MorphLateGlow.deferring()) return;
        // Nor Iris's shadow pass, which draws the same player from the sun inside the world render. Only
        // the world's own draw is ever read back.
        if (parzival.cataclysm.compat.IrisCompat.renderingShadowPass()) return;

        Capture capture = CAPTURES.computeIfAbsent(entity.getUuid(), uuid -> new Capture());
        capture.before.set(matrices.peek().getPositionMatrix());
        capture.bodyYaw = bodyYaw;
        capture.open = true;
    }

    /** From the renderer, once {@code setupTransforms} — and any override of it — has returned. */
    public static void afterTransforms(LivingEntity entity, MatrixStack matrices) {
        if (!(entity instanceof PlayerEntity)) return;

        Capture capture = CAPTURES.get(entity.getUuid());
        if (capture == null || !capture.open) return;
        capture.open = false;

        // Everything setupTransforms applied, then the yaw it began with taken back off the end: what is
        // left is the pose, in a space that still turns with the world rather than with the body.
        capture.bodyToEntity.set(capture.before)
                .invert()
                .mul(matrices.peek().getPositionMatrix())
                .rotateY(-(180.0F - capture.bodyYaw) * DEGREES);
        capture.nanos = System.nanoTime();
    }

    /** Dropped on disconnect, with the renderer's other per-player caches. */
    public static void forget() {
        CAPTURES.clear();
    }
}
