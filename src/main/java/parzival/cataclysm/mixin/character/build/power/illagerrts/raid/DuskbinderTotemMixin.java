package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(LivingEntity.class)
public abstract class DuskbinderTotemMixin {
    /** Runs before checking hands so the magical charge cannot take a player's equipped totem. */
    @Inject(method="tryUseTotem",at=@At("HEAD"),cancellable=true)
    private void cataclysm$duskWardLife(DamageSource source,CallbackInfoReturnable<Boolean> ci){
        if(Duskbinder.saveFromDeath((LivingEntity)(Object)this,source))ci.setReturnValue(true);
    }
}
