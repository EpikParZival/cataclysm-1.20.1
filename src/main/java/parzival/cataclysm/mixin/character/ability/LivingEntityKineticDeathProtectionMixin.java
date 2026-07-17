package parzival.cataclysm.mixin.character.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.ability.KineticDeathProtection;

/**
 * Clamps fall/kinetic damage so it can't kill the gods (Kjenta/Parzival)
 * unless they are already at half a heart. See {@link KineticDeathProtection}
 * for why this needs a mixin: Fabric's damage events can only allow or deny
 * damage, not change the amount.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityKineticDeathProtectionMixin {

    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void cataclysm$clampKineticDamage(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        cir.setReturnValue(KineticDeathProtection.modify(self, source, cir.getReturnValue()));
    }
}
