package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(Entity.class)
public abstract class PinnedEntityInsideWallMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "isInsideWall", at = @At("HEAD"), cancellable = true)
    private void cataclysm$notInsideWallWhenPinned(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof LivingEntity living && ScythePinning.shouldSuppressInsideWall(living)) {
            cir.setReturnValue(false);
        }
    }
}
