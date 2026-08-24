package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.morph.client.render.MorphFeatureContext;

/**
 * Marks the stretch where a feature renderer is drawing rather than the body.
 *
 * <p>Redirects the {@code render} call inside {@code LivingEntityRenderer}'s feature loop, which is
 * the one place every attachment goes through — armour, elytra, capes, held items, trinkets,
 * artifacts, cosmetics, and anything a modpack adds, since being in that list is what it means to
 * be attached to an entity.</p>
 *
 * <p><b>Redirecting the call site rather than the method.</b> {@code FeatureRenderer.render} is
 * abstract, so injecting into it reaches nothing — every subclass has its own override and a mixin
 * on the base class would apply to a method body that does not exist. The loop that invokes them is
 * concrete and singular, which makes it the only place this can be done once.</p>
 */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererFeatureScopeMixin {

    /** Logged once per class, not once per frame. */
    private static final java.util.Set<String> SEEN_FEATURES = new java.util.HashSet<>();

    @Redirect(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/feature/FeatureRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/entity/Entity;FFFFFF)V"))
    private void cataclysm$markFeature(FeatureRenderer<?, ?> feature, MatrixStack matrices,
                                       VertexConsumerProvider consumers, int light,
                                       net.minecraft.entity.Entity entity,
                                       float limbAngle, float limbDistance, float tickDelta,
                                       float animationProgress, float headYaw, float headPitch) {
        // Which feature renderers actually run during a transformation's nested passes. ETF's emissive
        // is drawn by one of these and its layer never appeared in any diagnostic, which leaves exactly
        // two possibilities: the renderer is not in the list, or it is and draws nothing. Naming them
        // separates those without another round of guessing.
        if (parzival.cataclysm.morph.client.render.FormClipProvider.DIAGNOSE
                && SEEN_FEATURES.add(feature.getClass().getName())) {
            parzival.cataclysm.Cataclysm.LOGGER.info("[MorphClip] feature renderer: {}",
                    feature.getClass().getName());
        }

        // ETF's is the one that matters: it runs and draws nothing, so read the two values its own
        // guard tests, off the renderer it tests them on.
        if (parzival.cataclysm.morph.client.render.FormClipProvider.DIAGNOSE
                && feature.getClass().getName().contains("ETFPlayerFeatureRenderer")) {
            String state = parzival.cataclysm.compat.EtfRenderContextCompat.describePlayerTexture(this);
            if (SEEN_FEATURES.add(state)) {
                parzival.cataclysm.Cataclysm.LOGGER.info("[MorphClip] {}", state);
            }
        }

        MorphFeatureContext.push();
        try {
            ((FeatureRenderer) feature).render(matrices, consumers, light, (LivingEntity) entity,
                    limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
        } finally {
            MorphFeatureContext.pop();
        }
    }
}
