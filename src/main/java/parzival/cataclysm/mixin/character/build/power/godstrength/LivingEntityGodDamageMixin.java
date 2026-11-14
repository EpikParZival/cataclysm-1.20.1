package parzival.cataclysm.mixin.character.build.power.godstrength;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.godstrength.GodAbility;

/**
 * Applies {@link GodAbility}'s two damage modifiers — half magic damage and the
 * kinetic-death clamp — in one pass over {@code modifyAppliedDamage}'s result.
 *
 * <p>A single source is either magic or kinetic, never both, so the two calls
 * don't interfere; folding them into one mixin replaces the three near-identical
 * per-character mixins this used to need. It composes with the other
 * {@code modifyAppliedDamage} mixins (e.g. Axel's fire) since each reads and
 * rewrites {@code cir}.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityGodDamageMixin {

    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void cataclysm$applyGodDamageModifiers(DamageSource source, float amount,
                                                   CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        float value = cir.getReturnValue();
        value = GodAbility.modifyMagicDamage(self, source, value);
        value = GodAbility.modifyKineticDamage(self, source, value);
        cir.setReturnValue(value);
    }
}
