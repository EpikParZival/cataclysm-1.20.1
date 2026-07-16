package parzival.cataclysm.mixin.hurling;

import net.minecraft.block.BlockState;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.hurling.CataclysmHurlingTags;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

/**
 * Foliage must not stop a hurled weapon.
 *
 * <p>{@code PersistentProjectileEntity#tick} latches its own {@code inGround}
 * flag whenever the projectile's position lies inside a block's collision
 * shape — leaves included, since their collision shape is a full cube — and
 * from then on it early-returns without moving the entity. Clearing the flag
 * afterwards does not help: it is re-latched inside the same tick, before the
 * movement code. Reporting an empty collision shape for pass-through blocks is
 * the surgical fix; the raycast still reports the hit, and
 * {@code HurledWeaponEntity#onBlockHit} ignores those blocks so the weapon cuts
 * straight through.</p>
 */
@Mixin(PersistentProjectileEntity.class)
public abstract class HurledWeaponFoliageMixin {

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/block/BlockState;getCollisionShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/shape/VoxelShape;"
            )
    )
    private VoxelShape cataclysm$ignoreFoliageForHurledWeapons(BlockState state, BlockView world, BlockPos pos) {
        if ((Object) this instanceof HurledWeaponEntity
                && state.isIn(CataclysmHurlingTags.HURLING_PASS_THROUGH)) {
            return VoxelShapes.empty();
        }
        return state.getCollisionShape(world, pos);
    }
}
