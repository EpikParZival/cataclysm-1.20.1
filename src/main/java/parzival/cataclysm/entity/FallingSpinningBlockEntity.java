package parzival.cataclysm.entity;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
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
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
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

    private static final int NO_CLIP_TICKS_ON_SPAWN = 0;

    // “Bad respawn point” style power (beds/anchors)
    private static final float BAD_RESPAWN_EXPLOSION_POWER = 5.0f;

    private int age;
    private int timeOnGround;
    private int noClipTicks;

    private BlockPos originPos = BlockPos.ORIGIN;

    private NbtCompound storedBlockEntityNbt; // nullable

    private boolean rotationInitialized = false;
    private float rotYaw, rotPitch, rotRoll;
    private float prevRotYaw, prevRotPitch, prevRotRoll;

    // Optional landing replacement (used for torches/lanterns => fire)
    @Nullable private BlockState landingReplacementState = null;
    private int landingReplacementSearchDepth = 0;

    public FallingSpinningBlockEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = false;
        this.noClipTicks = 0;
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

        entity.setSpinFactorX(world.random.nextFloat() * 20f - 10f);
        entity.setSpinFactorY(world.random.nextFloat() * 20f - 10f);
        entity.setSpinFactorZ(world.random.nextFloat() * 20f - 10f);

        entity.setInitialRotation(
                world.random.nextFloat() * 360f,
                world.random.nextFloat() * 360f,
                world.random.nextFloat() * 360f
        );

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

    // For torches/lanterns etc. (you call this when spawning)
    public void setLandingReplacement(@Nullable BlockState state, int searchDepth) {
        this.landingReplacementState = state;
        this.landingReplacementSearchDepth = Math.max(0, searchDepth);
    }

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

        if (!isOnGround()) {
            setVelocity(getVelocity().add(0, -0.03, 0));
        }

        move(MovementType.SELF, getVelocity());
        updateBoundingBox();

        if (isOnGround()) {
            timeOnGround++;

            // stop movement when landed
            setVelocity(0, 0, 0);

            // damp spin
            setSpinFactorX(getSpinFactorX() * 0.8f);
            setSpinFactorY(getSpinFactorY() * 0.8f);
            setSpinFactorZ(getSpinFactorZ() * 0.8f);

            // ----- SERVER: resolve landing result -----
            if (!getWorld().isClient) {
                ServerWorld sw = (ServerWorld) getWorld();
                BlockState state = getTrackedBlockState();
                BlockPos landPos = getBlockPos();

                // 💥 TNT: explode on landing (no place, no drop)
                if (isTnt(state)) {
                    explodeAsPrimedTnt(sw, landPos);
                    discard();
                    return;
                }

                // 💥 Respawn Anchor: fully charged, ONLY in overworld (your rule)
                if (shouldAnchorExplodeOnLanding(sw, state)) {
                    explodeLikeBadRespawn(sw, landPos); // anchor-style (power 5 + fire)
                    discard();
                    return;
                }

                // 💥 Bed: explode in Nether + End (never place, never drop there)
                if (shouldBedExplodeOnLanding(sw, state)) {
                    explodeLikeBadRespawn(sw, landPos); // bed-style (power 5 + fire)
                    discard();
                    return;
                }

                // 🛏️ Bed in overworld: NEVER place, ALWAYS drop as item
                if (isBed(state)) {
                    dropSingleItem(sw, landPos, new ItemStack(state.getBlock()));
                    discard();
                    return;
                }

                // 🔥 Landing replacement (fire etc.)
                if (landingReplacementState != null) {
                    placeLandingReplacement(sw, landPos, landingReplacementState, landingReplacementSearchDepth);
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

    private static void placeLandingReplacement(World world, BlockPos origin, BlockState placeState, int maxDown) {
        int bottomY = world.getBottomY();

        for (int i = 0; i <= maxDown; i++) {
            BlockPos p = origin.down(i);
            if (p.getY() < bottomY) break;

            if (!world.getFluidState(p).isEmpty()) continue;
            if (!world.getBlockState(p).isAir()) continue;

            if (placeState.canPlaceAt(world, p)) {
                world.setBlockState(p, placeState, 3);
                return;
            }
        }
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

        dropAsBroken(state, pos);
        return true;
    }

    private void dropAsBroken(BlockState state, BlockPos pos) {
        World world = getWorld();
        if (!(world instanceof ServerWorld sw)) {
            discard();
            return;
        }

        dropStoredBlockEntityContents(pos);

        // loot-table drops (no silk touch)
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
            world.setBlockState(pos, state, Block.NOTIFY_ALL | Block.REDRAW_ON_MAIN_THREAD);

            if (storedBlockEntityNbt != null && state.hasBlockEntity()) {
                BlockEntity be = world.getBlockEntity(pos);
                if (be != null) {
                    NbtCompound nbt = storedBlockEntityNbt.copy();
                    nbt.putInt("x", pos.getX());
                    nbt.putInt("y", pos.getY());
                    nbt.putInt("z", pos.getZ());

                    be.readNbt(nbt);
                    be.markDirty();
                    world.updateListeners(pos, state, state, Block.NOTIFY_ALL);
                }
            }

            discard();
            return true;
        }

        return false;
    }

    // -------------------------
    // Explosive landing rules
    // -------------------------

    private static boolean isTnt(BlockState state) {
        return state.getBlock() == Blocks.TNT;
    }

    private static boolean isBed(BlockState state) {
        return state.getBlock() instanceof BedBlock;
    }

    private static boolean isFullyChargedAnchor(BlockState state) {
        if (!(state.getBlock() instanceof RespawnAnchorBlock)) return false;
        return state.contains(RespawnAnchorBlock.CHARGES) && state.get(RespawnAnchorBlock.CHARGES) >= 4;
    }

    private static boolean shouldAnchorExplodeOnLanding(ServerWorld world, BlockState state) {
        // your rule: ONLY overworld + fully charged
        return isFullyChargedAnchor(state) && (world.getRegistryKey() == World.OVERWORLD || world.getRegistryKey() == World.END);
    }

    private static boolean shouldBedExplodeOnLanding(ServerWorld world, BlockState state) {
        // bed explodes in Nether + End only
        return isBed(state) && (world.getRegistryKey() == World.NETHER || world.getRegistryKey() == World.END);
    }

    private static void explodeAsPrimedTnt(ServerWorld world, BlockPos pos) {
        // vanilla TNT behavior, but instant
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
        // bed/anchor style: power 5 + fire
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

    // -------------------------
    // Loot-table pregen for containers
    // -------------------------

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

        // landing replacement persistence (optional)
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
    }

    public boolean collides() { return true; }

    @Override
    public boolean isAttackable() { return true; }
}
