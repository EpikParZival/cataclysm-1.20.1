package parzival.cataclysm.entity;

import net.minecraft.block.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.Optional;

public class FallingSpinningBlockEntity extends Entity {

    private static final TrackedData<Optional<BlockState>> BLOCK_STATE =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.OPTIONAL_BLOCK_STATE);
    private static final TrackedData<Float> SPIN_FACTOR_X =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> SPIN_FACTOR_Y =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private int age;
    private int timeOnGround;

    public float prevYaw;
    public float prevPitch;

    public FallingSpinningBlockEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    public static FallingSpinningBlockEntity spawn(EntityType<FallingSpinningBlockEntity> type, World world, BlockPos pos, BlockState state) {
        FallingSpinningBlockEntity entity = type.create(world);
        if (entity == null) return null;

        entity.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        entity.updateBoundingBox();

        if (state.contains(Properties.WATERLOGGED)) {
            state = state.with(Properties.WATERLOGGED, false);
        }
        entity.setTrackedBlockState(state);

        entity.setSpinFactorX(world.random.nextFloat() * 20f - 10f);
        entity.setSpinFactorY(world.random.nextFloat() * 20f - 10f);

        entity.prevYaw = 0;
        entity.prevPitch = 0;

        return entity;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(BLOCK_STATE, Optional.empty());
        this.dataTracker.startTracking(SPIN_FACTOR_X, 0f);
        this.dataTracker.startTracking(SPIN_FACTOR_Y, 0f);
    }

    public void setTrackedBlockState(BlockState state) { this.dataTracker.set(BLOCK_STATE, Optional.of(state)); }
    public BlockState getTrackedBlockState() { return this.dataTracker.get(BLOCK_STATE).orElse(Blocks.AIR.getDefaultState()); }

    public void setSpinFactorX(float f) { this.dataTracker.set(SPIN_FACTOR_X, f); }
    public void setSpinFactorY(float f) { this.dataTracker.set(SPIN_FACTOR_Y, f); }
    public float getSpinFactorX() { return this.dataTracker.get(SPIN_FACTOR_X); }
    public float getSpinFactorY() { return this.dataTracker.get(SPIN_FACTOR_Y); }

    @Override
    public void tick() {
        super.tick();

        this.prevYaw = this.getYaw();
        this.prevPitch = this.getPitch();

        age++;

        if (!isOnGround()) {
            setVelocity(getVelocity().add(0, -0.03, 0));
        }

        move(MovementType.SELF, getVelocity());
        updateBoundingBox();

        if (isOnGround()) {
            timeOnGround++;

            setVelocity(0, 0, 0);

            setYaw(getYaw() * 0.6f);
            setPitch(getPitch() * 0.6f);
            setSpinFactorX(getSpinFactorX() * 0.8f);
            setSpinFactorY(getSpinFactorY() * 0.8f);

            if (!getWorld().isClient) {
                if (tryPlaceOrDrop(getTrackedBlockState(), getBlockPos())) {
                    return;
                }
            }
        } else {
            timeOnGround = 0;

            setYaw(getYaw() + getSpinFactorX());
            setPitch(getPitch() + getSpinFactorY());
            normalizeRotation();

            setVelocity(getVelocity().multiply(0.98));
        }

        if (!getWorld().isClient && (age > 200 || getY() < getWorld().getBottomY())) {
            tryPlaceOrDrop(getTrackedBlockState(), getBlockPos());
        }
    }

    private void normalizeRotation() {
        setYaw((getYaw() + 360f) % 360f);
        setPitch((getPitch() + 360f) % 360f);
    }

    private void updateBoundingBox() {
        double x = getX();
        double y = getY();
        double z = getZ();
        this.setBoundingBox(new Box(x - 0.5, y, z - 0.5, x + 0.5, y + 1.0, z + 0.5));
    }

    private boolean tryPlaceOrDrop(BlockState state, BlockPos pos) {
        World world = getWorld();

        if (canPlaceOn(world, pos, state) && tryPlace(state, pos)) return true;

        BlockPos below = pos.down();
        if (canPlaceOn(world, below, state) && tryPlace(state, below)) return true;

        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos sidePos = pos.offset(dir);
            if (canPlaceOn(world, sidePos, state) && tryPlace(state, sidePos)) return true;
        }

        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos diagonalPos = pos.offset(dir).down();
            if (canPlaceOn(world, diagonalPos, state) && tryPlace(state, diagonalPos)) return true;
        }

        for (int i = 1; i <= 10; i++) {
            BlockPos checkPos = pos.down(i);
            if (canPlaceOn(world, checkPos, state) && tryPlace(state, checkPos)) return true;
        }

        Block.dropStack(world, pos, new ItemStack(state.getBlock()));
        discard();
        return true;
    }

    private boolean canPlaceOn(World world, BlockPos pos, BlockState state) {
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);

        if (belowState.isAir() || belowState.getBlock() instanceof LeavesBlock || !belowState.isSideSolidFullSquare(world, below, Direction.UP)) {
            return false;
        }

        BlockState at = world.getBlockState(pos);
        ItemPlacementContext context = new ItemPlacementContext(
                world,
                null,
                Hand.MAIN_HAND,
                new ItemStack(state.getBlock()),
                new BlockHitResult(this.getPos(), Direction.UP, pos, false)
        );

        return at.isAir() || at.canReplace(context);
    }


    private boolean tryPlace(BlockState state, BlockPos pos) {
        World world = getWorld();
        BlockState at = world.getBlockState(pos);

        ItemPlacementContext context = new ItemPlacementContext(
                world,
                null,
                Hand.MAIN_HAND,
                new ItemStack(state.getBlock()),
                new BlockHitResult(this.getPos(), Direction.UP, pos, false)
        );

        if (at.isAir() || at.canReplace(context)) {
            world.setBlockState(pos, state, Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD);
            discard();
            return true;
        }
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        age = nbt.getInt("Age");
        setSpinFactorX(nbt.getFloat("SpinX"));
        setSpinFactorY(nbt.getFloat("SpinY"));
        if (nbt.contains("BlockState")) {
            BlockState state = NbtHelper.toBlockState(
                    getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                    nbt.getCompound("BlockState")
            );
            setTrackedBlockState(state);
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Age", age);
        nbt.putFloat("SpinX", getSpinFactorX());
        nbt.putFloat("SpinY", getSpinFactorY());
        nbt.put("BlockState", NbtHelper.fromBlockState(getTrackedBlockState()));
    }

    public boolean collides() { return true; }

    @Override
    public boolean isAttackable() { return true; }
}
