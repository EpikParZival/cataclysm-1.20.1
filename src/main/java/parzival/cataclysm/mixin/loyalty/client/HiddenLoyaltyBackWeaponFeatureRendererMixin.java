package parzival.cataclysm.mixin.loyalty.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Pseudo
@Mixin(targets = "dev.doctor4t.arsenal.client.render.feature.BackWeaponFeatureRenderer", remap = false)
public abstract class HiddenLoyaltyBackWeaponFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$hideThrownLoyaltyPlaceholderOnBack(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch, CallbackInfo ci) {
        if (LoyaltySlotReturnHelper.shouldHideBackWeaponRender(LoyaltySlotReturnHelper.getBackWeapon(player))) {
            ci.cancel();
        }
    }
}
