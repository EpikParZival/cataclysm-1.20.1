package parzival.cataclysm.entity;

import net.minecraft.block.*;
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
import net.minecraft.state.property.*;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

    // charging support
    private static final TrackedData<Boolean> LAUNCHED =
            DataTracker.registerData(FallingSpinningBlockEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // ✅ Tremor data (client render only)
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

    private static final int NO_CLIP_TICKS_ON_SPAWN = 0;

    // “Bad respawn point” style power (beds/anchors)
    private static final float BAD_RESPAWN_EXPLOSION_POWER = 5.0f;

    // ✅ Campfire fire-scatter tuning
    private static final int CAMPFIRE_FIRE_TRIES = 18;
    private static final int CAMPFIRE_FIRE_MAX_PLACED = 8;
    private static final int CAMPFIRE_FIRE_RADIUS = 2;

    private int age;
    private int timeOnGround;
    private int noClipTicks;

    private BlockPos originPos = BlockPos.ORIGIN;

    private NbtCompound storedBlockEntityNbt; // nullable

    private boolean rotationInitialized = false;
    private float rotYaw, rotPitch, rotRoll;
    private float prevRotYaw, prevRotPitch, prevRotRoll;

    @Nullable private BlockState landingReplacementState = null;
    private int landingReplacementSearchDepth = 0;

    public FallingSpinningBlockEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = false;
        this.noClipTicks = 0;
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public static FallingSpinningBlockEntity spawn(EntityType<FallingSpinningBlockEntity> type, World world, BlockPos pos, BlockState state) {
        FallingSpinningBlockEntity entity = type.create(world);
        if (entity == null) return null;

        entity.originPos = pos.toImmutable();

        entity.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        entity.updateBoundingBox();

        if (state.contains(Properties.WATERLOGGED)) {
            state = state.with(Properties.WATERLOGGED, false);
        }
        entity.setTrackedBlockState(state);

        entity.noClipTicks = NO_CLIP_TICKS_ON_SPAWN;
        entity.noClip = (NO_CLIP_TICKS_ON_SPAWN > 0);

        entity.setLaunched(true);

        // ✅ spawn straight
        entity.setSpinFactorX(0f);
        entity.setSpinFactorY(0f);
        entity.setSpinFactorZ(0f);
        entity.setInitialRotation(0f, 0f, 0f);

        // default tremor seed (stable per entity)
        entity.setTremorSeed(world.random.nextInt());

        // Capture BlockEntity NBT if exists (server-side)
        if (!world.isClient && state.hasBlockEntity()) {
            BlockEntity be = world.getBlockEntity(pos);
            if (be != null) {
                entity.storedBlockEntityNbt = be.createNbtWithId();
                if (world instanceof ServerWorld sw) {
                    entity.preGenerateLootIfNeeded(sw, pos);
                }
            }
        }

        return entity;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(BLOCK_STATE, Optional.empty());

        this.dataTracker.startTracking(SPIN_FACTOR_X, 0f);
        this.dataTracker.startTracking(SPIN_FACTOR_Y, 0f);
        this.dataTracker.startTracking(SPIN_FACTOR_Z, 0f);

        this.dataTracker.startTracking(INIT_YAW, 0f);
        this.dataTracker.startTracking(INIT_PITCH, 0f);
        this.dataTracker.startTracking(INIT_ROLL, 0f);

        this.dataTracker.startTracking(LAUNCHED, true);

        // tremor defaults
        this.dataTracker.startTracking(CHARGE_CENTER, BlockPos.ORIGIN);
        this.dataTracker.startTracking(CHARGE_RADIUS, 1);
        this.dataTracker.startTracking(CHARGE_START_TIME, 0L);
        this.dataTracker.startTracking(CHARGE_DURATION, 1);
        this.dataTracker.startTracking(TREMOR_SEED, 0);
    }

    public void setTrackedBlockState(BlockState state) { this.dataTracker.set(BLOCK_STATE, Optional.of(state)); }
    public BlockState getTrackedBlockState() { return this.dataTracker.get(BLOCK_STATE).orElse(Blocks.AIR.getDefaultState()); }

    public void setSpinFactorX(float f) { this.dataTracker.set(SPIN_FACTOR_X, f); }
    public void setSpinFactorY(float f) { this.dataTracker.set(SPIN_FACTOR_Y, f); }
    public void setSpinFactorZ(float f) { this.dataTracker.set(SPIN_FACTOR_Z, f); }
    public float getSpinFactorX() { return this.dataTracker.get(SPIN_FACTOR_X); }
    public float getSpinFactorY() { return this.dataTracker.get(SPIN_FACTOR_Y); }
    public float getSpinFactorZ() { return this.dataTracker.get(SPIN_FACTOR_Z); }

    public void setInitialRotation(float yawDeg, float pitchDeg, float rollDeg) {
        this.dataTracker.set(INIT_YAW, MathHelper.wrapDegrees(yawDeg));
        this.dataTracker.set(INIT_PITCH, MathHelper.wrapDegrees(pitchDeg));
        this.dataTracker.set(INIT_ROLL, MathHelper.wrapDegrees(rollDeg));
        this.rotationInitialized = false;
    }

    public BlockPos getOriginPos() {
        return originPos;
    }

    // ✅ Charging control
    public void setLaunched(boolean launched) {
        this.dataTracker.set(LAUNCHED, launched);

        if (!launched) {
            // charging: no spin + straight
            setSpinFactorX(0f);
            setSpinFactorY(0f);
            setSpinFactorZ(0f);
            setInitialRotation(0f, 0f, 0f);

            this.noClipTicks = 0;
            this.noClip = false;
        }

        this.rotationInitialized = false;
    }

    public boolean isLaunched() {
        return this.dataTracker.get(LAUNCHED);
    }

    public void setNoClipTicks(int ticks) {
        this.noClipTicks = Math.max(0, ticks);
        this.noClip = this.noClipTicks > 0;
    }

    public void setLandingReplacement(@Nullable BlockState state, int searchDepth) {
        this.landingReplacementState = state;
        this.landingReplacementSearchDepth = Math.max(0, searchDepth);
    }

    // ✅ Tremor setters/getters
    public void setChargeTremorData(BlockPos center, int radius, long startTime, int durationTicks, int seed) {
        this.dataTracker.set(CHARGE_CENTER, center == null ? BlockPos.ORIGIN : center.toImmutable());
        this.dataTracker.set(CHARGE_RADIUS, Math.max(1, radius));
        this.dataTracker.set(CHARGE_START_TIME, Math.max(0L, startTime));
        this.dataTracker.set(CHARGE_DURATION, Math.max(1, durationTicks));
        this.dataTracker.set(TREMOR_SEED, seed);
    }

    public BlockPos getChargeCenter() { return this.dataTracker.get(CHARGE_CENTER); }
    public int getChargeRadius() { return Math.max(1, this.dataTracker.get(CHARGE_RADIUS)); }
    public long getChargeStartTime() { return this.dataTracker.get(CHARGE_START_TIME); }
    public int getChargeDuration() { return Math.max(1, this.dataTracker.get(CHARGE_DURATION)); }
    public int getTremorSeed() { return this.dataTracker.get(TREMOR_SEED); }
    private void setTremorSeed(int seed) { this.dataTracker.set(TREMOR_SEED, seed); }

    public float getRenderYaw(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, prevRotYaw, rotYaw);
    }
    public float getRenderPitch(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, prevRotPitch, rotPitch);
    }
    public float getRenderRoll(float tickDelta) {
        return MathHelper.lerpAngleDegrees(tickDelta, prevRotRoll, rotRoll);
    }

    @Override
    public void tick() {
        super.tick();

        if (noClipTicks > 0) {
            noClipTicks--;
            this.noClip = true;
        } else {
            this.noClip = false;
        }

        if (getWorld().isClient) {
            tickClientRotation();
        }

        age++;

        // charging: visual-only, frozen
        if (!isLaunched()) {
            setVelocity(Vec3d.ZERO);
            this.velocityModified = true;
            updateBoundingBox();
            return;
        }

        if (!isOnGround()) {
            setVelocity(getVelocity().add(0, -0.03, 0));
        }

        move(MovementType.SELF, getVelocity());
        updateBoundingBox();

        if (isOnGround()) {
            timeOnGround++;

            setVelocity(Vec3d.ZERO);

            setSpinFactorX(getSpinFactorX() * 0.8f);
            setSpinFactorY(getSpinFactorY() * 0.8f);
            setSpinFactorZ(getSpinFactorZ() * 0.8f);

            if (!getWorld().isClient) {
                ServerWorld sw = (ServerWorld) getWorld();
                BlockState state = getTrackedBlockState();
                BlockPos landPos = getBlockPos();

                // 💥 TNT
                if (isTnt(state)) {
                    explodeAsPrimedTnt(sw, landPos);
                    discard();
                    return;
                }

                // 💥 Respawn Anchor
                if (shouldAnchorExplodeOnLanding(sw, state)) {
                    explodeLikeBadRespawn(sw, landPos);
                    discard();
                    return;
                }

                // 💥 Bed
                if (shouldBedExplodeOnLanding(sw, state)) {
                    explodeLikeBadRespawn(sw, landPos);
                    discard();
                    return;
                }

                // 🔥 Campfire special: fire leaves the campfire and lands around it
                if (isLitCampfire(state)) {
                    boolean soul = isSoulCampfire(state);
                    BlockState unlit = makeCampfireUnlit(state);

                    BlockPos placed = placeCampfireUnlit(sw, unlit, landPos);
                    if (placed != null) {
                        scatterCampfireFire(sw, placed, soul);
                        discard();
                        return;
                    }

                    dropAsBroken(state, landPos);
                    return;
                }

                // 🔥 Landing replacement
                if (landingReplacementState != null) {
                    placeLandingReplacement(sw, landPos, landingReplacementState, landingReplacementSearchDepth);
                    discard();
                    return;
                }

                // 🛏️ Bed in overworld: place
                if (isBed(state)) {
                    if (tryPlaceOrDrop(state, landPos)) return;
                    dropSingleItem(sw, landPos, new ItemStack(state.getBlock()));
                    discard();
                    return;
                }

                // Normal blocks: place-or-drop
                if (tryPlaceOrDrop(state, landPos)) {
                    return;
                }
            }
        } else {
            timeOnGround = 0;
            setVelocity(getVelocity().multiply(0.98));
        }

        if (!getWorld().isClient && (age > 200 || getY() < getWorld().getBottomY())) {
            dropAsBroken(getTrackedBlockState(), getBlockPos());
        }
    }

    private void tickClientRotation() {
        if (!rotationInitialized) {
            rotYaw = dataTracker.get(INIT_YAW);
            rotPitch = dataTracker.get(INIT_PITCH);
            rotRoll = dataTracker.get(INIT_ROLL);

            prevRotYaw = rotYaw;
            prevRotPitch = rotPitch;
            prevRotRoll = rotRoll;

            rotationInitialized = true;
        }

        prevRotYaw = rotYaw;
        prevRotPitch = rotPitch;
        prevRotRoll = rotRoll;

        if (!isLaunched()) return;

        if (!isOnGround()) {
            rotYaw = MathHelper.wrapDegrees(rotYaw + getSpinFactorX());
            rotPitch = MathHelper.wrapDegrees(rotPitch + getSpinFactorY());
            rotRoll = MathHelper.wrapDegrees(rotRoll + getSpinFactorZ());
        } else {
            rotYaw = MathHelper.wrapDegrees(rotYaw * 0.98f);
            rotPitch = MathHelper.wrapDegrees(rotPitch * 0.98f);
            rotRoll = MathHelper.wrapDegrees(rotRoll * 0.98f);
        }
    }

    private void updateBoundingBox() {
        double x = getX();
        double y = getY();
        double z = getZ();
        this.setBoundingBox(new Box(x - 0.5, y, z - 0.5, x + 0.5, y + 1.0, z + 0.5));
    }

    @Override
    public boolean isCollidable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    // -----------------------------------------
    // Campfire landing behavior
    // -----------------------------------------

    private static boolean isLitCampfire(BlockState state) {
        return state.getBlock() instanceof CampfireBlock
                && state.contains(CampfireBlock.LIT)
                && state.get(CampfireBlock.LIT);
    }

    private static boolean isSoulCampfire(BlockState state) {
        return state.getBlock() == Blocks.SOUL_CAMPFIRE;
    }

    private static BlockState makeCampfireUnlit(BlockState state) {
        if (state.contains(CampfireBlock.LIT)) {
            return state.with(CampfireBlock.LIT, false);
        }
        return state;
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

        int flags = Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD;

        for (BlockPos p : candidates) {
            if (!world.getFluidState(p).isEmpty()) continue;
            if (!canReplaceAt(world, p, stack)) continue;
            if (!unlitState.canPlaceAt(world, p)) continue;

            world.setBlockState(p, unlitState, flags);
            return p.toImmutable();
        }

        return null;
    }

    private static void scatterCampfireFire(ServerWorld world, BlockPos campfirePos, boolean soul) {
        // ✅ Resolve fire at placement time so:
        // - normal campfire can place SOUL_FIRE on soul sand/soil
        // - soul campfire places FIRE on normal blocks (instead of placing SOUL_FIRE that instantly dies)
        java.util.Random r = new java.util.Random((long) campfirePos.asLong() ^ world.getTime());

        int placed = 0;

        for (int i = 0; i < CAMPFIRE_FIRE_TRIES && placed < CAMPFIRE_FIRE_MAX_PLACED; i++) {
            int dx = r.nextInt(CAMPFIRE_FIRE_RADIUS * 2 + 1) - CAMPFIRE_FIRE_RADIUS;
            int dz = r.nextInt(CAMPFIRE_FIRE_RADIUS * 2 + 1) - CAMPFIRE_FIRE_RADIUS;
            if (dx == 0 && dz == 0) continue;

            BlockPos p = campfirePos.add(dx, 0, dz);

            for (int dy = 0; dy <= 1; dy++) {
                BlockPos at = p.up(dy);

                if (!world.getBlockState(at).isAir()) continue;
                if (!world.getFluidState(at).isEmpty()) continue;

                BlockState resolved = AbstractFireBlock.getState(world, at);
                if (resolved.canPlaceAt(world, at)) {
                    world.setBlockState(at, resolved, Block.NOTIFY_ALL);
                    placed++;
                    break;
                }
            }
        }
    }

    // -----------------------------------------
    // Placement / landing helpers
    // -----------------------------------------

    private static boolean isFireState(BlockState s) {
        return s != null && (s.isOf(Blocks.FIRE) || s.isOf(Blocks.SOUL_FIRE));
    }

    private static void placeLandingReplacement(World world, BlockPos origin, BlockState placeState, int maxDown) {
        int bottomY = world.getBottomY();

        for (int i = 0; i <= maxDown; i++) {
            BlockPos p = origin.down(i);
            if (p.getY() < bottomY) break;

            if (!world.getFluidState(p).isEmpty()) continue;
            if (!world.getBlockState(p).isAir()) continue;

            BlockState resolved = placeState;

            // ✅ This is the key: decide FIRE vs SOUL_FIRE based on the block under p
            if (isFireState(placeState)) {
                resolved = AbstractFireBlock.getState(world, p);
            }

            if (resolved.canPlaceAt(world, p)) {
                world.setBlockState(p, resolved, Block.NOTIFY_ALL);
                return;
            }
        }
    }

    private boolean tryPlaceOrDrop(BlockState state, BlockPos pos) {
        World world = getWorld();

        if (tryPlaceSpecial(world, state, pos)) return true;

        if (canPlaceOn(world, pos, state) && tryPlace(state, pos)) return true;

        BlockPos below = pos.down();
        if (tryPlaceSpecial(world, state, below)) return true;
        if (canPlaceOn(world, below, state) && tryPlace(state, below)) return true;

        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos sidePos = pos.offset(dir);
            if (tryPlaceSpecial(world, state, sidePos)) return true;
            if (canPlaceOn(world, sidePos, state) && tryPlace(state, sidePos)) return true;
        }

        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockPos diagonalPos = pos.offset(dir).down();
            if (tryPlaceSpecial(world, state, diagonalPos)) return true;
            if (canPlaceOn(world, diagonalPos, state) && tryPlace(state, diagonalPos)) return true;
        }

        for (int i = 1; i <= 10; i++) {
            BlockPos checkPos = pos.down(i);
            if (tryPlaceSpecial(world, state, checkPos)) return true;
            if (canPlaceOn(world, checkPos, state) && tryPlace(state, checkPos)) return true;
        }

        if (!world.isClient && world instanceof ServerWorld sw) {
            if (isBed(state) || isDoor(state)) {
                dropSingleItem(sw, pos, new ItemStack(state.getBlock()));
                discard();
                return true;
            }
        }

        dropAsBroken(state, pos);
        return true;
    }

    private boolean tryPlaceSpecial(World world, BlockState state, BlockPos pos) {
        if (world.isClient) return false;

        if (isDoor(state)) return tryPlaceDoor((ServerWorld) world, pos, state);

        if (isBed(state)) {
            if (((ServerWorld) world).getRegistryKey() == World.OVERWORLD) {
                return tryPlaceBed((ServerWorld) world, pos, state);
            }
        }
        return false;
    }

    private boolean tryPlaceDoor(ServerWorld world, BlockPos lowerPos, BlockState state) {
        if (!(state.getBlock() instanceof DoorBlock)) return false;

        BlockPos upperPos = lowerPos.up();
        if (upperPos.getY() >= world.getTopY()) return false;

        BlockPos below = lowerPos.down();
        if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) return false;

        ItemStack stack = new ItemStack(state.getBlock());
        if (!canReplaceAt(world, lowerPos, stack)) return false;
        if (!canReplaceAt(world, upperPos, stack)) return false;

        BlockState randomized = randomizeOrientationState(state, world.random);

        BlockState lower = randomized.with(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState upper = randomized.with(DoorBlock.HALF, DoubleBlockHalf.UPPER);

        int flags = Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD;
        world.setBlockState(lowerPos, lower, flags);
        world.setBlockState(upperPos, upper, flags);

        discard();
        return true;
    }

    private boolean tryPlaceBed(ServerWorld world, BlockPos anyPos, BlockState state) {
        if (!(state.getBlock() instanceof BedBlock)) return false;
        if (!state.contains(BedBlock.FACING) || !state.contains(BedBlock.PART)) return false;

        BlockState randomized = randomizeOrientationState(state, world.random);

        Direction facing = randomized.get(BedBlock.FACING);
        BedPart part = randomized.get(BedBlock.PART);

        BlockPos footPos = (part == BedPart.FOOT) ? anyPos : anyPos.offset(facing.getOpposite());
        BlockPos headPos = footPos.offset(facing);

        if (headPos.getY() >= world.getTopY()) return false;

        BlockPos below = footPos.down();
        if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) return false;

        ItemStack stack = new ItemStack(randomized.getBlock());
        if (!canReplaceAt(world, footPos, stack)) return false;
        if (!canReplaceAt(world, headPos, stack)) return false;

        BlockState base = randomized;
        if (base.contains(BedBlock.OCCUPIED)) base = base.with(BedBlock.OCCUPIED, false);

        BlockState foot = base.with(BedBlock.PART, BedPart.FOOT).with(BedBlock.FACING, facing);
        BlockState head = base.with(BedBlock.PART, BedPart.HEAD).with(BedBlock.FACING, facing);

        int flags = Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD;
        world.setBlockState(footPos, foot, flags);
        world.setBlockState(headPos, head, flags);

        discard();
        return true;
    }

    private boolean canReplaceAt(World world, BlockPos pos, ItemStack stack) {
        BlockState at = world.getBlockState(pos);
        ItemPlacementContext context = new ItemPlacementContext(
                world,
                null,
                Hand.MAIN_HAND,
                stack,
                new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false)
        );
        return at.isAir() || at.canReplace(context);
    }

    private void dropAsBroken(BlockState state, BlockPos pos) {
        World world = getWorld();
        if (!(world instanceof ServerWorld sw)) {
            discard();
            return;
        }

        dropStoredBlockEntityContents(pos);
        Block.dropStacks(state, sw, pos, null, null, ItemStack.EMPTY);
        discard();
    }

    private boolean canPlaceOn(World world, BlockPos pos, BlockState state) {
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);

        if (belowState.isAir()
                || belowState.getBlock() instanceof LeavesBlock
                || !belowState.isSideSolidFullSquare(world, below, Direction.UP)) {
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
            BlockState placeState = randomizeOrientationState(state, world.random);

            world.setBlockState(pos, placeState, Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD);

            if (storedBlockEntityNbt != null && placeState.hasBlockEntity()) {
                BlockEntity be = world.getBlockEntity(pos);
                if (be != null) {
                    NbtCompound nbt = storedBlockEntityNbt.copy();
                    nbt.putInt("x", pos.getX());
                    nbt.putInt("y", pos.getY());
                    nbt.putInt("z", pos.getZ());

                    be.readNbt(nbt);
                    be.markDirty();
                    world.updateListeners(pos, placeState, placeState, Block.NOTIFY_ALL);
                }
            }

            discard();
            return true;
        }

        return false;
    }

    private static BlockState randomizeOrientationState(BlockState in, Random rand) {
        BlockState s = in;

        for (Property<?> prop : in.getProperties()) {
            if (prop == Properties.WATERLOGGED) continue;

            if (prop instanceof DirectionProperty dp) {
                Direction chosen = pickRandom(dp.getValues(), rand);
                s = s.with(dp, chosen);
                continue;
            }

            if (prop instanceof EnumProperty<?> ep) {
                if (looksLikeAxisProperty(ep)) {
                    @SuppressWarnings("unchecked")
                    EnumProperty<Direction.Axis> axisProp = (EnumProperty<Direction.Axis>) ep;
                    Direction.Axis chosen = pickRandom(axisProp.getValues(), rand);
                    s = s.with(axisProp, chosen);
                }
                continue;
            }

            if (prop instanceof IntProperty ip && prop == Properties.ROTATION) {
                Integer chosen = pickRandom(ip.getValues(), rand);
                s = s.with(ip, chosen);
            }
        }

        return s;
    }

    private static boolean looksLikeAxisProperty(EnumProperty<?> ep) {
        if (ep == Properties.AXIS || ep == Properties.HORIZONTAL_AXIS) return true;
        for (Object v : ep.getValues()) {
            if (v instanceof Direction.Axis) return true;
        }
        return false;
    }

    private static <T> T pickRandom(Iterable<T> values, Random rand) {
        int size = 0;
        for (T ignored : values) size++;
        if (size <= 1) {
            for (T v : values) return v;
        }

        int target = rand.nextInt(size);
        int i = 0;
        for (T v : values) {
            if (i++ == target) return v;
        }
        for (T v : values) return v;
        throw new IllegalStateException("No values to pick from");
    }

    private static boolean isTnt(BlockState state) {
        return state.getBlock() == Blocks.TNT;
    }

    private static boolean isDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock;
    }

    private static boolean isBed(BlockState state) {
        return state.getBlock() instanceof BedBlock;
    }

    private static boolean isFullyChargedAnchor(BlockState state) {
        if (!(state.getBlock() instanceof RespawnAnchorBlock)) return false;
        return state.contains(RespawnAnchorBlock.CHARGES) && state.get(RespawnAnchorBlock.CHARGES) >= 4;
    }

    private static boolean shouldAnchorExplodeOnLanding(ServerWorld world, BlockState state) {
        return isFullyChargedAnchor(state) && (world.getRegistryKey() == World.OVERWORLD || world.getRegistryKey() == World.END);
    }

    private static boolean shouldBedExplodeOnLanding(ServerWorld world, BlockState state) {
        return isBed(state) && (world.getRegistryKey() == World.NETHER || world.getRegistryKey() == World.END);
    }

    private static void explodeAsPrimedTnt(ServerWorld world, BlockPos pos) {
        TntEntity tnt = new TntEntity(world,
                pos.getX() + 0.5,
                pos.getY() + 0.0,
                pos.getZ() + 0.5,
                null
        );
        tnt.setFuse(0);
        world.spawnEntity(tnt);
    }

    private static void explodeLikeBadRespawn(ServerWorld world, BlockPos pos) {
        world.createExplosion(
                null,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                BAD_RESPAWN_EXPLOSION_POWER,
                true,
                World.ExplosionSourceType.BLOCK
        );
    }

    private static void dropSingleItem(ServerWorld world, BlockPos pos, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        Block.dropStack(world, pos, stack);
    }

    private void preGenerateLootIfNeeded(ServerWorld world, BlockPos originPos) {
        if (storedBlockEntityNbt == null) return;

        if (storedBlockEntityNbt.contains("Items", NbtElement.LIST_TYPE)) return;
        if (!storedBlockEntityNbt.contains("LootTable", NbtElement.STRING_TYPE)) return;

        String lootTableStr = storedBlockEntityNbt.getString("LootTable");
        if (lootTableStr == null || lootTableStr.isEmpty()) return;

        Identifier lootId;
        try {
            lootId = new Identifier(lootTableStr);
        } catch (Exception ignored) {
            return;
        }

        LootTable table = world.getServer().getLootManager().getLootTable(lootId);

        long seed = 0L;
        if (storedBlockEntityNbt.contains("LootTableSeed", NbtElement.LONG_TYPE)) {
            seed = storedBlockEntityNbt.getLong("LootTableSeed");
        }

        LootContextParameterSet params = new LootContextParameterSet.Builder(world)
                .add(LootContextParameters.ORIGIN, Vec3d.ofCenter(originPos))
                .build(LootContextTypes.CHEST);

        List<ItemStack> generated = new ArrayList<>();
        table.generateLoot(params, seed, generated::add);

        if (generated.isEmpty()) return;

        NbtList itemsList = new NbtList();
        int slot = 0;

        for (ItemStack stack : generated) {
            if (stack.isEmpty()) continue;

            NbtCompound itemTag = new NbtCompound();
            itemTag.putByte("Slot", (byte) (slot & 255));
            stack.writeNbt(itemTag);
            itemsList.add(itemTag);

            slot++;
            if (slot >= 256) break;
        }

        storedBlockEntityNbt.put("Items", itemsList);
        storedBlockEntityNbt.remove("LootTable");
        storedBlockEntityNbt.remove("LootTableSeed");
    }

    private void dropStoredBlockEntityContents(BlockPos dropPos) {
        if (storedBlockEntityNbt == null) return;
        if (!storedBlockEntityNbt.contains("Items", NbtElement.LIST_TYPE)) return;

        NbtList items = storedBlockEntityNbt.getList("Items", NbtElement.COMPOUND_TYPE);
        if (items.isEmpty()) return;

        World world = getWorld();

        for (int i = 0; i < items.size(); i++) {
            NbtCompound itemTag = items.getCompound(i);
            ItemStack stack = ItemStack.fromNbt(itemTag);
            if (!stack.isEmpty()) {
                Block.dropStack(world, dropPos, stack);
            }
        }

        storedBlockEntityNbt.remove("Items");
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        age = nbt.getInt("Age");
        noClipTicks = nbt.getInt("NoClipTicks");

        if (nbt.contains("OriginPos", NbtElement.LONG_TYPE)) {
            originPos = BlockPos.fromLong(nbt.getLong("OriginPos"));
        }

        setSpinFactorX(nbt.getFloat("SpinX"));
        setSpinFactorY(nbt.getFloat("SpinY"));
        setSpinFactorZ(nbt.getFloat("SpinZ"));

        setInitialRotation(
                nbt.getFloat("InitYaw"),
                nbt.getFloat("InitPitch"),
                nbt.getFloat("InitRoll")
        );

        if (nbt.contains("BlockState")) {
            BlockState state = NbtHelper.toBlockState(
                    getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                    nbt.getCompound("BlockState")
            );
            setTrackedBlockState(state);
        }

        storedBlockEntityNbt = nbt.contains("BlockEntityNbt") ? nbt.getCompound("BlockEntityNbt").copy() : null;

        if (nbt.contains("LandingReplacement", NbtElement.COMPOUND_TYPE)) {
            NbtCompound lr = nbt.getCompound("LandingReplacement");
            if (lr.contains("State", NbtElement.COMPOUND_TYPE)) {
                BlockState rs = NbtHelper.toBlockState(
                        getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                        lr.getCompound("State")
                );
                landingReplacementState = rs;
                landingReplacementSearchDepth = lr.getInt("Depth");
            }
        }

        if (nbt.contains("Launched", NbtElement.BYTE_TYPE)) {
            setLaunched(nbt.getBoolean("Launched"));
        }

        if (nbt.contains("ChargeCenter", NbtElement.LONG_TYPE)) {
            dataTracker.set(CHARGE_CENTER, BlockPos.fromLong(nbt.getLong("ChargeCenter")));
        }
        if (nbt.contains("ChargeRadius", NbtElement.INT_TYPE)) {
            dataTracker.set(CHARGE_RADIUS, Math.max(1, nbt.getInt("ChargeRadius")));
        }
        if (nbt.contains("ChargeStart", NbtElement.LONG_TYPE)) {
            dataTracker.set(CHARGE_START_TIME, Math.max(0L, nbt.getLong("ChargeStart")));
        }
        if (nbt.contains("ChargeDuration", NbtElement.INT_TYPE)) {
            dataTracker.set(CHARGE_DURATION, Math.max(1, nbt.getInt("ChargeDuration")));
        }
        if (nbt.contains("TremorSeed", NbtElement.INT_TYPE)) {
            dataTracker.set(TREMOR_SEED, nbt.getInt("TremorSeed"));
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Age", age);
        nbt.putInt("NoClipTicks", noClipTicks);
        nbt.putLong("OriginPos", originPos.asLong());

        nbt.putFloat("SpinX", getSpinFactorX());
        nbt.putFloat("SpinY", getSpinFactorY());
        nbt.putFloat("SpinZ", getSpinFactorZ());

        nbt.putFloat("InitYaw", dataTracker.get(INIT_YAW));
        nbt.putFloat("InitPitch", dataTracker.get(INIT_PITCH));
        nbt.putFloat("InitRoll", dataTracker.get(INIT_ROLL));

        nbt.put("BlockState", NbtHelper.fromBlockState(getTrackedBlockState()));

        if (storedBlockEntityNbt != null) {
            nbt.put("BlockEntityNbt", storedBlockEntityNbt);
        }

        if (landingReplacementState != null) {
            NbtCompound lr = new NbtCompound();
            lr.put("State", NbtHelper.fromBlockState(landingReplacementState));
            lr.putInt("Depth", landingReplacementSearchDepth);
            nbt.put("LandingReplacement", lr);
        }

        nbt.putBoolean("Launched", isLaunched());

        nbt.putLong("ChargeCenter", getChargeCenter().asLong());
        nbt.putInt("ChargeRadius", getChargeRadius());
        nbt.putLong("ChargeStart", getChargeStartTime());
        nbt.putInt("ChargeDuration", getChargeDuration());
        nbt.putInt("TremorSeed", getTremorSeed());
    }

    @Override
    public boolean isAttackable() { return true; }
}
