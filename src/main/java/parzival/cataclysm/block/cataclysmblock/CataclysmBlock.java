package parzival.cataclysm.block.cataclysmblock;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;      // ✅ correct
import net.minecraft.util.BlockRotation;    // ✅ correct
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

public abstract class CataclysmBlock extends BlockWithEntity implements BlockEntityProvider {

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

    // ✅ Without this, BlockWithEntity renders as INVISIBLE by default
    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, TRIGGERED);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return this.getDefaultState()
                .with(FACING, ctx.getSide())
                .with(TRIGGERED, false);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        // ✅ don't call state.rotate(...)
        return this.rotate(state, mirror.getRotation(state.get(FACING)));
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
        e.setPower(this.powerTier);
        e.setChargeTicks(this.chargeTicks);

        sw.spawnEntity(e);
        sw.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.SKIP_DROPS);
    }

    @Override
    public abstract @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state);
}
