package parzival.cataclysm.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class CataclysmBlock extends Block {

    // ✅ 6-direction facing (N/E/S/W/UP/DOWN)
    public static final DirectionProperty FACING = Properties.FACING;
    public static final BooleanProperty TRIGGERED = Properties.TRIGGERED;

    public CataclysmBlock(Settings settings) {
        super(settings);
        this.setDefaultState(
                this.getStateManager().getDefaultState()
                        .with(FACING, Direction.NORTH)
                        .with(TRIGGERED, false)
        );
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, TRIGGERED);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction dir = ctx.getSide(); // UP when placing on top, DOWN on ceiling, etc.
        return this.getDefaultState()
                .with(FACING, dir)
                .with(TRIGGERED, false);
    }


    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        // Note: BlockRotation rotates around Y only; UP/DOWN won't change (vanilla behavior)
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }

    // --- Redstone only ---

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos,
                              PlayerEntity player, Hand hand, BlockHitResult hit) {
        return ActionResult.PASS;
    }

    @Override
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);

        if (world.isClient) return;
        if (oldState.isOf(this)) return;

        if (world.isReceivingRedstonePower(pos)) {
            trigger(state, world, pos, null);
        }
    }

    @Override
    public void neighborUpdate(BlockState state, World world, BlockPos pos,
                               Block block, BlockPos fromPos, boolean notify) {
        super.neighborUpdate(state, world, pos, block, fromPos, notify);

        if (world.isClient) return;

        boolean powered = world.isReceivingRedstonePower(pos);

        if (powered && !state.get(TRIGGERED)) {
            trigger(state, world, pos, null);
            return;
        }

        if (!powered && state.get(TRIGGERED)) {
            world.setBlockState(pos, state.with(TRIGGERED, false), Block.NOTIFY_ALL);
        }
    }

    private void trigger(BlockState state, World world, BlockPos pos, @Nullable PlayerEntity player) {
        world.setBlockState(pos, state.with(TRIGGERED, true), Block.NOTIFY_ALL);
        igniteServer(state, world, pos, player, null);
    }

    protected void igniteServer(BlockState state, World world, BlockPos pos,
                                @Nullable PlayerEntity player, @Nullable Hand hand) {
        // no-op in base
    }
}
