package parzival.cataclysm.mixin.character.type.axel;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.type.axel.ability.FireDamage;

/**
 * Scales fire damage taken by Axel. See {@link FireDamage} for why this needs
 * a mixin: Fabric's damage events can only allow or deny damage, not change
 * the amount, so the multiplier has to be applied at vanilla's own damage-
 * scaling hook instead.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFireDamageMixin {

    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void cataclysm$scaleAxelFireDamage(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        cir.setReturnValue(FireDamage.modify(self, source, cir.getReturnValue()));
    }
}
