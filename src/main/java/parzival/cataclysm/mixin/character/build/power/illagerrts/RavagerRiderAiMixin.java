package parzival.cataclysm.mixin.character.build.power.illagerrts;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.RavagerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;

@Mixin(MobEntity.class)
public abstract class RavagerRiderAiMixin {
    @Inject(method = "tickNewAi", at = @At("HEAD"), cancellable = true)
    private void cataclysm$yieldToRavagerRider(CallbackInfo ci) {
        if ((Object) this instanceof RavagerEntity ravager && RavagerRiding.getRider(ravager) != null) {
            ravager.getVisibilityCache().clear();
            ravager.setTarget(null);
            ravager.getNavigation().stop();
            ci.cancel();
        }
    }
}
