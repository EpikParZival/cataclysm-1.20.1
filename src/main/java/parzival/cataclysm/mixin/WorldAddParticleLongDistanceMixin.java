package parzival.cataclysm.mixin.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.client.fx.CataclysmParticleHooks;

@Environment(EnvType.CLIENT)
@Mixin(World.class)
public abstract class WorldAddParticleLongDistanceMixin {

    @Inject(
            method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void cataclysm$forceLongDistanceParticles(ParticleEffect parameters,
                                                      double x, double y, double z,
                                                      double velocityX, double velocityY, double velocityZ,
                                                      CallbackInfo ci) {
        // Only force while *our* VFX is spawning particles.
        if (!CataclysmParticleHooks.forceLongDistance()) return;

        // Call the boolean overload: addParticle(effect, alwaysSpawn, x,y,z, vx,vy,vz)
        ((World) (Object) this).addParticle(parameters, true, x, y, z, velocityX, velocityY, velocityZ);
        ci.cancel();
    }
}
