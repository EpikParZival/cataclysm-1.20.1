package parzival.cataclysm.mixin.character.build.power.morphing.block;

import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.enums.WireConnection;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Which way real dust reaches on one side from what is really there: to dust beside it, up or down
 * a step, or to a lever or torch. Read so dust beside a form can be given the shape vanilla would
 * give it, not its old shape with one more arm.
 */
@Mixin(RedstoneWireBlock.class)
public interface RedstoneWireRenderConnectionInvoker {

    @Invoker("getRenderConnectionType")
    WireConnection cataclysm$connectionTo(BlockView world, BlockPos pos, Direction direction);
}
