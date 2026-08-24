package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.world.ServerWorld;
import parzival.cataclysm.morph.illusion.IllusionProjectile;

/**
 * Turns a ghast morph's fireball into a prop.
 *
 * <p>It is a genuine {@code FireballEntity} — same model, same trail, same arc, same warning — right
 * up to the moment it arrives, and then it fizzles. Everything vanilla would do on impact is
 * cancelled: no explosion, no fire, no damage, no knockback, no blocks. A puff of smoke and a hiss
 * is the entire payload, and the point is the second the target spent watching it come in.</p>
 *
 * <p>Both hooks are needed because they are separate paths: {@code onEntityHit} is the direct hit
 * (6 damage and setting the target alight) and {@code onCollision} is the explosion at the end of
 * <em>any</em> impact. Cancelling one without the other leaves half a real fireball.</p>
 */
@Mixin(FireballEntity.class)
public abstract class FireballIllusionMixin implements IllusionProjectile {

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

    @Inject(method = "onEntityHit", at = @At("HEAD"), cancellable = true)
    private void cataclysm$illusionHitsNobody(EntityHitResult hit, CallbackInfo ci) {
        if (cataclysm$illusion) {
            ci.cancel();
        }
    }

    @Inject(method = "onCollision", at = @At("HEAD"), cancellable = true)
    private void cataclysm$illusionFizzlesInstead(HitResult hit, CallbackInfo ci) {
        if (!cataclysm$illusion) {
            return;
        }

        FireballEntity self = (FireballEntity) (Object) this;
        if (self.getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.LARGE_SMOKE,
                    self.getX(), self.getY(), self.getZ(), 12, 0.2D, 0.2D, 0.2D, 0.02D);
            world.playSound(null, self.getBlockPos(), SoundEvents.BLOCK_FIRE_EXTINGUISH,
                    SoundCategory.HOSTILE, 1.0F, 1.2F);
            self.discard();
        }

        ci.cancel();
    }
}
