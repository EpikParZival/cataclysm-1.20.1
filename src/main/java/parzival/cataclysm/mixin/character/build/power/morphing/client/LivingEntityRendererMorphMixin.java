package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphPoseFrame;

/**
 * Every morph hook on {@code LivingEntityRenderer}.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code LivingEntityRendererFeatureScopeMixin}, {@code LivingEntityRendererPoseFrameMixin}, {@code MorphRidingPoseMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMorphMixin {

    // ================================================================================================
    // LivingEntityRendererFeatureScopeMixin
    // ================================================================================================
    /*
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
        if (parzival.cataclysm.character.build.power.morphing.client.render.FormClipProvider.DIAGNOSE
                && SEEN_FEATURES.add(feature.getClass().getName())) {
            parzival.cataclysm.Cataclysm.LOGGER.info("[MorphClip] feature renderer: {}",
                    feature.getClass().getName());
        }

        // ETF's is the one that matters: it runs and draws nothing, so read the two values its own
        // guard tests, off the renderer it tests them on.
        if (parzival.cataclysm.character.build.power.morphing.client.render.FormClipProvider.DIAGNOSE
                && feature.getClass().getName().contains("ETFPlayerFeatureRenderer")) {
            String state = parzival.cataclysm.compat.EtfRenderContextCompat.describePlayerTexture(this);
            if (SEEN_FEATURES.add(state)) {
                parzival.cataclysm.Cataclysm.LOGGER.info("[MorphClip] {}", state);
            }
        }

        MorphRenderScopes.pushFeature();
        try {
            ((FeatureRenderer) feature).render(matrices, consumers, light, (LivingEntity) entity,
                    limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
        } finally {
            MorphRenderScopes.popFeature();
        }
    }

    // ================================================================================================
    // LivingEntityRendererPoseFrameMixin
    // ================================================================================================
    /*
     * Reads the pose a player's model is drawn in, for the transformation's rims. See {@link MorphPoseFrame}.
     *
     * <h2>Either side of the call, and why the two ends are hooked differently</h2>
     * <p>The start is the head of {@code LivingEntityRenderer.setupTransforms}. The player's renderer
     * overrides that method, but every branch of its override calls this one first, before it rotates
     * anything — so the head of the base method still sees the matrix untouched, and it is the one place
     * that also has the body yaw the rotation began with.</p>
     *
     * <p>The end is <em>after the call</em> in {@code render}, not the tail of the method, because the tail
     * of the base method is reached in the middle of the player's override — before the swimming and
     * gliding rotations have been applied at all. After the call site, whatever override ran has finished.</p>
     */

    private static final String RENDER =
            "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;"
                    + "Lnet/minecraft/client/render/VertexConsumerProvider;I)V";

    private static final String SETUP_TRANSFORMS =
            "Lnet/minecraft/client/render/entity/LivingEntityRenderer;setupTransforms("
                    + "Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/util/math/MatrixStack;FFF)V";

    @Inject(method = "setupTransforms", at = @At("HEAD"))
    private void cataclysm$beforePose(LivingEntity entity, MatrixStack matrices, float animationProgress,
                                      float bodyYaw, float tickDelta, CallbackInfo ci) {
        MorphPoseFrame.beforeTransforms(entity, matrices, bodyYaw);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = SETUP_TRANSFORMS, shift = At.Shift.AFTER))
    private void cataclysm$afterPose(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        MorphPoseFrame.afterTransforms(entity, matrices);
    }

    // ================================================================================================
    // MorphRidingPoseMixin
    // ================================================================================================
    /*
     * Sits a <em>mob</em> morph down when its wearer is riding something.
     *
     * <p>{@code LivingEntityRenderer.render} opens with {@code model.riding = entity.hasVehicle()}, and
     * that single boolean is what folds a model's legs into a saddle — it is why a zombie on a horse
     * sits instead of standing on its back. A proxy has no vehicle and never can, since it is not in
     * the world at all, so a mounted mob morph rode bolt upright.</p>
     *
     * <p>Redirected rather than given a real vehicle: making the proxy an actual passenger of the horse
     * would drag in position handling, dismount handling and passenger lists, all to change the value
     * of a render flag. Ordinal 0 because this is the first of three {@code hasVehicle} calls in the
     * method and the only one feeding {@code riding} — the later two decide shadow and nameplate
     * behaviour, which should keep answering about the proxy itself.</p>
     *
     * <p><b>Player forms do not come through here</b>, and no longer need to: they are drawn as the
     * wearer's own entity, which is genuinely in the boat. This mixin exists only for the forms that
     * still require a separate body to read a different model from.</p>
     */

    @Redirect(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;hasVehicle()Z",
                    ordinal = 0))
    private boolean cataclysm$rideAsTheWearerDoes(LivingEntity entity) {
        PlayerEntity wearer = ClientMorphs.ownerOfProxy(entity);
        return wearer != null ? wearer.hasVehicle() : entity.hasVehicle();
    }
}
