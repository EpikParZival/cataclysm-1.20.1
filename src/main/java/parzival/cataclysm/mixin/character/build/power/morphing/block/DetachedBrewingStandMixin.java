package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BrewingStandBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormContents;

/**
 * A brewing stand carried by a block form shows its bottles on the form. The same as
 * {@code DetachedMachineMixin}, for the write that sets which bottle slots are filled.
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class DetachedBrewingStandMixin {

    @WrapOperation(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Z"))
    private static boolean cataclysm$bottlesOnTheForm(World world, BlockPos pos, BlockState state, int flags,
                                                      Operation<Boolean> original,
                                                      @Local(argsOnly = true) BrewingStandBlockEntity stand) {
        if (!BlockFormContents.isDetached(stand)) return original.call(world, pos, state, flags);
        BlockFormContents.onMachineChanged(stand, state);
        return true;
    }
}
