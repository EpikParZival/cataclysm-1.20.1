package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.projectile.DragonFireballEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.illusion.IllusionProjectile;

/**
 * Dragon's breath with nothing in it.
 *
 * <p>A real dragon fireball leaves a lingering cloud of {@code minecraft:dragon_breath} that eats
 * anyone standing in it for the better part of a minute — by some distance the most dangerous thing
 * any morph could produce, and the least funny. Cancelled outright and replaced with the purple
 * burst, so it arrives, breaks apart, and stains the ground with nothing.</p>
 */
@Mixin(DragonFireballEntity.class)
public abstract class DragonFireballIllusionMixin implements IllusionProjectile {

    @Unique
    private boolean cataclysm$illusion = false;

    @Override
    public boolean cataclysm$isIllusion() {
        return cataclysm$illusion;
    }

    @Override
    public void cataclysm$setIllusion(boolean illusion) {
        this.cataclysm$illusion = illusion;
    }

    @Inject(method = "onCollision", at = @At("HEAD"), cancellable = true)
    private void cataclysm$breakApartHarmlessly(HitResult hit, CallbackInfo ci) {
        if (!cataclysm$illusion) {
            return;
        }

        DragonFireballEntity self = (DragonFireballEntity) (Object) this;
        if (self.getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.DRAGON_BREATH,
                    self.getX(), self.getY(), self.getZ(), 60, 0.6D, 0.3D, 0.6D, 0.06D);
            world.playSound(null, self.getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_SHOOT,
                    SoundCategory.HOSTILE, 2.0F, 1.4F);
            self.discard();
        }

        ci.cancel();
    }
}
