package parzival.cataclysm.character.build.power.sorcery.client;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;
import parzival.cataclysm.compat.IrisCompat;

/**
 * The casting arm crackling with power while it holds a bolt or drives a beam, as if it were what feeds
 * them: streams of light running down the sleeve from the shoulder to the hand, in the caster's colour,
 * jumping from column to column every two ticks so it crackles, and brighter as a bolt grows. Crackling is lightning,
 * a style's ({@code SorceryVisuals.electric}, 2026-12-12): plainly the streams run on down the same columns and the
 * glow breathes steadily.
 *
 * <p>Drawn with the charged creeper's energy-swirl layer (additive, scrolling) but our own texture,
 * {@code sorcery_arm_energy.png}: greyscale, so the glow is the power's own colour. The creeper's swirl
 * is pale blue, and through it Parzival's lime had come out emerald; he liked that better, and his colour
 * is that green now. The texture's streams run down its columns, and the arm's side faces take the skin's
 * columns top to bottom, shoulder to hand, so scrolling it the other way sends them down the arm.
 *
 * <h2>On an arm of our own</h2>
 * <p>It was drawn on the player model's sleeve, and in the Modrinth client nothing showed (2026-10-20).
 * 3D Skin Layers gives each sleeve a mesh built only from the skin's own sleeve pixels and draws that in
 * the sleeve's place, whatever is drawn on it: a skin without sleeves left the glow nothing to be on.
 * Plain vanilla, as in the dev runs, draws the whole sleeve cuboid, which is why it showed there. It is now
 * drawn on cuboids of our own, the arm's shape a little larger than the sleeve, posed as the arm is: no
 * other mod knows they exist.</p>
 *
 * <h2>Under a shader pack</h2>
 * <p>That was not all of it: the Modrinth profile runs a shader pack (Solas), and a pack draws nothing of
 * the energy swirl's program it does not replace, which the creeper's swirl layer is (2026-10-20). Under
 * a pack it is drawn on the eyes layer instead, as everything else of Sorcery's is: lit by itself, added
 * as light. The eyes program has no texture matrix to scroll with, so the scroll is put into the texture
 * coordinates themselves as they are written ({@link Shifted}).</p>
 *
 * <p>Both arms, faintly, while the bubble
 * is up. Seen on the body as a feature of the player renderer, and on your own arm in first person
 * through {@code PlayerEntityRendererSorceryMixin}. The arcs along the arm are {@link SorceryVisuals}'.
 */
