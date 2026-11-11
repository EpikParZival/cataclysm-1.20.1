package parzival.cataclysm.mixin.combat;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.combat.kinetic.Kinetics;

/** Knocked back: sent flying, by whoever last struck them ({@code Kinetics.launched}), so a wall they meet soon after hurts. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityKineticMixin {

    @Inject(method = "takeKnockback", at = @At("TAIL"))
    private void cataclysm$launched(double strength, double x, double z, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        Kinetics.launched(self, self.getAttacker(), false);
    }
}
