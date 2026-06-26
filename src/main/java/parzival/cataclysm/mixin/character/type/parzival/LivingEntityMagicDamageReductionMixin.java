package parzival.cataclysm.mixin.character.type.parzival;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.type.parzival.ability.MagicDamageReduction;

/**
 * Halves magic damage taken by Parzival. See {@link MagicDamageReduction} for
 * why this needs a mixin: Fabric's damage events can only allow or deny
 * damage, not change the amount.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMagicDamageReductionMixin {

    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void cataclysm$reduceParzivalMagicDamage(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        cir.setReturnValue(MagicDamageReduction.modify(self, source, cir.getReturnValue()));
    }
}
