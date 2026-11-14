package parzival.cataclysm.character.build.power.sorcery.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * Where your own hand is in first person, for what is drawn at it: the bolt you hold, the beam's root,
 * the power running into it.
 *
 * <h2>The hand and the world are seen through different lenses</h2>
 * <p>Minecraft draws the first-person arm through a fixed 70 degree view and the world through yours
 * (a wider one when sprinting or flying). Anything placed in the world a fixed way from the camera, as
 * the bolt in the hand was, comes out somewhere else on screen from the arm at any other field of view
 * (2026-10-20: at 110, and flying, it floated well inside the arm). So the hand is taken from the arm as
 * it is actually drawn ({@code PlayerEntityRendererSorceryMixin}, a frame late, which the arm's own slow
 * sway hides), and put into the world at the same depth, its distance from the middle of the view
 * scaled by how much wider the world's view is than the arm's, so it lands on the same pixel. The view
 * bob is in the arm's matrix and in the world's projection both; it is taken out of the arm's so it is
 * not counted twice. The screen shake is the world's alone, so it is undone for the hand.</p>
 *
 * <p>When the arm is not drawn (something held in the hand), a point near where an empty hand would be
 * stands in for it, through the same lens. Only for your own view from your own eyes: in freecam, or
 * anything else that takes the camera off you, your hand is your body's ({@code SorceryVisuals.firstPerson}).</p>
 */
public final class SorceryHand {

    /** The fingertips and the shoulder, right and left, in the arm's view, bob removed; the frame each was. */
    private static final Vector3f[] TIP = {new Vector3f(0.147F, -0.137F, -0.6F), new Vector3f(-0.147F, -0.137F, -0.6F)};
    private static final Vector3f[] SHOULDER = {new Vector3f(0.3F, -0.36F, -0.12F), new Vector3f(-0.3F, -0.36F, -0.12F)};
    private static final long[] SEEN_AT = {-100L, -100L};
    private static final Vector3f[] FALLBACK_TIP = {new Vector3f(0.147F, -0.137F, -0.6F), new Vector3f(-0.147F, -0.137F, -0.6F)};
    private static final Vector3f[] FALLBACK_SHOULDER = {new Vector3f(0.3F, -0.36F, -0.12F), new Vector3f(-0.3F, -0.36F, -0.12F)};

    /** Frames drawn, counted at the end of each world. */
    private static long frame;
    /** Inside the world's late draw: positions for drawing, the shake undone. */
    static boolean drawing;

    private SorceryHand() {
    }

    /** A frame of the world is being drawn. */
    static void frame() {
        frame++;
    }

    /**
     * From {@code PlayerEntityRendererSorceryMixin}, the arm just drawn: where its fingertips and shoulder
     * are in the arm's view, from the matrix it was drawn with and its own pose.
     */
    static void capture(MatrixStack matrices, ModelPart arm, Arm side, float tickDelta) {
        Matrix4f m = new Matrix4f(matrices.peek().getPositionMatrix());
        m.translate(arm.pivotX / 16.0F, arm.pivotY / 16.0F, arm.pivotZ / 16.0F);
        if (arm.pitch != 0.0F || arm.yaw != 0.0F || arm.roll != 0.0F) {
            m.rotate(new Quaternionf().rotationZYX(arm.roll, arm.yaw, arm.pitch));
        }
        float x = (side == Arm.LEFT ? 1.0F : -1.0F) / 16.0F;
        Matrix4f unbob = bob(MinecraftClient.getInstance(), tickDelta).invert();
        int i = side == Arm.LEFT ? 1 : 0;
        // In the hand rather than past the fingertips: held, the bigger part of it in the fist.
        unbob.transformPosition(m.transformPosition(x, 8.5F / 16.0F, -0.5F / 16.0F, new Vector3f()), TIP[i]);
        unbob.transformPosition(m.transformPosition(x, -1.0F / 16.0F, 0.0F, new Vector3f()), SHOULDER[i]);
        SEEN_AT[i] = frame;
    }

