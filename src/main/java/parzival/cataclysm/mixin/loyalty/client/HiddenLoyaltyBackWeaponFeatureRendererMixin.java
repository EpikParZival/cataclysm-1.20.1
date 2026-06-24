package parzival.cataclysm.mixin.loyalty.client;

import dev.doctor4t.arsenal.client.render.feature.BackWeaponFeatureRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(value = BackWeaponFeatureRenderer.class, remap = false)
public abstract class HiddenLoyaltyBackWeaponFeatureRendererMixin {
    @Inject(method = "4render", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$hideThrownLoyaltyPlaceholderOnBack(
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            AbstractClientPlayerEntity player,
            float limbAngle,
            float limbDistance,
            float tickDelta,
            float animationProgress,
            float headYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (LoyaltySlotReturnHelper.shouldHideStack(LoyaltySlotReturnHelper.getBackWeapon(player))) {
            ci.cancel();
        }
    }
}
