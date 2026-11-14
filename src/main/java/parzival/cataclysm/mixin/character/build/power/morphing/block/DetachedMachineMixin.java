package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormContents;

/**
 * A furnace carried by a block form lights up the form, not the world.
 *
 * <p>The furnace's tick sets its own block lit or unlit by writing to the world at its position. A
 * carried furnace has no block there (the position is only where it was made), so the write would
 * put a furnace in the world. Instead the new state goes to the form ({@code BlockFormContents}).
 * Furnaces, smokers and blast furnaces all tick through here.</p>
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class DetachedMachineMixin {

    @WrapOperation(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Z"))
    private static boolean cataclysm$lightTheForm(World world, BlockPos pos, BlockState state, int flags,
                                                  Operation<Boolean> original,
                                                  @Local(argsOnly = true) AbstractFurnaceBlockEntity furnace) {
        if (!BlockFormContents.isDetached(furnace)) return original.call(world, pos, state, flags);
        BlockFormContents.onMachineChanged(furnace, state);
        return true;
    }
}
