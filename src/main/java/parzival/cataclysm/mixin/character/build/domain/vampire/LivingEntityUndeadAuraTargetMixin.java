package parzival.cataclysm.mixin.character.build.domain.vampire;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.domain.overlay.vampire.UndeadAura;

/**
 * An undead mob Scott has not provoked cannot choose him — nor keep him, since the target goals ask this
 * again every tick. See {@link UndeadAura}.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityUndeadAuraTargetMixin {

    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void cataclysm$undeadSpareScott(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (UndeadAura.blocksTargeting((LivingEntity) (Object) this, target)) {
            cir.setReturnValue(false);
        }
    }
}
