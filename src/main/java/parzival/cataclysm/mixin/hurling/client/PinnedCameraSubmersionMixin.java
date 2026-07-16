package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.hurling.HurlingPinning;

@Mixin(Camera.class)
public abstract class PinnedCameraSubmersionMixin {
    @Shadow private Entity focusedEntity;

    @Inject(method = "getSubmersionType", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hidePinnedInsideWallOverlay(CallbackInfoReturnable<CameraSubmersionType> cir) {
        if (focusedEntity instanceof LivingEntity living && HurlingPinning.shouldSuppressInsideWall(living)) {
            cir.setReturnValue(CameraSubmersionType.NONE);
        }
    }
}
