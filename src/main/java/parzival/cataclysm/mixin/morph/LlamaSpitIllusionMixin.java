package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.LlamaSpitEntity;
import net.minecraft.util.hit.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.illusion.IllusionProjectile;

/**
 * Llama spit that lands with a shove and no sting.
 *
 * <p>The arc, the sound and the splat are all vanilla's; only the damage is swapped for a nudge, so
 * being spat on knocks you back a step and costs you nothing. Getting shoved by something that
 * turned out to be harmless is the joke — a damage number would just be an attack.</p>
 */
@Mixin(LlamaSpitEntity.class)
public abstract class LlamaSpitIllusionMixin implements IllusionProjectile {

    @Unique
    private boolean cataclysm$illusion = false;

    /** Enough to stagger a step. A llama spits to make a point, not to move anybody far. */
    @Unique
    private static final double CATACLYSM$NUDGE = 0.28D;

    @Override
    public boolean cataclysm$isIllusion() {
        return cataclysm$illusion;
    }

    @Override
    public void cataclysm$setIllusion(boolean illusion) {
        this.cataclysm$illusion = illusion;
    }

    @Inject(method = "onEntityHit", at = @At("HEAD"), cancellable = true)
    private void cataclysm$nudgeInsteadOfStinging(EntityHitResult hit, CallbackInfo ci) {
        if (!cataclysm$illusion) {
            return;
        }

        LlamaSpitEntity self = (LlamaSpitEntity) (Object) this;
        Entity target = hit.getEntity();

        // Pushed along the spit's own flight, so the shove goes the way the spit was travelling.
        target.addVelocity(
                self.getVelocity().x * CATACLYSM$NUDGE,
                CATACLYSM$NUDGE * 0.5D,
                self.getVelocity().z * CATACLYSM$NUDGE);
        target.velocityModified = true;

        self.discard();
        ci.cancel();
    }
}
