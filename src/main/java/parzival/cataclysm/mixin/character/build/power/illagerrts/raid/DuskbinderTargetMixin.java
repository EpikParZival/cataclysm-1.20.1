package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(MobEntity.class)
public abstract class DuskbinderTargetMixin {
    @Inject(method="setTarget",at=@At("HEAD"),cancellable=true)
    private void cataclysm$boundTarget(LivingEntity target,CallbackInfo ci){
        if(Duskbinder.denyTarget((MobEntity)(Object)this,target))ci.cancel();
    }
}
