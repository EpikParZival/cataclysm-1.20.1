package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.entity.LivingEntity;
import net.minecraft.world.World;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.entity.data.*;
import net.minecraft.entity.mob.EvokerFangsEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(EvokerFangsEntity.class)
public abstract class DuskbinderFangsMixin implements Duskbinder.Giant {
    @Unique private static final TrackedData<Boolean> CATACLYSM_DUSK_JAW=DataTracker.registerData(EvokerFangsEntity.class,TrackedDataHandlerRegistry.BOOLEAN);
    @Unique private static final TrackedData<Boolean> CATACLYSM_DUSK_QUIET=DataTracker.registerData(EvokerFangsEntity.class,TrackedDataHandlerRegistry.BOOLEAN);
    @Inject(method="initDataTracker",at=@At("TAIL"))
    private void cataclysm$initJaw(CallbackInfo ci){((EvokerFangsEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_DUSK_JAW,false);((EvokerFangsEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_DUSK_QUIET,false); }
    @Override public boolean cataclysm$isGiant(){return ((EvokerFangsEntity)(Object)this).getDataTracker().get(CATACLYSM_DUSK_JAW);}
    @Override public void cataclysm$setGiant(boolean v){((EvokerFangsEntity)(Object)this).getDataTracker().set(CATACLYSM_DUSK_JAW,v);}
    @Override public boolean cataclysm$quietFang(){return ((EvokerFangsEntity)(Object)this).getDataTracker().get(CATACLYSM_DUSK_QUIET);}
    @Override public void cataclysm$markQuietFang(){((EvokerFangsEntity)(Object)this).getDataTracker().set(CATACLYSM_DUSK_QUIET,true);}
    @WrapWithCondition(method="tick",at=@At(value="INVOKE",target="Lnet/minecraft/world/World;addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)V"))
    private boolean cataclysm$useJawGeometry(World w,ParticleEffect effect,double x,double y,double z,double vx,double vy,double vz){
        return !cataclysm$quietFang();
    }
    @Inject(method="damage",at=@At("HEAD"),cancellable=true)
    private void cataclysm$jawDamage(LivingEntity target,CallbackInfo ci){if(Duskbinder.denyFang((EvokerFangsEntity)(Object)this,target))ci.cancel();}
}
