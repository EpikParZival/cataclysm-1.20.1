package parzival.cataclysm.mixin.character.build.power.firedamage;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.firedamage.FireDamage;
import parzival.cataclysm.quirks.FireDamageQuirk;

/**
 * Single hook for every fire-damage multiplier: the global
 * {@link FireDamageQuirk} first, then Axel's {@link FireDamage} on the result.
 *
 * <p>See {@link FireDamage} for why this needs a mixin: Fabric's damage events can
 * only allow or deny damage, not change the amount, so multipliers have to be
 * applied at vanilla's own damage-scaling hook instead.</p>
 *
 * <p><b>Both multipliers must be chained here rather than split across two
 * mixins.</b> This injects at {@code RETURN} and calls {@code setReturnValue}
 * unconditionally, which cancels — so a second injector at the same {@code RETURN}
 * would be skipped whenever this one happened to apply first, silently dropping
 * one of the two multipliers depending on mixin ordering.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFireDamageMixin {

    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void cataclysm$scaleFireDamage(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        float scaled = FireDamageQuirk.modify(self, source, cir.getReturnValue());
        cir.setReturnValue(FireDamage.modify(self, source, scaled));
    }
}
