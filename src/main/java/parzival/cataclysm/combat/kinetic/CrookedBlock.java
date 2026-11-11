package parzival.cataclysm.combat.kinetic;

import java.util.List;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A block knocked out of the grid by something thrown into it ({@link Kinetics#terrain}): the block it was,
 * drawn pushed in and tilted ({@code CrookedBlockRenderer}), holding what it was in a block entity. A dent
 * goes back to being that block when its time is up; the ring round a hole broken through stays crooked until
 * it is broken, when it drops what the block it was would drop, and whatever is put back in its place is on
 * the grid again (2026-10-22: "by breaking and replacing them only then will they be within the grid again").
 * Solid as a whole block; not drawn with the terrain (its block entity draws it), and seen through at its
 * edges, so the blocks beside it draw the faces it no longer covers.
 */
@SuppressWarnings("deprecation")
public class CrookedBlock extends Block implements BlockEntityProvider {

    public CrookedBlock() {
        super(AbstractBlock.Settings.create().strength(1.5F).nonOpaque().sounds(BlockSoundGroup.STONE)
                .pistonBehavior(PistonBehavior.BLOCK).solidBlock((state, world, pos) -> false)
                .allowsSpawning((state, world, pos, type) -> false));
    }

    /**
     * Whether the block at {@code pos} can be knocked crooked: a whole solid cube, no block entity, no fluid,
     * breakable and no harder than {@code crookHardness}, and not crooked already.
     */
    public static boolean crookable(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof CrookedBlock || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        float hardness = state.getHardness(world, pos);
        return hardness >= 0.0F && hardness <= Kinetics.config().crookHardness && state.isFullCube(world, pos);
    }

    /**
     * The block at {@code pos} knocked crooked: moved by {@code offset}, tilted up to {@code tilt} degrees each
     * way, until {@code until} (game time; -1 for good). A dent struck again is struck deeper.
     */
    public static void crook(ServerWorld world, BlockPos pos, Vec3d offset, float tilt, long until) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof CrookedBlock) {
            if (world.getBlockEntity(pos) instanceof CrookedBlockEntity crooked) crooked.strike(offset, tilt, until);
            return;
        }
        if (!crookable(world, pos)) return;
        world.setBlockState(pos, KineticBlocks.CROOKED.getDefaultState(), Block.NOTIFY_ALL);
        if (world.getBlockEntity(pos) instanceof CrookedBlockEntity crooked) crooked.become(state, offset, tilt, until, world.random);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new CrookedBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient() || type != KineticBlocks.CROOKED_ENTITY ? null
                : (tickWorld, pos, tickState, entity) -> ((CrookedBlockEntity) entity).serverTick();
    }

    /** As hard to break as the block it was. */
    @Override
    public float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof CrookedBlockEntity crooked) return crooked.original().calcBlockBreakingDelta(player, world, pos);
        return super.calcBlockBreakingDelta(state, player, world, pos);
    }

    /** What the block it was drops, broken with what it is broken with. */
    @Override
    public List<ItemStack> getDroppedStacks(BlockState state, LootContextParameterSet.Builder builder) {
        if (builder.getOptional(LootContextParameters.BLOCK_ENTITY) instanceof CrookedBlockEntity crooked) {
            BlockState original = crooked.original();
            ItemStack tool = builder.getOptional(LootContextParameters.TOOL);
            if (original.isToolRequired() && (tool == null || !tool.isSuitableFor(original))) return List.of();
            return original.getDroppedStacks(builder);
        }
        return List.of();
    }

    /** Picked, the block it was. */
    @Override
    public ItemStack getPickStack(BlockView world, BlockPos pos, BlockState state) {
        if (world.getBlockEntity(pos) instanceof CrookedBlockEntity crooked) return crooked.original().getBlock().getPickStack(world, pos, crooked.original());
        return ItemStack.EMPTY;
    }
}
