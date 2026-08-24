package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.block.BlockMorphHandler;

/**
 * Makes a block morph solid enough to stand on.
 *
 * <p>Vanilla players are not solid: {@code Entity#getEntityCollisions} gathers boxes through
 * {@code Entity#collidesWith}, which is nothing but {@code other.isCollidable()}, and
 * {@code Entity} answers that with a flat false. Boats and shulkers are stand-on-able precisely
 * because they override it — this is the same lever, not a new mechanism.</p>
 *
 * <p>Targets {@code Entity} rather than {@code PlayerEntity} because that is the only class in the
 * hierarchy that declares the method; there is nothing on {@code PlayerEntity} to inject into.
 * Common on purpose — collision is computed independently on both sides, so a server-only version
 * would let clients walk through a block the server says is there.</p>
 */
@Mixin(Entity.class)
public abstract class EntityBlockMorphCollidableMixin {

    /**
     * Called for every entity gathered during every movement step, so it stays to a type check and
     * a field read.
     *
     * <p>Solid while moving too, which is the boat's behaviour rather than a special case: a block
     * morph is not required to hold still to count as a block.</p>
     */
    @Inject(method = "isCollidable", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMorphIsSolid(CallbackInfoReturnable<Boolean> cir) {
        if (BlockMorphHandler.isBlockMorph((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
