package parzival.cataclysm.mixin.hurling;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.hurling.HurlingPinning;

@Mixin(LivingEntity.class)
public abstract class PinnedLivingEntitySuffocationMixin {
    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void cataclysm$ignorePinnedSuffocation(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (source.isOf(DamageTypes.IN_WALL) && HurlingPinning.isEntityPinned(entity)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isInsideWall", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$notInsideWallWhilePinned(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (HurlingPinning.shouldSuppressInsideWall(entity)) {
            cir.setReturnValue(false);
        }
    }
}
