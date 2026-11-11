package parzival.cataclysm.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.world.WorldEvents;
import org.jetbrains.annotations.Nullable;

/**
 * A block flying through the air, tumbling as it goes, and set down again where it lands
 * ({@code FallingSpinningBlockRenderer} draws it). The Cataclysm Block's explosion throws whole areas of
 * them; Sorcery's clash of five tears them out of the ground to swirl round its light.
 *
 * <ul>
 *   <li><b>Charging</b> ({@link #setLaunched} false): it hangs where its block was, shaking harder as the
 *       charge goes on and nearer the middle (the tremor is the renderer's, from the charge data here).</li>
 *   <li><b>Launched:</b> it falls (unless it has no gravity), slows a little in the air, and tumbles by its
 *       spin factors, degrees a tick about each axis. A few ticks of no-clip let a sideways blast carry it
 *       out through what is beside it.</li>
 *   <li><b>Landing</b>, it is placed again where it can be (doors and beds as two halves, facing a new
 *       way; a block entity's contents put back), or near there, or else it breaks: dropping what it is and
 *       what it held, unless told to {@link #setBreaksIntoItems not}, when it only crumbles. TNT goes off, a
 *       charged respawn anchor or a bed outside the overworld explodes as it would if used, a lit campfire
 *       lands unlit and scatters its fire round it, and a landing replacement (fire for a torch) is placed
 *       instead of the block.</li>
 *   <li>Too long in the air ({@link #setMaxAge}), or fallen out of the world, it breaks.</li>
 * </ul>
 *
 * <p>Gone over 2026-10-21 (it was written with an older assistant): it kept a second tick counter
 * shadowing the entity's own, set its own bounding box every tick (the same box its dimensions give it),
 * sent a velocity packet every tick for every charging block, and pushed its spin back to the clients
 * every tick while landing (it is gone by then). None of that changed what it does.</p>
 */
public class FallingSpinningBlockEntity extends Entity {

