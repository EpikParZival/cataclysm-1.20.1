package parzival.cataclysm.mixin.scythe.client;

import dev.doctor4t.arsenal.client.render.feature.BackWeaponFeatureRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(value = BackWeaponFeatureRenderer.class, remap = false)
public abstract class DisabledArsenalBackWeaponFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$hideDisabledThrownScytheOnBack(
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
        if (ScytheBackSlotHelper.shouldHideBackWeaponRender(ScytheBackSlotHelper.getBackWeapon(player))) {
            ci.cancel();
        }
    }
}
