package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.MorphTraits;

/**
 * Lets a spider morph climb walls, the same way a real spider does.
 *
 * <p>{@code SpiderEntity} overrides exactly this method and answers it with "am I walking into
 * something", so the trait is that override rather than a new movement mode — hold forward against
 * a wall and you go up, let go and you slide.</p>
 *
 * <p><b>Common, not client-only.</b> Climbing is applied in {@code LivingEntity#travel}, which both
 * sides run: a server-only version would have the server holding the player on the wall while their
 * own client kept falling off it.</p>
 *
 * <p>One inherited side effect worth knowing: vanilla's {@code isPushable} is
 * {@code !isClimbing()}, so a climbing morph also can't be shoved. That is vanilla's rule for
 * anything on a ladder, and it suits a spider on a wall, so it is left alone.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMorphClimbMixin {

    @Inject(method = "isClimbing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$spiderMorphClimbsWalls(CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof PlayerEntity player)) {
            return;
        }

        if (player.horizontalCollision && MorphTraits.has(player, MorphTraits.Trait.WALL_CLIMB)) {
            cir.setReturnValue(true);
        }
    }
}