public final class SorceryArmGlow
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    /** The arm's shape, wide and slim, right and left, half a pixel larger all round than the arm. */
    private static final ModelPart WIDE_RIGHT = arm(-3.0F, 4.0F);
    private static final ModelPart SLIM_RIGHT = arm(-2.0F, 3.0F);
    private static final ModelPart WIDE_LEFT = arm(-1.0F, 4.0F);
    private static final ModelPart SLIM_LEFT = arm(-1.0F, 3.0F);

    private static ModelPart arm(float x, float width) {
        ModelPart.Cuboid cuboid = new ModelPart.Cuboid(40, 16, x, -2.0F, -2.0F, width, 12.0F, 4.0F, 0.5F, 0.5F, 0.5F,
                false, 64.0F, 64.0F, EnumSet.allOf(Direction.class));
        return new ModelPart(List.of(cuboid), Map.of());
    }

    /** Ours for {@code player}'s {@code side}, posed as {@code pose} (the model's own arm) is. */
    private static ModelPart ours(AbstractClientPlayerEntity player, Arm side, ModelPart pose) {
        boolean slim = "slim".equals(player.getModel());
        ModelPart part = side == Arm.LEFT ? (slim ? SLIM_LEFT : WIDE_LEFT) : (slim ? SLIM_RIGHT : WIDE_RIGHT);
        part.copyTransform(pose);
        return part;
    }

    /** Streams of light down the columns, greyscale; see the class comment. */
    private static final Identifier SWIRL = new Identifier("cataclysm", "textures/entity/sorcery_arm_energy.png");

    private SorceryArmGlow(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer player) helper.register(new SorceryArmGlow(player));
        });
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw,
                       float headPitch) {
        if (player.isInvisible()) return;
        PlayerEntityModel<AbstractClientPlayerEntity> posed = getContextModel();
        SorceryClient.Seen seen = SorceryClient.SEEN.get(player.getId());
        if ((seen != null && seen.flags != 0) || TelekinesisClient.active(player.getId())) {
            SorceryHand.captureBody(player, matrices, posed.rightArm, posed.leftArm);
        }
        float time = player.age + tickDelta;
        float right = glow(player, Arm.RIGHT, time);
        float left = glow(player, Arm.LEFT, time);
        if (right <= 0.0F && left <= 0.0F) return;
        VertexConsumer buffer = buffer(consumers, player, time);
        if (right > 0.0F) draw(ours(player, Arm.RIGHT, posed.rightArm), matrices, buffer, light, colourOf(player, Arm.RIGHT), right);
        if (left > 0.0F) draw(ours(player, Arm.LEFT, posed.leftArm), matrices, buffer, light, colourOf(player, Arm.LEFT), left);
    }

    /** From {@code PlayerEntityRendererSorceryMixin}: the same over your own arm, in first person. */
    public static void firstPerson(PlayerEntityRenderer renderer, MatrixStack matrices, VertexConsumerProvider consumers,
                                   int light, AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve) {
        Arm side = arm == renderer.getModel().leftArm ? Arm.LEFT : Arm.RIGHT;
        float time = player.age + MinecraftClient.getInstance().getTickDelta();
        float power = glow(player, side, time);
        if (power <= 0.0F) return;
        draw(ours(player, side, arm), matrices, buffer(consumers, player, time), light, colourOf(player, side), power);
    }

    /**
     * How brightly the arm on {@code side} glows: Sorcery's crackle, or telekinesis's where that is the brighter,
     * softer, breathing slowly rather than crackling (2026-10-22: "soft glows to the arm").
     */
    private static float glow(AbstractClientPlayerEntity player, Arm side, float time) {
        float sorcery = SorceryClient.armGlow(player, side);
        float telekinesis = TelekinesisClient.armGlow(player, side);
        if (sorcery >= telekinesis) return sorcery * flicker(player, time, side == Arm.LEFT ? 1 : 0);
        return telekinesis * (0.85F + 0.15F * MathHelper.sin(time * 0.25F + player.getId()));
    }

    /** The colour of the arm's glow: whichever power's is the brighter. */
    private static int colourOf(AbstractClientPlayerEntity player, Arm side) {
        return SorceryClient.armGlow(player, side) >= TelekinesisClient.armGlow(player, side)
                ? SorceryClient.colourOf(player) : TelekinesisClient.colourOf(player);
    }

    /** From {@code PlayerEntityRendererSorceryMixin}, for every first-person arm drawn: where its hand is. */
    public static void capture(PlayerEntityRenderer renderer, MatrixStack matrices, ModelPart arm) {
        Arm side = arm == renderer.getModel().leftArm ? Arm.LEFT : Arm.RIGHT;
        SorceryHand.capture(matrices, arm, side, MinecraftClient.getInstance().getTickDelta());
    }

    /** The buffer for the glow this frame: the swirl's own, or under a shader pack the eyes', scrolled by hand. */
    private static VertexConsumer buffer(VertexConsumerProvider consumers, AbstractClientPlayerEntity player, float time) {
        return swirl(consumers, player.getId(), time, SorceryVisuals.electric(player.getId()));
    }

    /**
     * The same glow's buffer for anything, {@code id} to keep its streams' jumps its own, its streams jumping columns
     * only if {@code jumps} (lightning, a style's: {@code SorceryVisuals.electric}): for {@link TelekinesisAura} too,
     * what telekinesis holds glowing as the arm holding it does (crackling whoever held it until 2026-12-13).
     */
    static VertexConsumer swirl(VertexConsumerProvider consumers, int id, float time, boolean jumps) {
        if (!IrisCompat.shaderPackInUse()) return consumers.getBuffer(layer(id, time, jumps));
        return new Shifted(consumers.getBuffer(RenderLayer.getEyes(SWIRL)), jumpOf(id, time, jumps), scrollOf(time));
    }

    /**
     * The streams running down the arm (the offset going back makes the pattern go forward, to the hand,
     * the length of an arm in about five ticks), and jumping sideways to other columns every two ticks.
     */
    private static RenderLayer layer(int id, float time, boolean jumps) {
        return RenderLayer.getEnergySwirl(SWIRL, jumpOf(id, time, jumps), scrollOf(time));
    }

    private static float jumpOf(int id, float time, boolean jumps) {
        return SorceryVisuals.noise(id, jumps ? (int) (time / 2.0F) : 0) % 1.0F;
    }

    private static float scrollOf(float time) {
        return (1.0F - (time * 0.0375F) % 1.0F) % 1.0F;
    }

    /**
     * A buffer that moves every texture coordinate written to it by an offset: what the swirl's texture
     * matrix does, for a program that has none. The texture repeats, so any offset lands on it.
     */
    private record Shifted(VertexConsumer into, float du, float dv) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            into.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            into.color(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            into.texture(u + du, v + dv);
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            into.overlay(u, v);
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            into.light(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            into.normal(x, y, z);
            return this;
        }

        @Override
        public void next() {
            into.next();
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
                           int overlay, int light, float normalX, float normalY, float normalZ) {
            into.vertex(x, y, z, red, green, blue, alpha, u + du, v + dv, overlay, light, normalX, normalY, normalZ);
        }

        @Override
        public void fixedColor(int red, int green, int blue, int alpha) {
            into.fixedColor(red, green, blue, alpha);
        }

        @Override
        public void unfixColor() {
            into.unfixColor();
        }
    }

    /** A little unsteady, as crackling light is; calm, breathing steadily. */
    private static float flicker(AbstractClientPlayerEntity player, float time, int arm) {
        if (!SorceryVisuals.electric(player.getId())) return 0.9F + 0.1F * MathHelper.sin(time * 0.3F + player.getId() + arm);
        return 0.75F + 0.25F * SorceryVisuals.noise(player.getId() * 3 + arm, (int) time);
    }

    private static void draw(ModelPart arm, MatrixStack matrices, VertexConsumer buffer, int light, int colour, float power) {
        float[] rgb = SorceryVisuals.floats(colour);
        arm.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV, rgb[0] * power, rgb[1] * power, rgb[2] * power, 1.0F);
    }
}
