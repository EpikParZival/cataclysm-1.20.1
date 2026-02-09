package parzival.cataclysm.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.world.ServerWorld;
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
import parzival.cataclysm.entity.CataclysmEntity;

public class CataclysmBlock extends Block {

    public static final DirectionProperty FACING = Properties.FACING;
    public static final BooleanProperty TRIGGERED = Properties.TRIGGERED;

    protected final EntityType<? extends CataclysmEntity> cataclysmEntityType;
    protected final int powerTier;
    protected final int chargeTicks;

    public CataclysmBlock(Settings settings,
                          EntityType<? extends CataclysmEntity> entityType,
                          int powerTier,
                          int chargeTicks) {
        super(settings);
        this.cataclysmEntityType = entityType;
        this.powerTier = Math.max(1, powerTier);
        this.chargeTicks = Math.max(1, chargeTicks);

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
        Direction dir = ctx.getSide();
        return this.getDefaultState()
                .with(FACING, dir)
                .with(TRIGGERED, false);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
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
        if (world.isClient) return;
        if (!(world instanceof ServerWorld sw)) return;
        if (cataclysmEntityType == null) return;

        CataclysmEntity e = cataclysmEntityType.create(sw);
        if (e == null) return;

        e.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
        e.setDisplayBlockState(state);
        e.setBlastDirection(state.get(FACING));

        // ✅ THE ONLY “KNOBS” (easy to edit via block registration)
        e.setPower(this.powerTier);
        e.setChargeTicks(this.chargeTicks);

        sw.spawnEntity(e);

        // remove the block itself (no drops)
        sw.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.SKIP_DROPS);
    }
}
