package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormAnchors;

/**
 * Block patterns see set-down block forms.
 *
 * <p>Vanilla's patterns — the end portal's ring of frames, an iron golem's T of iron under a
 * pumpkin, the wither's soul sand — read each block through this one cached lookup. Where a form is
 * set down it reads the form ({@link BlockFormAnchors#formAt}), so an end portal frame form with its
 * eye in completes the ring, and the portal opens when the last eye goes in, wherever it goes in.</p>
 */
@Mixin(CachedBlockPosition.class)
public abstract class CachedBlockPositionFormMixin {

    @WrapOperation(method = "getBlockState",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/WorldView;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"))
    private BlockState cataclysm$formsInPatterns(WorldView world, BlockPos pos, Operation<BlockState> original) {
        BlockState form = BlockFormAnchors.formAt(world, pos);
        return form != null ? form : original.call(world, pos);
    }
}
