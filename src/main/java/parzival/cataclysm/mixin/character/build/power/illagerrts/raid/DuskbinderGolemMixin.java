package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.*;
import net.minecraft.entity.passive.IronGolemEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(IronGolemEntity.class)
public abstract class DuskbinderGolemMixin implements Duskbinder.GolemStage {
    @Unique private static final TrackedData<Byte> CATACLYSM_DUSK_STAGE = DataTracker.registerData(IronGolemEntity.class,TrackedDataHandlerRegistry.BYTE);
    @Inject(method="initDataTracker",at=@At("TAIL"))
    private void cataclysm$startDusk(CallbackInfo ci){((IronGolemEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_DUSK_STAGE,(byte)0);}
    @Override public int cataclysm$duskStage(){return ((IronGolemEntity)(Object)this).getDataTracker().get(CATACLYSM_DUSK_STAGE);}
    @Override public void cataclysm$duskStage(int s){((IronGolemEntity)(Object)this).getDataTracker().set(CATACLYSM_DUSK_STAGE,(byte)s);}
    @Inject(method="tryAttack",at=@At("HEAD"),cancellable=true)
    private void cataclysm$guardAllies(Entity target,CallbackInfoReturnable<Boolean> ci){
        if(target instanceof LivingEntity living && Duskbinder.denyTarget((IronGolemEntity)(Object)this,living))ci.setReturnValue(false);
    }
}