    /**
     * Where the hand on {@code side} holds what it holds, in the world, as your view sees it now: in the
     * hand, and drawn a little in towards the middle of the view, the way it is reached out to the aim.
     */
    static Vec3d tip(MinecraftClient client, Arm side, float tickDelta) {
        Vector3f hand = point(side, false);
        return toWorld(client, new Vector3f(hand.x * INWARD, hand.y * INWARD, hand.z), tickDelta);
    }

    /** How far towards the middle of the view the held point is drawn (1 for not at all). */
    private static final float INWARD = 0.76F;

    static Vec3d shoulder(MinecraftClient client, Arm side, float tickDelta) {
        return toWorld(client, point(side, true), tickDelta);
    }

    /**
     * How much bigger something drawn at the hand must be to look the size it would beside the arm: the
     * lens, and the hand's depth (things were sized for a hand 0.6 out at 110 degrees).
     */
    static float scale(MinecraftClient client, Arm side, float tickDelta) {
        float depth = Math.max(0.2F, -point(side, false).z);
        return 0.49F * depth * lens(client, tickDelta);
    }

    private static Vector3f point(Arm side, boolean shoulder) {
        int i = side == Arm.LEFT ? 1 : 0;
        boolean fresh = frame - SEEN_AT[i] <= 3L;
        if (shoulder) return fresh ? SHOULDER[i] : FALLBACK_SHOULDER[i];
        return fresh ? TIP[i] : FALLBACK_TIP[i];
    }

    /** How much wider the world's view is than the arm's, as the tangents of their half angles. */
    private static float lens(MinecraftClient client, float tickDelta) {
        Camera camera = client.gameRenderer.getCamera();
        double world = client.gameRenderer.getFov(camera, tickDelta, true);
        double hand = client.gameRenderer.getFov(camera, tickDelta, false);
        double a = Math.tan(Math.toRadians(MathHelper.clamp(world, 1.0D, 179.0D)) * 0.5D);
        double b = Math.tan(Math.toRadians(MathHelper.clamp(hand, 1.0D, 179.0D)) * 0.5D);
        return (float) (a / Math.max(1.0E-4D, b));
    }

    private static Vec3d toWorld(MinecraftClient client, Vector3f arm, float tickDelta) {
        Camera camera = client.gameRenderer.getCamera();
        float k = lens(client, tickDelta);
        float x = arm.x * k;
        float y = arm.y * k;
        float ahead = -arm.z;
        // The camera's own frame: +z ahead, +y up, +x to the left.
        Vector3f forward = camera.getHorizontalPlane();
        Vector3f up = camera.getVerticalPlane();
        Vector3f left = camera.getDiagonalPlane();
        Vector3f relative = new Vector3f(
                forward.x * ahead + up.x * y - left.x * x,
                forward.y * ahead + up.y * y - left.y * x,
                forward.z * ahead + up.z * y - left.z * x);
        if (drawing) CataclysmScreenShakeClient.unshaken(relative);
        return camera.getPos().add(relative.x, relative.y, relative.z);
    }

