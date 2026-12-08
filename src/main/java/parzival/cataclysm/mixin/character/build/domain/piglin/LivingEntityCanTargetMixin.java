package parzival.cataclysm.mixin.character.build.domain.piglin;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.domain.base.piglin.PiglinAura;

/**
 * Stops Nether/undead mobs from ever selecting a Pillager-Plus-style protected
 * player as a target in the first place, instead of fighting vanilla AI's own
 * re-targeting loop after the fact. See the "Why there's a mixin behind this"
 * note on {@link PiglinAura} for why the tick-based approach alone wasn't enough.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityCanTargetMixin {

    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPacifiedNetherTargeting(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (PiglinAura.blocksTargeting(self, target)) {
            cir.setReturnValue(false);
        }
    }
}
