package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.entity.data.*;
import net.minecraft.entity.mob.SpellcastingIllagerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(SpellcastingIllagerEntity.class)
public abstract class DuskbinderSpellVisualMixin implements Duskbinder.CasterMark {
    @Unique private static final TrackedData<Boolean> CATACLYSM_DUSK_CASTER=DataTracker.registerData(SpellcastingIllagerEntity.class,TrackedDataHandlerRegistry.BOOLEAN);
    @Unique private static final TrackedData<Boolean> CATACLYSM_DUSK_PHASE=DataTracker.registerData(SpellcastingIllagerEntity.class,TrackedDataHandlerRegistry.BOOLEAN);
    @Override public boolean cataclysm$duskPhase(){return ((SpellcastingIllagerEntity)(Object)this).getDataTracker().get(CATACLYSM_DUSK_PHASE);}
    @Override public void cataclysm$duskPhase(boolean v){((SpellcastingIllagerEntity)(Object)this).getDataTracker().set(CATACLYSM_DUSK_PHASE,v);}
    @Inject(method="initDataTracker",at=@At("TAIL"))
    private void cataclysm$initCaster(CallbackInfo ci){((SpellcastingIllagerEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_DUSK_CASTER,false);((SpellcastingIllagerEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_DUSK_PHASE,false); }
    @Override public boolean cataclysm$duskRenderer(){return ((SpellcastingIllagerEntity)(Object)this).getDataTracker().get(CATACLYSM_DUSK_CASTER);}
    @Override public void cataclysm$markDuskRenderer(){((SpellcastingIllagerEntity)(Object)this).getDataTracker().set(CATACLYSM_DUSK_CASTER,true);}
    @WrapWithCondition(method="tick",at=@At(value="INVOKE",target="Lnet/minecraft/world/World;addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)V"),require=2)
    private boolean cataclysm$useRitualGeometry(World world,ParticleEffect effect,double x,double y,double z,double vx,double vy,double vz){
        return !cataclysm$duskRenderer();
    }
}
