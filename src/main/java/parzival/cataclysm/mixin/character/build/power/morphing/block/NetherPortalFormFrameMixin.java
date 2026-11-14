package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.dimension.NetherPortal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormAnchors;

/**
 * A set-down obsidian form is part of a nether portal's frame.
 *
 * <p>The portal measures its frame by reading the blocks around it, so where a form stands it reads
 * the form instead ({@link BlockFormAnchors#formAt}). That is every read the frame check makes: the
 * corner it starts from, the width along the bottom, the height up the sides, the top. So an
 * obsidian form fills a gap in a frame, and fire lit in it opens the portal. The same reads decide
 * whether an open portal still has its frame, so the portal lasts while the form stands there;
 * when it walks off, {@code BlockFormAnchors} has the portal check again, and it breaks.</p>
 */
@Mixin(NetherPortal.class)
public abstract class NetherPortalFormFrameMixin {

    // getWidth by its full signature: there is a no-argument getWidth too, which reads nothing.
    @WrapOperation(method = {"getLowerCorner",
            "getWidth(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/Direction;)I",
            "getPotentialHeight", "isHorizontalFrameValid"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/WorldAccess;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"))
    private BlockState cataclysm$formsInTheFrame(WorldAccess world, BlockPos pos, Operation<BlockState> original) {
        BlockState form = BlockFormAnchors.formAt(world, pos);
        return form != null ? form : original.call(world, pos);
    }
}