    /** The view bob and the tilt from being hurt, as vanilla puts them on the arm's matrix this frame. */
    private static Matrix4f bob(MinecraftClient client, float tickDelta) {
        Matrix4f m = new Matrix4f();
        if (client.getCameraEntity() instanceof LivingEntity living) {
            float hurt = living.hurtTime - tickDelta;
            if (living.isDead()) {
                float dying = Math.min(living.deathTime + tickDelta, 20.0F);
                m.rotate(RotationAxis.POSITIVE_Z.rotationDegrees(40.0F - 8000.0F / (dying + 200.0F)));
            }
            if (hurt >= 0.0F && living.maxHurtTime > 0) {
                hurt /= living.maxHurtTime;
                hurt = MathHelper.sin(hurt * hurt * hurt * hurt * MathHelper.PI);
                float tilt = living.getDamageTiltYaw();
                m.rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-tilt));
                m.rotate(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-hurt * 14.0D * client.options.getDamageTiltStrength().getValue())));
                m.rotate(RotationAxis.POSITIVE_Y.rotationDegrees(tilt));
            }
        }
        if (client.options.getBobView().getValue() && client.getCameraEntity() instanceof PlayerEntity player) {
            float step = player.horizontalSpeed - player.prevHorizontalSpeed;
            float g = -(player.horizontalSpeed + step * tickDelta);
            float h = MathHelper.lerp(tickDelta, player.prevStrideDistance, player.strideDistance);
            m.translate(MathHelper.sin(g * MathHelper.PI) * h * 0.5F, -Math.abs(MathHelper.cos(g * MathHelper.PI) * h), 0.0F);
            m.rotate(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(g * MathHelper.PI) * h * 3.0F));
            m.rotate(RotationAxis.POSITIVE_X.rotationDegrees(Math.abs(MathHelper.cos(g * MathHelper.PI - 0.2F) * h) * 5.0F));
        }
        return m;
    }

    /**
     * Where your own hand on {@code side} is, in the world, as your view sees it: the hand itself, not drawn in
     * towards the aim as {@link #tip} is (for the mending beams, which leave the hands).
     */
    static Vec3d hand(MinecraftClient client, Arm side, float tickDelta) {
        return toWorld(client, point(side, false), tickDelta);
    }

    // -------------------------------------------------------------------------
    // Hands on bodies (2026-10-21: the mending beams "float slightly above" them, worked out from the pose)
    // -------------------------------------------------------------------------

    /** The world's view matrix this frame, undone: from a model's drawn position back to the world. */
    private static Matrix4f unview = new Matrix4f();
    private static Vec3d viewFrom = Vec3d.ZERO;
    /** Each body's hands, right and left, as last drawn, and the frame they were. */
    private static final java.util.Map<Integer, Vec3d[]> BODY_HANDS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Long> BODY_AT = new java.util.HashMap<>();

    /** Before the entities are drawn: the view they are drawn through. */
    static void view(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
        if (context.matrixStack() == null) return;
        unview = new Matrix4f(context.matrixStack().peek().getPositionMatrix()).invert();
        viewFrom = context.camera().getPos();
    }

    /**
     * From {@code SorceryArmGlow}, as a body is drawn: where its hands are, from the matrix the model is drawn
     * with and its arms as they are posed, at the palm.
     */
    static void captureBody(LivingEntity entity, MatrixStack matrices, ModelPart right, ModelPart left) {
        Vec3d[] hands = BODY_HANDS.computeIfAbsent(entity.getId(), id -> new Vec3d[2]);
        hands[0] = bodyPoint(matrices, right, -1.0F);
        hands[1] = bodyPoint(matrices, left, 1.0F);
        BODY_AT.put(entity.getId(), frame);
    }

    private static Vec3d bodyPoint(MatrixStack matrices, ModelPart arm, float side) {
        Matrix4f m = new Matrix4f(matrices.peek().getPositionMatrix());
        m.translate(arm.pivotX / 16.0F, arm.pivotY / 16.0F, arm.pivotZ / 16.0F);
        if (arm.pitch != 0.0F || arm.yaw != 0.0F || arm.roll != 0.0F) {
            m.rotate(new Quaternionf().rotationZYX(arm.roll, arm.yaw, arm.pitch));
        }
        Vector3f drawn = m.transformPosition(side / 16.0F, 10.5F / 16.0F, 0.0F, new Vector3f());
        Vector3f world = unview.transformPosition(drawn, new Vector3f());
        return viewFrom.add(world.x, world.y, world.z);
    }

    /** Where a body's hand on {@code side} was drawn lately, or null. */
    @org.jetbrains.annotations.Nullable
    static Vec3d bodyHand(int id, Arm side) {
        Long at = BODY_AT.get(id);
        if (at == null || frame - at > 3L) return null;
        return BODY_HANDS.get(id)[side == Arm.LEFT ? 1 : 0];
    }

    static void forget() {
        BODY_HANDS.keySet().removeIf(id -> frame - BODY_AT.getOrDefault(id, 0L) > 100L);
        BODY_AT.keySet().retainAll(BODY_HANDS.keySet());
    }

    /** Whether the arm on {@code side} has been drawn lately, and the hand is where it shows. */
    static boolean drawn(Arm side) {
        return frame - SEEN_AT[side == Arm.LEFT ? 1 : 0] <= 3L;
    }
}