    private static final TrackedData<Optional<BlockState>> BLOCK_STATE =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.OPTIONAL_BLOCK_STATE);

    private static final TrackedData<Float> SPIN_FACTOR_X =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> SPIN_FACTOR_Y =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> SPIN_FACTOR_Z =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final TrackedData<Float> INIT_YAW =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> INIT_PITCH =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> INIT_ROLL =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);

    /** False while it is charging: frozen in place, shaking, not yet thrown. */
    private static final TrackedData<Boolean> LAUNCHED =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    /** The charge it shakes with (the renderer's): its middle, reach, start, length, and a seed of its own. */
    private static final TrackedData<BlockPos> CHARGE_CENTER =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<Integer> CHARGE_RADIUS =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Long> CHARGE_START_TIME =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.LONG);
    private static final TrackedData<Integer> CHARGE_DURATION =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> TREMOR_SEED =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Gravity a tick, and how much of its speed it keeps a tick in the air. */
    private static final double GRAVITY = 0.03D;
    private static final double AIR_DRAG = 0.98D;
    /** How long it may fly before it breaks, unless told otherwise. */
    private static final int DEFAULT_MAX_AGE = 200;

    /** A charged anchor or a bed exploding as it lands: as strong as using one where it cannot be. */
    private static final float BAD_RESPAWN_EXPLOSION_POWER = 5.0F;

    /** A lit campfire's fire, scattered round where it lands: how many tries, how many at most, how far. */
    private static final int CAMPFIRE_FIRE_TRIES = 18;
    private static final int CAMPFIRE_FIRE_MAX_PLACED = 8;
    private static final int CAMPFIRE_FIRE_RADIUS = 2;

    private int noClipTicks;
    private int maxAge = DEFAULT_MAX_AGE;
    private boolean breaksIntoItems = true;

    private BlockPos originPos = BlockPos.ORIGIN;

    /** What its block entity held, if it had one: put back when it is placed, dropped when it breaks. */
    @Nullable
    private NbtCompound storedBlockEntityNbt;

    /** Its tumble, client side: where it started and where it has got. */
    private boolean rotationInitialized;
    private float rotYaw, rotPitch, rotRoll;
    private float prevRotYaw, prevRotPitch, prevRotRoll;

    @Nullable
    private BlockState landingReplacementState;
    private int landingReplacementSearchDepth;

    public FallingSpinningBlockEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    /**
     * One of {@code state} where {@code pos} is, launched and not tumbling yet, waterlogging taken off; its
     * block entity's contents (loot already rolled, if it was a chest still waiting to be) kept to put back.
     * Not spawned, and the block it copies is left where it is: both are the caller's to do.
     */
    @Nullable
    public static FallingSpinningBlockEntity spawn(EntityType<FallingSpinningBlockEntity> type, World world, BlockPos pos, BlockState state) {
        FallingSpinningBlockEntity entity = type.create(world);
        if (entity == null) return null;

        entity.originPos = pos.toImmutable();
        entity.refreshPositionAndAngles(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);

        if (state.contains(Properties.WATERLOGGED)) state = state.with(Properties.WATERLOGGED, false);
        entity.setTrackedBlockState(state);
        entity.setLaunched(true);
        entity.setTremorSeed(world.random.nextInt());

        if (!world.isClient && state.hasBlockEntity()) {
            BlockEntity blockEntity = world.getBlockEntity(pos);
            if (blockEntity != null) {
                entity.storedBlockEntityNbt = blockEntity.createNbtWithId();
                if (world instanceof ServerWorld serverWorld) entity.preGenerateLootIfNeeded(serverWorld, pos);
            }
        }
        return entity;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(BLOCK_STATE, Optional.empty());
        this.dataTracker.startTracking(SPIN_FACTOR_X, 0.0F);
        this.dataTracker.startTracking(SPIN_FACTOR_Y, 0.0F);
        this.dataTracker.startTracking(SPIN_FACTOR_Z, 0.0F);
        this.dataTracker.startTracking(INIT_YAW, 0.0F);
        this.dataTracker.startTracking(INIT_PITCH, 0.0F);
        this.dataTracker.startTracking(INIT_ROLL, 0.0F);
        this.dataTracker.startTracking(LAUNCHED, true);
        this.dataTracker.startTracking(CHARGE_CENTER, BlockPos.ORIGIN);
        this.dataTracker.startTracking(CHARGE_RADIUS, 1);
        this.dataTracker.startTracking(CHARGE_START_TIME, 0L);
        this.dataTracker.startTracking(CHARGE_DURATION, 1);
        this.dataTracker.startTracking(TREMOR_SEED, 0);
    }

    public void setTrackedBlockState(BlockState state) {
        this.dataTracker.set(BLOCK_STATE, Optional.of(state));
    }

    public BlockState getTrackedBlockState() {
        return this.dataTracker.get(BLOCK_STATE).orElse(Blocks.AIR.getDefaultState());
    }

    public void setSpinFactorX(float degreesPerTick) {
        this.dataTracker.set(SPIN_FACTOR_X, degreesPerTick);
    }

    public void setSpinFactorY(float degreesPerTick) {
        this.dataTracker.set(SPIN_FACTOR_Y, degreesPerTick);
    }

    public void setSpinFactorZ(float degreesPerTick) {
        this.dataTracker.set(SPIN_FACTOR_Z, degreesPerTick);
    }

    public float getSpinFactorX() {
        return this.dataTracker.get(SPIN_FACTOR_X);
    }

    public float getSpinFactorY() {
        return this.dataTracker.get(SPIN_FACTOR_Y);
    }

    public float getSpinFactorZ() {
        return this.dataTracker.get(SPIN_FACTOR_Z);
    }

    /** Which way it is turned as it sets off, in degrees; it tumbles on from there. */
    public void setInitialRotation(float yawDeg, float pitchDeg, float rollDeg) {
        this.dataTracker.set(INIT_YAW, MathHelper.wrapDegrees(yawDeg));
        this.dataTracker.set(INIT_PITCH, MathHelper.wrapDegrees(pitchDeg));
        this.dataTracker.set(INIT_ROLL, MathHelper.wrapDegrees(rollDeg));
        this.rotationInitialized = false;
    }

    public BlockPos getOriginPos() {
        return this.originPos;
    }

    /** Launched, or still charging: frozen, upright, not tumbling, solid. */
    public void setLaunched(boolean launched) {
        this.dataTracker.set(LAUNCHED, launched);
        if (!launched) {
            setSpinFactorX(0.0F);
            setSpinFactorY(0.0F);
            setSpinFactorZ(0.0F);
            setInitialRotation(0.0F, 0.0F, 0.0F);
            this.noClipTicks = 0;
            this.noClip = false;
        }
        this.rotationInitialized = false;
    }

    public boolean isLaunched() {
        return this.dataTracker.get(LAUNCHED);
    }

    /** For this many ticks it passes through blocks. */
    public void setNoClipTicks(int ticks) {
        this.noClipTicks = Math.max(0, ticks);
        this.noClip = this.noClipTicks > 0;
    }

    /** Placed where it lands instead of its own block (fire for a thrown torch), as far down as {@code searchDepth}. */
    public void setLandingReplacement(@Nullable BlockState state, int searchDepth) {
        this.landingReplacementState = state;
        this.landingReplacementSearchDepth = Math.max(0, searchDepth);
    }

    /** Whether it drops itself and what it held when it breaks, or only crumbles (Sorcery's debris). */
    public void setBreaksIntoItems(boolean breaksIntoItems) {
        this.breaksIntoItems = breaksIntoItems;
    }

    /** How many ticks it may be in the air before it breaks. */
    public void setMaxAge(int ticks) {
        this.maxAge = Math.max(1, ticks);
    }

    public void setChargeTremorData(BlockPos center, int radius, long startTime, int durationTicks, int seed) {
        this.dataTracker.set(CHARGE_CENTER, center == null ? BlockPos.ORIGIN : center.toImmutable());
        this.dataTracker.set(CHARGE_RADIUS, Math.max(1, radius));
        this.dataTracker.set(CHARGE_START_TIME, Math.max(0L, startTime));
        this.dataTracker.set(CHARGE_DURATION, Math.max(1, durationTicks));
        this.dataTracker.set(TREMOR_SEED, seed);
    }

    public BlockPos getChargeCenter() {
        return this.dataTracker.get(CHARGE_CENTER);
    }

    public int getChargeRadius() {
        return Math.max(1, this.dataTracker.get(CHARGE_RADIUS));
    }

    public long getChargeStartTime() {
        return this.dataTracker.get(CHARGE_START_TIME);
    }

    public int getChargeDuration() {
        return Math.max(1, this.dataTracker.get(CHARGE_DURATION));
    }

    public int getTremorSeed() {
        return this.dataTracker.get(TREMOR_SEED);
    }

    private void setTremorSeed(int seed) {
        this.dataTracker.set(TREMOR_SEED, seed);
    }

    public float getRenderYaw(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, this.prevRotYaw, this.rotYaw);
    }

    public float getRenderPitch(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, this.prevRotPitch, this.rotPitch);
    }

    public float getRenderRoll(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, this.prevRotRoll, this.rotRoll);
    }

    @Override
    public void tick() {
        super.tick();

        if (this.noClipTicks > 0) {
            this.noClipTicks--;
            this.noClip = true;
        } else {
            this.noClip = false;
        }

        if (getWorld().isClient) tickClientRotation();

        // Charging: frozen where it is, for the renderer to shake.
        if (!isLaunched()) {
            setVelocity(Vec3d.ZERO);
            return;
        }

        if (!isOnGround() && !hasNoGravity()) setVelocity(getVelocity().add(0.0D, -GRAVITY, 0.0D));
        move(MovementType.SELF, getVelocity());

        if (isOnGround()) {
            setVelocity(Vec3d.ZERO);
            if (getWorld() instanceof ServerWorld world && land(world)) return;
        } else {
            setVelocity(getVelocity().multiply(AIR_DRAG));
        }

        if (!getWorld().isClient && (this.age > this.maxAge || getY() < getWorld().getBottomY())) {
            dropAsBroken(getTrackedBlockState(), getBlockPos());
        }
    }

    /** On the ground: whatever its block does on landing, done. True if it is gone. */
    private boolean land(ServerWorld world) {
        BlockState state = getTrackedBlockState();
        BlockPos landPos = getBlockPos();

        if (isTnt(state)) {
            explodeAsPrimedTnt(world, landPos);
            discard();
            return true;
        }
        if (shouldAnchorExplodeOnLanding(world, state) || shouldBedExplodeOnLanding(world, state)) {
            explodeLikeBadRespawn(world, landPos);
            discard();
            return true;
        }
        // A lit campfire lands unlit, and its fire scatters round it.
        if (isLitCampfire(state)) {
            BlockPos placed = placeCampfireUnlit(world, makeCampfireUnlit(state), landPos);
            if (placed != null) {
                scatterCampfireFire(world, placed);
                discard();
            } else {
                dropAsBroken(state, landPos);
            }
            return true;
        }
        if (this.landingReplacementState != null) {
            placeLandingReplacement(world, landPos, this.landingReplacementState, this.landingReplacementSearchDepth);
            discard();
            return true;
        }
        if (isBed(state)) {
            if (tryPlaceOrDrop(state, landPos)) return true;
            dropSingleItem(world, landPos, new ItemStack(state.getBlock()));
            discard();
            return true;
        }
        return tryPlaceOrDrop(state, landPos);
    }

    /** Its tumble, by its spin factors, from the way it was turned as it set off. */
    private void tickClientRotation() {
        if (!this.rotationInitialized) {
            this.rotYaw = this.dataTracker.get(INIT_YAW);
            this.rotPitch = this.dataTracker.get(INIT_PITCH);
            this.rotRoll = this.dataTracker.get(INIT_ROLL);
            this.rotationInitialized = true;
        }
        this.prevRotYaw = this.rotYaw;
        this.prevRotPitch = this.rotPitch;
        this.prevRotRoll = this.rotRoll;
        if (!isLaunched() || isOnGround()) return;
        this.rotYaw = MathHelper.wrapDegrees(this.rotYaw + getSpinFactorX());
        this.rotPitch = MathHelper.wrapDegrees(this.rotPitch + getSpinFactorY());
        this.rotRoll = MathHelper.wrapDegrees(this.rotRoll + getSpinFactorZ());
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // -------------------------------------------------------------------------
    // A lit campfire landing
    // -------------------------------------------------------------------------

    private static boolean isLitCampfire(BlockState state) {
        return state.getBlock() instanceof CampfireBlock && state.contains(CampfireBlock.LIT) && state.get(CampfireBlock.LIT);
    }

    private static BlockState makeCampfireUnlit(BlockState state) {
        return state.contains(CampfireBlock.LIT) ? state.with(CampfireBlock.LIT, false) : state;
    }

    @Nullable
    private BlockPos placeCampfireUnlit(ServerWorld world, BlockState unlitState, BlockPos startPos) {
        ItemStack stack = new ItemStack(unlitState.getBlock());
        List<BlockPos> candidates = new ArrayList<>();
        candidates.add(startPos);
        candidates.add(startPos.down());
        for (Direction dir : Direction.Type.HORIZONTAL) candidates.add(startPos.offset(dir));
        for (Direction dir : Direction.Type.HORIZONTAL) candidates.add(startPos.offset(dir).down());
        for (int i = 1; i <= 10; i++) candidates.add(startPos.down(i));

        for (BlockPos at : candidates) {
            if (!world.getFluidState(at).isEmpty() || !canReplaceAt(world, at, stack) || !unlitState.canPlaceAt(world, at)) continue;
            world.setBlockState(at, unlitState, Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD);
            return at.toImmutable();
        }
        return null;
    }

    /**
     * The fire scattered round a campfire that landed: each where it is placed decides between fire and
     * soul fire by what is under it, as fire does.
     */
    private static void scatterCampfireFire(ServerWorld world, BlockPos campfirePos) {
        java.util.Random random = new java.util.Random(campfirePos.asLong() ^ world.getTime());
        int placed = 0;
        for (int i = 0; i < CAMPFIRE_FIRE_TRIES && placed < CAMPFIRE_FIRE_MAX_PLACED; i++) {
            int dx = random.nextInt(CAMPFIRE_FIRE_RADIUS * 2 + 1) - CAMPFIRE_FIRE_RADIUS;
            int dz = random.nextInt(CAMPFIRE_FIRE_RADIUS * 2 + 1) - CAMPFIRE_FIRE_RADIUS;
            if (dx == 0 && dz == 0) continue;
            BlockPos column = campfirePos.add(dx, 0, dz);
            for (int dy = 0; dy <= 1; dy++) {
                BlockPos at = column.up(dy);
                if (!world.getBlockState(at).isAir() || !world.getFluidState(at).isEmpty()) continue;
                BlockState fire = AbstractFireBlock.getState(world, at);
                if (fire.canPlaceAt(world, at)) {
                    world.setBlockState(at, fire, Block.NOTIFY_ALL);
                    placed++;
                    break;
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Placing it again
    // -------------------------------------------------------------------------

    private static boolean isFireState(BlockState state) {
        return state != null && (state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE));
    }

    /** The landing replacement, at the first free spot down from {@code origin}; fire as soul fire where it would be. */
    private static void placeLandingReplacement(World world, BlockPos origin, BlockState placeState, int maxDown) {
        for (int i = 0; i <= maxDown; i++) {
            BlockPos at = origin.down(i);
            if (at.getY() < world.getBottomY()) break;
            if (!world.getFluidState(at).isEmpty() || !world.getBlockState(at).isAir()) continue;
            BlockState resolved = isFireState(placeState) ? AbstractFireBlock.getState(world, at) : placeState;
            if (resolved.canPlaceAt(world, at)) {
                world.setBlockState(at, resolved, Block.NOTIFY_ALL);
                return;
            }
        }
    }

    /**
     * Placed where it landed, or just below, beside, diagonally below, or anywhere ten blocks down; failing
     * all of that it breaks. Always true: either way it is gone.
     */
    private boolean tryPlaceOrDrop(BlockState state, BlockPos pos) {
        World world = getWorld();
        List<BlockPos> tries = new ArrayList<>();
        tries.add(pos);
        tries.add(pos.down());
        for (Direction dir : Direction.Type.HORIZONTAL) tries.add(pos.offset(dir));
        for (Direction dir : Direction.Type.HORIZONTAL) tries.add(pos.offset(dir).down());
        for (int i = 1; i <= 10; i++) tries.add(pos.down(i));
        for (BlockPos at : tries) {
            if (tryPlaceSpecial(world, state, at)) return true;
            if (canPlaceOn(world, at, state) && tryPlace(state, at)) return true;
        }

        if (world instanceof ServerWorld serverWorld && (isBed(state) || isDoor(state))) {
            if (this.breaksIntoItems) dropSingleItem(serverWorld, pos, new ItemStack(state.getBlock()));
            discard();
            return true;
        }
        dropAsBroken(state, pos);
        return true;
    }

    /** A door or (in the overworld) a bed: both halves, or nothing. */
    private boolean tryPlaceSpecial(World world, BlockState state, BlockPos pos) {
        if (!(world instanceof ServerWorld serverWorld)) return false;
        if (isDoor(state)) return tryPlaceDoor(serverWorld, pos, state);
        if (isBed(state) && serverWorld.getRegistryKey() == World.OVERWORLD) return tryPlaceBed(serverWorld, pos, state);
        return false;
    }

    private boolean tryPlaceDoor(ServerWorld world, BlockPos lowerPos, BlockState state) {
        if (!(state.getBlock() instanceof DoorBlock)) return false;
        BlockPos upperPos = lowerPos.up();
        if (upperPos.getY() >= world.getTopY()) return false;
        BlockPos below = lowerPos.down();
        if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) return false;
        ItemStack stack = new ItemStack(state.getBlock());
        if (!canReplaceAt(world, lowerPos, stack) || !canReplaceAt(world, upperPos, stack)) return false;

        BlockState turned = randomizeOrientationState(state, world.random);
        int flags = Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD;
        world.setBlockState(lowerPos, turned.with(DoorBlock.HALF, DoubleBlockHalf.LOWER), flags);
        world.setBlockState(upperPos, turned.with(DoorBlock.HALF, DoubleBlockHalf.UPPER), flags);
        discard();
        return true;
    }

    private boolean tryPlaceBed(ServerWorld world, BlockPos anyPos, BlockState state) {
        if (!(state.getBlock() instanceof BedBlock) || !state.contains(BedBlock.FACING) || !state.contains(BedBlock.PART)) return false;
        BlockState turned = randomizeOrientationState(state, world.random);
        Direction facing = turned.get(BedBlock.FACING);
        BlockPos footPos = turned.get(BedBlock.PART) == BedPart.FOOT ? anyPos : anyPos.offset(facing.getOpposite());
        BlockPos headPos = footPos.offset(facing);
        if (headPos.getY() >= world.getTopY()) return false;
        BlockPos below = footPos.down();
        if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) return false;
        ItemStack stack = new ItemStack(turned.getBlock());
        if (!canReplaceAt(world, footPos, stack) || !canReplaceAt(world, headPos, stack)) return false;

        BlockState base = turned.contains(BedBlock.OCCUPIED) ? turned.with(BedBlock.OCCUPIED, false) : turned;
        int flags = Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD;
        world.setBlockState(footPos, base.with(BedBlock.PART, BedPart.FOOT).with(BedBlock.FACING, facing), flags);
        world.setBlockState(headPos, base.with(BedBlock.PART, BedPart.HEAD).with(BedBlock.FACING, facing), flags);
        discard();
        return true;
    }

    private boolean canReplaceAt(World world, BlockPos pos, ItemStack stack) {
        BlockState at = world.getBlockState(pos);
        ItemPlacementContext context = new ItemPlacementContext(world, null, Hand.MAIN_HAND, stack,
                new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        return at.isAir() || at.canReplace(context);
    }

    /**
     * Broken: what it is and what it held dropped there, the way a block mined is; or, told not to drop
     * anything, only the crumble of it breaking.
     */
    private void dropAsBroken(BlockState state, BlockPos pos) {
        if (!(getWorld() instanceof ServerWorld world)) {
            discard();
            return;
        }
        if (this.breaksIntoItems) {
            dropStoredBlockEntityContents(pos);
            Block.dropStacks(state, world, pos, null, null, ItemStack.EMPTY);
        } else {
            world.syncWorldEvent(WorldEvents.BLOCK_BROKEN, pos, Block.getRawIdFromState(state));
        }
        discard();
    }

    /** Somewhere it can stand: something solid and whole under it (not leaves), and room where it goes. */
    private boolean canPlaceOn(World world, BlockPos pos, BlockState state) {
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);
        if (belowState.isAir() || belowState.getBlock() instanceof LeavesBlock
                || !belowState.isSideSolidFullSquare(world, below, Direction.UP)) {
            return false;
        }
        return canReplaceAt(world, pos, new ItemStack(state.getBlock()));
    }

    /** Placed at {@code pos}, turned a new way, its block entity's contents put back. */
    private boolean tryPlace(BlockState state, BlockPos pos) {
        World world = getWorld();
        if (!canReplaceAt(world, pos, new ItemStack(state.getBlock()))) return false;
        BlockState placeState = randomizeOrientationState(state, world.random);
        world.setBlockState(pos, placeState, Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD);
        if (this.storedBlockEntityNbt != null && placeState.hasBlockEntity()) {
            BlockEntity blockEntity = world.getBlockEntity(pos);
            if (blockEntity != null) {
                NbtCompound nbt = this.storedBlockEntityNbt.copy();
                nbt.putInt("x", pos.getX());
                nbt.putInt("y", pos.getY());
                nbt.putInt("z", pos.getZ());
                blockEntity.readNbt(nbt);
                blockEntity.markDirty();
                world.updateListeners(pos, placeState, placeState, Block.NOTIFY_ALL);
            }
        }
        discard();
        return true;
    }

    /** Facing, axis and rotation each picked anew at random; waterlogging left as it is. */
    private static BlockState randomizeOrientationState(BlockState in, Random random) {
        BlockState out = in;
        for (Property<?> property : in.getProperties()) {
            if (property == Properties.WATERLOGGED) continue;
            if (property instanceof DirectionProperty directions) {
                out = out.with(directions, pickRandom(directions.getValues(), random));
            } else if (property instanceof EnumProperty<?> values && looksLikeAxisProperty(values)) {
                @SuppressWarnings("unchecked")
                EnumProperty<Direction.Axis> axes = (EnumProperty<Direction.Axis>) values;
                out = out.with(axes, pickRandom(axes.getValues(), random));
            } else if (property instanceof IntProperty rotation && property == Properties.ROTATION) {
                out = out.with(rotation, pickRandom(rotation.getValues(), random));
            }
        }
        return out;
    }

    private static boolean looksLikeAxisProperty(EnumProperty<?> property) {
        if (property == Properties.AXIS || property == Properties.HORIZONTAL_AXIS) return true;
        for (Object value : property.getValues()) {
            if (value instanceof Direction.Axis) return true;
        }
        return false;
    }

    private static <T> T pickRandom(java.util.Collection<T> values, Random random) {
        if (values.isEmpty()) throw new IllegalStateException("No values to pick from");
        int target = random.nextInt(values.size());
        int i = 0;
        for (T value : values) {
            if (i++ == target) return value;
        }
        return values.iterator().next();
    }

    // -------------------------------------------------------------------------
    // Blocks that do something as they land
    // -------------------------------------------------------------------------

    private static boolean isTnt(BlockState state) {
        return state.isOf(Blocks.TNT);
    }

    private static boolean isDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock;
    }

    private static boolean isBed(BlockState state) {
        return state.getBlock() instanceof BedBlock;
    }

    private static boolean isFullyChargedAnchor(BlockState state) {
        return state.getBlock() instanceof RespawnAnchorBlock && state.contains(RespawnAnchorBlock.CHARGES)
                && state.get(RespawnAnchorBlock.CHARGES) >= 4;
    }

    /** A charged anchor explodes where it cannot set a spawn: outside the nether. */
    private static boolean shouldAnchorExplodeOnLanding(ServerWorld world, BlockState state) {
        return isFullyChargedAnchor(state) && (world.getRegistryKey() == World.OVERWORLD || world.getRegistryKey() == World.END);
    }

    /** A bed explodes where it cannot be slept in: the nether and the end. */
    private static boolean shouldBedExplodeOnLanding(ServerWorld world, BlockState state) {
        return isBed(state) && (world.getRegistryKey() == World.NETHER || world.getRegistryKey() == World.END);
    }

    private static void explodeAsPrimedTnt(ServerWorld world, BlockPos pos) {
        TntEntity tnt = new TntEntity(world, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, null);
        tnt.setFuse(0);
        world.spawnEntity(tnt);
    }

    private static void explodeLikeBadRespawn(ServerWorld world, BlockPos pos) {
        world.createExplosion(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, BAD_RESPAWN_EXPLOSION_POWER, true,
                World.ExplosionSourceType.BLOCK);
    }

    private static void dropSingleItem(ServerWorld world, BlockPos pos, ItemStack stack) {
        if (stack != null && !stack.isEmpty()) Block.dropStack(world, pos, stack);
    }

    /**
     * A chest whose loot was still to be rolled: rolled now, so what it drops or is placed with is the
     * loot, not an empty chest that rolls again.
     */
    private void preGenerateLootIfNeeded(ServerWorld world, BlockPos origin) {
        if (this.storedBlockEntityNbt == null) return;
        if (this.storedBlockEntityNbt.contains("Items", NbtElement.LIST_TYPE)) return;
        if (!this.storedBlockEntityNbt.contains("LootTable", NbtElement.STRING_TYPE)) return;
        Identifier lootId = Identifier.tryParse(this.storedBlockEntityNbt.getString("LootTable"));
        if (lootId == null) return;

        LootTable table = world.getServer().getLootManager().getLootTable(lootId);
        long seed = this.storedBlockEntityNbt.contains("LootTableSeed", NbtElement.LONG_TYPE)
                ? this.storedBlockEntityNbt.getLong("LootTableSeed") : 0L;
        LootContextParameterSet parameters = new LootContextParameterSet.Builder(world)
                .add(LootContextParameters.ORIGIN, Vec3d.ofCenter(origin))
                .build(LootContextTypes.CHEST);
        List<ItemStack> generated = new ArrayList<>();
        table.generateLoot(parameters, seed, generated::add);
        if (generated.isEmpty()) return;

        NbtList items = new NbtList();
        int slot = 0;
        for (ItemStack stack : generated) {
            if (stack.isEmpty()) continue;
            NbtCompound item = new NbtCompound();
            item.putByte("Slot", (byte) (slot & 255));
            stack.writeNbt(item);
            items.add(item);
            if (++slot >= 256) break;
        }
        this.storedBlockEntityNbt.put("Items", items);
        this.storedBlockEntityNbt.remove("LootTable");
        this.storedBlockEntityNbt.remove("LootTableSeed");
    }

    private void dropStoredBlockEntityContents(BlockPos dropPos) {
        if (this.storedBlockEntityNbt == null || !this.storedBlockEntityNbt.contains("Items", NbtElement.LIST_TYPE)) return;
        NbtList items = this.storedBlockEntityNbt.getList("Items", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.fromNbt(items.getCompound(i));
            if (!stack.isEmpty()) Block.dropStack(getWorld(), dropPos, stack);
        }
        this.storedBlockEntityNbt.remove("Items");
    }

    // -------------------------------------------------------------------------
    // Saving
    // -------------------------------------------------------------------------

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        this.age = nbt.getInt("Age");
        this.noClipTicks = nbt.getInt("NoClipTicks");
        if (nbt.contains("MaxAge", NbtElement.INT_TYPE)) this.maxAge = Math.max(1, nbt.getInt("MaxAge"));
        if (nbt.contains("BreaksIntoItems", NbtElement.BYTE_TYPE)) this.breaksIntoItems = nbt.getBoolean("BreaksIntoItems");
        if (nbt.contains("OriginPos", NbtElement.LONG_TYPE)) this.originPos = BlockPos.fromLong(nbt.getLong("OriginPos"));

        setSpinFactorX(nbt.getFloat("SpinX"));
        setSpinFactorY(nbt.getFloat("SpinY"));
        setSpinFactorZ(nbt.getFloat("SpinZ"));
        setInitialRotation(nbt.getFloat("InitYaw"), nbt.getFloat("InitPitch"), nbt.getFloat("InitRoll"));

        if (nbt.contains("BlockState", NbtElement.COMPOUND_TYPE)) {
            setTrackedBlockState(NbtHelper.toBlockState(getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                    nbt.getCompound("BlockState")));
        }
        this.storedBlockEntityNbt = nbt.contains("BlockEntityNbt", NbtElement.COMPOUND_TYPE) ? nbt.getCompound("BlockEntityNbt").copy() : null;

        if (nbt.contains("LandingReplacement", NbtElement.COMPOUND_TYPE)) {
            NbtCompound replacement = nbt.getCompound("LandingReplacement");
            if (replacement.contains("State", NbtElement.COMPOUND_TYPE)) {
                this.landingReplacementState = NbtHelper.toBlockState(getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                        replacement.getCompound("State"));
                this.landingReplacementSearchDepth = replacement.getInt("Depth");
            }
        }

        if (nbt.contains("Launched", NbtElement.BYTE_TYPE)) setLaunched(nbt.getBoolean("Launched"));
        if (nbt.contains("ChargeCenter", NbtElement.LONG_TYPE)) this.dataTracker.set(CHARGE_CENTER, BlockPos.fromLong(nbt.getLong("ChargeCenter")));
        if (nbt.contains("ChargeRadius", NbtElement.INT_TYPE)) this.dataTracker.set(CHARGE_RADIUS, Math.max(1, nbt.getInt("ChargeRadius")));
        if (nbt.contains("ChargeStart", NbtElement.LONG_TYPE)) this.dataTracker.set(CHARGE_START_TIME, Math.max(0L, nbt.getLong("ChargeStart")));
        if (nbt.contains("ChargeDuration", NbtElement.INT_TYPE)) this.dataTracker.set(CHARGE_DURATION, Math.max(1, nbt.getInt("ChargeDuration")));
        if (nbt.contains("TremorSeed", NbtElement.INT_TYPE)) this.dataTracker.set(TREMOR_SEED, nbt.getInt("TremorSeed"));
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Age", this.age);
        nbt.putInt("NoClipTicks", this.noClipTicks);
        nbt.putInt("MaxAge", this.maxAge);
        nbt.putBoolean("BreaksIntoItems", this.breaksIntoItems);
        nbt.putLong("OriginPos", this.originPos.asLong());

        nbt.putFloat("SpinX", getSpinFactorX());
        nbt.putFloat("SpinY", getSpinFactorY());
        nbt.putFloat("SpinZ", getSpinFactorZ());
        nbt.putFloat("InitYaw", this.dataTracker.get(INIT_YAW));
        nbt.putFloat("InitPitch", this.dataTracker.get(INIT_PITCH));
        nbt.putFloat("InitRoll", this.dataTracker.get(INIT_ROLL));

        nbt.put("BlockState", NbtHelper.fromBlockState(getTrackedBlockState()));
        if (this.storedBlockEntityNbt != null) nbt.put("BlockEntityNbt", this.storedBlockEntityNbt);
        if (this.landingReplacementState != null) {
            NbtCompound replacement = new NbtCompound();
            replacement.put("State", NbtHelper.fromBlockState(this.landingReplacementState));
            replacement.putInt("Depth", this.landingReplacementSearchDepth);
            nbt.put("LandingReplacement", replacement);
        }

        nbt.putBoolean("Launched", isLaunched());
        nbt.putLong("ChargeCenter", getChargeCenter().asLong());
        nbt.putInt("ChargeRadius", getChargeRadius());
        nbt.putLong("ChargeStart", getChargeStartTime());
        nbt.putInt("ChargeDuration", getChargeDuration());
        nbt.putInt("TremorSeed", getTremorSeed());
    }
}
