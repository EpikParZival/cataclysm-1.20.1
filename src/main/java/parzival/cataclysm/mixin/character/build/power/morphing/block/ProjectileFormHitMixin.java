package parzival.cataclysm.mixin.character.build.power.morphing.block;

import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormRedstone;
import parzival.cataclysm.character.build.power.morphing.block.BlockMorphHandler;

/**
 * Something shot hitting a block form: a target form gives power, a TNT form is lit by anything
 * burning. See {@link BlockFormRedstone#onHitBy}.
 *
 * <p>On the collision rather than on the damage, because a snowball or an egg does no damage to a
 * player and so never gets that far, and a real target answers those too.</p>
 */
@Mixin(ProjectileEntity.class)
public abstract class ProjectileFormHitMixin {

    @Inject(method = "onCollision", at = @At("HEAD"))
    private void cataclysm$hitAForm(HitResult hit, CallbackInfo ci) {
        ProjectileEntity self = (ProjectileEntity) (Object) this;
        if (self.getWorld().isClient || !(hit instanceof EntityHitResult entityHit)) return;
        if (entityHit.getEntity() instanceof ServerPlayerEntity wearer && BlockMorphHandler.isBlockMorph(wearer)) {
            BlockFormRedstone.onHitBy(wearer, self);
        }
    }
}
