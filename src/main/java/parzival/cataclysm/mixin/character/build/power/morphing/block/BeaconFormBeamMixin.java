package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.block.Stainable;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A beacon form's beam starts from the form.
 *
 * <p>A beacon builds its beam upward from its own block, and the first block it reads is itself: a
 * beacon, which colours the beam's first stretch white. A form's beacon is ticked where the form
 * is set down, and there is no beacon block there for it to read — just air — so it found no beam
 * at all, never came on and never gave anything out. Where a beacon that is not the world's own
 * reads its own position, it reads itself.</p>
 *
 * <p>Common: the server works out its powers from the beam, and each client its own beam to draw.</p>
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconFormBeamMixin {

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"))
    private static BlockState cataclysm$readsItself(World world, BlockPos at, Operation<BlockState> original,
                                                    @Local(argsOnly = true) BlockPos pos,
                                                    @Local(argsOnly = true) BeaconBlockEntity beacon) {
        BlockState there = original.call(world, at);
        if (there.getBlock() instanceof Stainable || !at.equals(pos)) return there;
        return world.getBlockEntity(pos) == beacon ? there : beacon.getCachedState();
    }
}
