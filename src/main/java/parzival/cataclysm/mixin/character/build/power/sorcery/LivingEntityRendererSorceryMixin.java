package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryFall;

/**
 * Bodies, as Sorcery leaves them (2026-10-20).
 *
 * <p>Paralysed by a stun blast, a body's limbs lock where they were as it struck: everything its pose is
 * worked out from, the limbs' swing and speed, its age (which idle sways run off), its arm's swing, and
 * which way its body and head face, is held at what it was the first time it was drawn stunned, until
 * the stun ends ({@code SorceryClient.frozen}). The body is held still as well ({@code Sorcery.heldStill}).</p>
 *
 * <p>Blown apart by a bolt or shattered by a stun blast, a body is not drawn while it lies dead: its pixels
 * are the visuals' now ({@code SorceryClient.hidden}).</p>
 *
 * <p>Knocked out of the air by a stun, a body tumbles as it plummets, turned about its middle once the renderer has
 * turned it its way ({@code SorceryFall.tumble}, 2026-12-13).</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererSorceryMixin {

    private static final String RENDER =
            "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V";

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
    private void cataclysm$gone(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        if (SorceryClient.hidden(entity)) ci.cancel();
    }

    @Inject(method = "setupTransforms", at = @At("TAIL"))
    private void cataclysm$tumble(LivingEntity entity, MatrixStack matrices, float animationProgress, float bodyYaw,
                                  float tickDelta, CallbackInfo ci) {
        SorceryFall.tumble(entity, matrices, tickDelta);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LimbAnimator;getSpeed(F)F"))
    private float cataclysm$limbSpeed(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.LIMB_SPEED, live);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LimbAnimator;getPos(F)F"))
    private float cataclysm$limbPos(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.LIMB_POS, live);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getAnimationProgress(Lnet/minecraft/entity/LivingEntity;F)F"))
    private float cataclysm$age(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.AGE, live);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getHandSwingProgress(Lnet/minecraft/entity/LivingEntity;F)F"))
    private float cataclysm$swing(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.SWING, live);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/math/MathHelper;lerpAngleDegrees(FFF)F", ordinal = 0))
    private float cataclysm$bodyYaw(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.BODY_YAW, live);
    }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/math/MathHelper;lerpAngleDegrees(FFF)F", ordinal = 1))
    private float cataclysm$headYaw(float live, @Local(argsOnly = true) LivingEntity entity) {
        return SorceryClient.frozen(entity, SorceryClient.HEAD_YAW, live);
    }
}
