package parzival.cataclysm.combat.kinetic;

import java.util.List;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.WallBlock;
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
        super(AbstractBlock.Settings.create().strength(1.5F).nonOpaque().dynamicBounds().sounds(BlockSoundGroup.STONE)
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

    /** Roars only translate intact surfaces down. An overlap keeps its strongest depth and longest expiry. */
    @Nullable public static CrookedBlockEntity sinkFromRoar(ServerWorld world, BlockPos pos, double depth,float pitch,float roll,long until) {
        BlockState state=world.getBlockState(pos);
        if(state.getBlock() instanceof CrookedBlock){
            if(!(world.getBlockEntity(pos) instanceof CrookedBlockEntity dent) || !dent.isRoarDent() || dent.isRoarStructure())return null;
            double combined=Math.max(-dent.offset().y,depth);long end=Math.max(dent.until(),until);
            dent.claimRoar();
            boolean stronger=depth>=-dent.offset().y;
            dent.setRoarPresentation(dent.original(),combined,stronger?pitch:dent.tiltX(),stronger?roll:dent.tiltZ(),dent.since(),end);
            return dent;
        }
        if(!crookable(world,pos))return null;
        // Keep the real support underneath. No neighbour update or falling-block event is necessary.
        if(!world.setBlockState(pos,KineticBlocks.CROOKED.getDefaultState(),Block.NOTIFY_LISTENERS))return null;
        if(!(world.getBlockEntity(pos) instanceof CrookedBlockEntity dent))return null;
        dent.claimRoar();dent.setRoarPresentation(state,depth,pitch,roll,world.getTime(),until);
        return dent;
    }

    /** Roof slabs and stairs keep their full state and their walkable shape during a structural tilt. */
    public static boolean canTiltFromRoar(World world, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof CrookedBlock)
            return world.getBlockEntity(pos) instanceof CrookedBlockEntity dent && dent.isRoarStructure();
        if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getRenderType() != BlockRenderType.MODEL) return false;
        float hardness = state.getHardness(world, pos);
        return hardness >= 0 && hardness <= Kinetics.config().crookHardness
                && (state.isFullCube(world, pos) || state.getBlock() instanceof StairsBlock || state.getBlock() instanceof SlabBlock || state.getBlock() instanceof WallBlock);
    }

    @Nullable public static CrookedBlockEntity tiltFromRoar(ServerWorld world, BlockPos pos, Vec3d push, float pitch, float roll, long until) {
        var state = world.getBlockState(pos);
        if (!canTiltFromRoar(world, pos, state)) return null;
        if (world.getBlockEntity(pos) instanceof CrookedBlockEntity old) {
            old.claimRoar();
            if (push.lengthSquared() <= old.offset().lengthSquared()) {
                push = old.offset();
                pitch = old.tiltX();
                roll = old.tiltZ();
            }
            old.setRoarStructure(old.original(), push, pitch, roll, old.since(), Math.max(until, old.until()));
            return old;
        }
        // Suppress shape updates: adjacent stair corners, attached decorations and redstone must survive the swap.
        if (!world.setBlockState(pos, KineticBlocks.CROOKED.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE)
                || !(world.getBlockEntity(pos) instanceof CrookedBlockEntity dent)) return null;
        dent.claimRoar();
        dent.setRoarStructure(state, push, pitch, roll, world.getTime(), until);
        return dent;
    }

    /** A stone dash pushes the front masonry into its wall while preserving the original collision shape. */
    public static boolean canDentWall(ServerWorld world, BlockPos pos) {
        var state=world.getBlockState(pos);
        if(state.getBlock() instanceof CrookedBlock)
            return world.getBlockEntity(pos) instanceof CrookedBlockEntity dent && (dent.isWallImpact() || dent.isRoarStructure());
        return canTiltFromRoar(world,pos,state);
    }

    public static void dentWall(ServerWorld world, BlockPos pos, net.minecraft.util.math.Direction inward, double depth, long until) {
        if(!canDentWall(world,pos))return;
        var state=world.getBlockState(pos);
        if(!(state.getBlock() instanceof CrookedBlock)){
            if(!world.setBlockState(pos,KineticBlocks.CROOKED.getDefaultState(),Block.NOTIFY_LISTENERS | Block.FORCE_STATE))return;
        }
        if(world.getBlockEntity(pos) instanceof CrookedBlockEntity dent){
            boolean existing=state.getBlock() instanceof CrookedBlock;
            var displacement=new Vec3d(inward.getOffsetX()*depth,0,inward.getOffsetZ()*depth);
            dent.wallImpact(existing ? dent.original() : state,displacement,existing ? Math.max(until,dent.until()) : until,world.random);
        }
    }

    private static final net.minecraft.util.shape.VoxelShape[] ROAR_SHAPES=new net.minecraft.util.shape.VoxelShape[257];
    static{
        ROAR_SHAPES[0]=net.minecraft.util.shape.VoxelShapes.empty();
        for(int i=1;i<=256;i++)ROAR_SHAPES[i]=net.minecraft.util.shape.VoxelShapes.cuboid(0,0,0,1,i/256.0,1);
    }
    @Override public net.minecraft.util.shape.VoxelShape getCollisionShape(BlockState state,BlockView view,BlockPos pos,net.minecraft.block.ShapeContext context){
        if(view.getBlockEntity(pos) instanceof CrookedBlockEntity wall && wall.isWallImpact())return wall.original().getCollisionShape(view,pos,context);
        if(view.getBlockEntity(pos) instanceof CrookedBlockEntity dent && dent.isRoarDent()){
            if(dent.isRoarStructure())return dent.original().getCollisionShape(view,pos,context);
            if(view instanceof World w)return ROAR_SHAPES[(int)Math.round(dent.roarTop(w.getTime())*256)];
        }
        return net.minecraft.util.shape.VoxelShapes.fullCube();
    }

    @Override public net.minecraft.util.shape.VoxelShape getOutlineShape(BlockState state,BlockView view,BlockPos pos,net.minecraft.block.ShapeContext context){
        if(view.getBlockEntity(pos) instanceof CrookedBlockEntity dent && (dent.isRoarStructure() || dent.isWallImpact()))
            return dent.original().getOutlineShape(view,pos,context);
        return net.minecraft.util.shape.VoxelShapes.fullCube();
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
