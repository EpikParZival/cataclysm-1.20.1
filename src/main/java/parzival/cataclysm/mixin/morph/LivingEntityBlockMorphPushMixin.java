package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.block.BlockMorphHandler;

/**
 * Stops a block morph being jostled around.
 *
 * <p>{@code isPushable} is what entity cramming consults ({@code EntityPredicates#canBePushedBy}),
 * and it is a different question from {@code isCollidable}: collision is "can you stand on me",
 * pushing is "can you nudge me". Without this a wandering pig could shove a block out of the corner
 * it was passing for scenery in, which is the one thing it needs not to do.</p>
 *
 * <p>Targets {@code LivingEntity} because that is the nearest class to {@code PlayerEntity} that
 * declares the override.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBlockMorphPushMixin {

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMorphCannotBePushed(CallbackInfoReturnable<Boolean> cir) {
        if (BlockMorphHandler.isBlockMorph((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
