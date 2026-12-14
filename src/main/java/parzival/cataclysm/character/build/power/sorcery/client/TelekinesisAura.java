package parzival.cataclysm.character.build.power.sorcery.client;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/**
 * What telekinesis has hold of, glowing as the arm that holds it does (2026-11-06: "maybe the opponent affected should
 * also have a similar glow... it's not really the object itself, but the aura of the entity you're picking up"): its
 * own model drawn over again a little bigger than it, round its middle, in {@code SorceryArmGlow}'s streams of light,
 * in its holder's colour, breathing slowly; as strongly as {@link TelekinesisVisuals.Aura} says, so it flares as it is
 * taken hold of and dies away once let go. Its streams run on down the same columns, calm, unless its holder's style has
 * lightning (2026-12-13: "teleknisis still has some lighting too"), when they jump about and crackle. A feature of every living thing's renderer; the fog round it is
 * {@link TelekinesisVisuals}'.
 *
 * <p>Lit by itself, so it shows in the dark. Under a shader pack it is drawn on the eyes layer, as the arm's is.</p>
 */
public final class TelekinesisAura<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {

    /** How much bigger than the body the glow stands, round its middle. */
    private static final float GROW = 1.06F;

    private TelekinesisAura(FeatureRendererContext<T, M> context) {
        super(context);
    }

    public static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> add(renderer, helper));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void add(LivingEntityRenderer renderer, LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper) {
        helper.register(new TelekinesisAura(renderer));
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, int light, T entity, float limbAngle, float limbDistance,
                       float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (entity.isInvisible()) return;
        TelekinesisVisuals.Aura aura = TelekinesisVisuals.auraOf(entity.getId());
        if (aura == null) return;
        float time = entity.age + tickDelta;
        float power = aura.strength(tickDelta) * (0.42F + 0.08F * MathHelper.sin(time * 0.25F + entity.getId()));
        if (power < 0.01F) return;
        float[] rgb = SorceryVisuals.floats(aura.colour());
        // The model's own space is upside down, its feet 1.501 below where it starts.
        float middle = 1.501F - entity.getHeight() * 0.5F;
        matrices.push();
        matrices.translate(0.0F, middle, 0.0F);
        matrices.scale(GROW, GROW, GROW);
        matrices.translate(0.0F, -middle, 0.0F);
        getContextModel().render(matrices, SorceryArmGlow.swirl(consumers, entity.getId(), time, aura.electric()),
                LightmapTextureManager.MAX_LIGHT_COORDINATE,
                OverlayTexture.DEFAULT_UV, rgb[0] * power, rgb[1] * power, rgb[2] * power, 1.0F);
        matrices.pop();
    }
}
