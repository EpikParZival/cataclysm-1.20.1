package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EvokerFangsEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.illusion.IllusionProjectile;

/**
 * Fangs that erupt, shove, and never bite.
 *
 * <p>Everything about them is real up to the moment of contact — they burst out of the ground in
 * sequence, they snap, they make the noise. What they don't do is hurt: the bite is replaced with a
 * shove, so the target is thrown off their feet by something that turns out to have been nothing.
 * Losing your footing sells the fright better than a damage number would.</p>
 *
 * <p>The push is upward and away rather than purely up, so it reads as being knocked aside instead
 * of bounced on the spot.</p>
 */
@Mixin(EvokerFangsEntity.class)
public abstract class FangsIllusionMixin implements IllusionProjectile {

    @Unique
    private boolean cataclysm$illusion = false;

    /** How hard the fangs throw. Enough to stagger, not enough to hurt on landing. */
    @Unique
    private static final double CATACLYSM$SHOVE_UP = 0.42D;
    @Unique
    private static final double CATACLYSM$SHOVE_OUT = 0.35D;

    @Override
    public boolean cataclysm$isIllusion() {
        return cataclysm$illusion;
    }

    @Override
    public void cataclysm$setIllusion(boolean illusion) {
        this.cataclysm$illusion = illusion;
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void cataclysm$shoveInsteadOfBiting(LivingEntity target, CallbackInfo ci) {
        if (!cataclysm$illusion) {
            return;
        }

        EvokerFangsEntity self = (EvokerFangsEntity) (Object) this;

        double awayX = target.getX() - self.getX();
        double awayZ = target.getZ() - self.getZ();
        double spread = Math.max(Math.sqrt(awayX * awayX + awayZ * awayZ), 0.1D);

        target.addVelocity(
                awayX / spread * CATACLYSM$SHOVE_OUT,
                CATACLYSM$SHOVE_UP,
                awayZ / spread * CATACLYSM$SHOVE_OUT);
        target.velocityModified = true;

        ci.cancel();
    }
}
