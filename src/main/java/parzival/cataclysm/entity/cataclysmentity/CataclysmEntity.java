package parzival.cataclysm.entity.cataclysmentity;

import net.minecraft.block.*;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmSounds;

import java.util.*;

public class CataclysmEntity extends Entity {

    private static final TrackedData<Optional<BlockState>> DISPLAY_STATE =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.OPTIONAL_BLOCK_STATE);

    private static final TrackedData<Integer> POWER =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final TrackedData<Integer> BLAST_DIR =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final TrackedData<Integer> CHARGE_TICKS =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final TrackedData<Integer> CHARGE_AGE =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final int FIRE_LAND_SEARCH_DEPTH = 36;

    // ----------------------------
    // CHARGE SOUND TUNING
    // ----------------------------
    public static int CHARGE_SOUND_LENGTH_TICKS_AT_PITCH_1 = 240;

    public static float CHARGE_SOUND_VOLUME = 1.0f;
    public static float CHARGE_SOUND_MIN_PITCH = 0.25f;
    public static float CHARGE_SOUND_MAX_PITCH = 4.0f;
    public static SoundCategory CHARGE_SOUND_CATEGORY = SoundCategory.BLOCKS;

    private boolean playedChargeSound = false;

    private boolean initialized = false;

    private final List<BlockPos> queue = new ArrayList<>();
    private int queueIndex = 0;

    private final List<UUID> preparedFalling = new ArrayList<>();

    private final List<BlockPos> placedBarriers = new ArrayList<>();

    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world, BlockState defaultState) {
        super(type, world);
        setDisplayBlockState(defaultState);
        setPower(9);
        setBlastDirection(Direction.UP);
        setChargeTicks(240);
    }

    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world) {
        this(type, world, Blocks.AIR.getDefaultState());
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(DISPLAY_STATE, Optional.of(Blocks.AIR.getDefaultState()));
        this.dataTracker.startTracking(POWER, 9);
        this.dataTracker.startTracking(BLAST_DIR, Direction.UP.getId());
        this.dataTracker.startTracking(CHARGE_TICKS, 240);
        this.dataTracker.startTracking(CHARGE_AGE, 0);
    }

    public void setDisplayBlockState(BlockState state) {
        this.dataTracker.set(DISPLAY_STATE, Optional.ofNullable(state));
    }

    public BlockState getDisplayBlockState() {
        return this.dataTracker.get(DISPLAY_STATE).orElse(Blocks.AIR.getDefaultState());
    }

    public BlockState getBlockState() {
        return getDisplayBlockState();
    }

    public int getPower() {
        return this.dataTracker.get(POWER);
    }

    public void setPower(int power) {
        this.dataTracker.set(POWER, Math.max(1, power));
    }

    public void setBlastDirection(Direction dir) {
        this.dataTracker.set(BLAST_DIR, (dir == null ? Direction.UP : dir).getId());
    }

    public Direction getBlastDirection() {
        return Direction.byId(this.dataTracker.get(BLAST_DIR));
    }

    public int getChargeTicks() {
        return Math.max(1, this.dataTracker.get(CHARGE_TICKS));
    }

    public void setChargeTicks(int ticks) {
        this.dataTracker.set(CHARGE_TICKS, Math.max(1, ticks));
    }

    public int getChargeAge() {
        return Math.max(0, this.dataTracker.get(CHARGE_AGE));
    }

    public float getChargeProgress(float tickDelta) {
        float total = (float) getChargeTicks();
        float a = (float) getChargeAge() + tickDelta;
        return MathHelper.clamp(a / total, 0.0f, 1.0f);
    }

    // ----------------------------
    // CHARGE TREMOR (client uses this in renderer)
    // ----------------------------
    private static final double CHARGE_TREMOR_MAX_XZ = 0.14;
    private static final double CHARGE_TREMOR_MAX_Y  = 0.12;
    private static final double CHARGE_TREMOR_PROG_CURVE = 1.55;

    public Vec3d getChargingTremor(float tickDelta) {
        World w = getWorld();
        if (w == null) return Vec3d.ZERO;

        float prog = MathHelper.clamp(getChargeProgress(tickDelta), 0.0f, 1.0f);
        if (prog <= 0.001f) return Vec3d.ZERO;

        double t = w.getTime() + tickDelta;

        double progFactor = Math.pow(prog, CHARGE_TREMOR_PROG_CURVE);

        double power = MathHelper.clamp(getPower() / 9.0, 0.65, 1.85);
        double intensity = progFactor * power;

        int seed = getId() * 73428767;

        double p1 = (seed * 0.017) % (Math.PI * 2.0);
        double p2 = (seed * 0.031) % (Math.PI * 2.0);
        double p3 = (seed * 0.049) % (Math.PI * 2.0);

        double f1 = 1.25;
        double f2 = 1.75;
        double f3 = 2.35;

        double ampXZ = CHARGE_TREMOR_MAX_XZ * intensity;
        double ampY  = CHARGE_TREMOR_MAX_Y  * intensity;

        double ox = (Math.sin(t * f1 + p1) + Math.sin(t * (f1 * 0.52) + p2) * 0.55) * 0.5 * ampXZ;
        double oz = (Math.sin(t * f2 + p2) + Math.sin(t * (f2 * 0.47) + p3) * 0.55) * 0.5 * ampXZ;
        double oy = (Math.sin(t * f3 + p3) + Math.sin(t * (f3 * 0.41) + p1) * 0.35) * 0.5 * ampY;

        return new Vec3d(ox, oy, oz);
    }

    public int getFuse() {
        int left = getChargeTicks() - this.dataTracker.get(CHARGE_AGE);
        return Math.max(0, left);
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    @Override
    public void tick() {
        super.tick();

        setVelocity(Vec3d.ZERO);
        move(MovementType.SELF, Vec3d.ZERO);

        if (getWorld().isClient) {
            parzival.cataclysm.client.fx.CataclysmChargeVfx.tick(this);
            return;
        }

        if (!(getWorld() instanceof ServerWorld sw)) return;

        if (!initialized) {
            initQueue(sw);
        }

        if (!playedChargeSound) {
            playChargeSound(sw);
        }

        int total = getChargeTicks();
        int age = this.dataTracker.get(CHARGE_AGE);

        double progress = MathHelper.clamp((age + 1) / (double) total, 0.0, 1.0);
        double maxR = Math.max(1.0, (double) getPower());
        double currentR2 = (maxR * progress) * (maxR * progress);

        BlockPos center = getBlockPos();

        int convertedThisTick = 0;

        while (queueIndex < queue.size()) {
            BlockPos p = queue.get(queueIndex);
            double d2 = p.getSquaredDistance(center);

            if (d2 <= currentR2 + 1e-6) {
                convertOne(sw, p);
                queueIndex++;
                convertedThisTick++;
            } else {
                break;
            }
        }

        if (convertedThisTick == 0 && queueIndex < queue.size()) {
            convertOne(sw, queue.get(queueIndex++));
        }

        age++;
        this.dataTracker.set(CHARGE_AGE, age);

        if (age >= total) {
            while (queueIndex < queue.size()) {
                convertOne(sw, queue.get(queueIndex++));
            }

            clearPlacedBarriers(sw);

            CataclysmExplosion.launchChargedExplosion(
                    sw,
                    getBlockPos(),
                    getBlastDirection(),
                    getPower(),
                    new ArrayList<>(preparedFalling)
            );

            preparedFalling.clear();
            placedBarriers.clear();
            discard();
        }
    }

    private void playChargeSound(ServerWorld sw) {
        int remaining = Math.max(1, getFuse());

        float baseLen = Math.max(1, (float) CHARGE_SOUND_LENGTH_TICKS_AT_PITCH_1);
        float pitch = baseLen / (float) remaining;
        pitch = MathHelper.clamp(pitch, CHARGE_SOUND_MIN_PITCH, CHARGE_SOUND_MAX_PITCH);

        sw.playSoundFromEntity(
                null,
                this,
                CataclysmSounds.CATACLYSM_CHARGE,
                CHARGE_SOUND_CATEGORY,
                CHARGE_SOUND_VOLUME,
                pitch
        );

        playedChargeSound = true;
    }

    private void initQueue(ServerWorld world) {
        initialized = true;

        queue.clear();
        queueIndex = 0;
        preparedFalling.clear();
        placedBarriers.clear();

        int radius = MathHelper.clamp(getPower(), 1, 64);
        BlockPos center = getBlockPos();

        List<BlockPos> affected = CataclysmExplosion.getAffectedBlocks(world, center, radius);

        ArrayList<BlockPos> filtered = new ArrayList<>(affected.size());
        for (BlockPos p : affected) {
            BlockState s = world.getBlockState(p);
            if (s.isAir()) continue;

            if (isBedHead(s) || isDoorUpper(s)) continue;

            filtered.add(p);
        }

        filtered.sort(Comparator.comparingDouble((BlockPos p) -> p.getSquaredDistance(center))
                .thenComparingInt(BlockPos::getY)
                .thenComparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getZ));

        queue.addAll(filtered);
        this.dataTracker.set(CHARGE_AGE, 0);
    }

    private void convertOne(ServerWorld world, BlockPos pos) {
        BlockState originalState = world.getBlockState(pos);
        if (originalState.isAir()) return;
        if (originalState.isOf(Blocks.BARRIER)) return;

        if (isBedHead(originalState) || isDoorUpper(originalState)) {
            clearBlockNoDrops(world, pos);
            return;
        }

        boolean wasTorchLantern = isTorchOrLantern(originalState);
        BlockState launchState = originalState;
        BlockState landingReplacement = wasTorchLantern ? getFireReplacement(originalState) : null;

        FallingSpinningBlockEntity e = FallingSpinningBlockEntity.spawn(
                CataclysmEntities.FALLING_SPINNING_BLOCK, world, pos, launchState
        );

        if (e == null) {
            clearBlockNoDrops(world, pos);
            clearOtherHalfNoDrops(world, pos, originalState);
            return;
        }

        e.setLaunched(false);
        e.setVelocity(Vec3d.ZERO);
        e.velocityModified = true;

        if (wasTorchLantern && landingReplacement != null) {
            e.setLandingReplacement(landingReplacement, FIRE_LAND_SEARCH_DEPTH);
        }

        int currentAge = this.dataTracker.get(CHARGE_AGE);
        int total = getChargeTicks();
        long startTime = world.getTime() - currentAge;
        int radius = getPower();
        BlockPos center = getBlockPos();

        e.setChargeTremorData(center, radius, startTime, total, world.getRandom().nextInt());

        world.spawnEntity(e);
        preparedFalling.add(e.getUuid());

        if (shouldUseBarrierPlaceholder(world, pos, originalState)) {
            setBarrierNoDrops(world, pos);
            placedBarriers.add(pos.toImmutable());
        } else {
            clearBlockNoDrops(world, pos);
        }

        clearOtherHalfNoDrops(world, pos, originalState);
    }

    private static boolean shouldUseBarrierPlaceholder(ServerWorld world, BlockPos pos, BlockState state) {
        VoxelShape shape;
        try {
            shape = state.getCollisionShape(world, pos);
        } catch (Throwable t) {
            return true;
        }

        if (shape == null || shape.isEmpty()) return false;

        Box b = shape.getBoundingBox();
        double eps = 1.0e-3;

        return b.minX <= eps && b.minY <= eps && b.minZ <= eps &&
                b.maxX >= 1.0 - eps && b.maxY >= 1.0 - eps && b.maxZ >= 1.0 - eps;
    }

    private void clearPlacedBarriers(ServerWorld world) {
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
        BlockState air = Blocks.AIR.getDefaultState();

        for (BlockPos p : placedBarriers) {
            if (world.getBlockState(p).isOf(Blocks.BARRIER)) {
                world.setBlockState(p, air, flags);
            }
        }
    }

    private void clearOtherHalfNoDrops(ServerWorld world, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof BedBlock && state.contains(BedBlock.FACING) && state.contains(BedBlock.PART)) {
            Direction facing = state.get(BedBlock.FACING);
            BedPart part = state.get(BedBlock.PART);

            BlockPos other = (part == BedPart.FOOT)
                    ? pos.offset(facing)
                    : pos.offset(facing.getOpposite());

            clearBlockNoDrops(world, other);
        }

        if (state.getBlock() instanceof DoorBlock && state.contains(DoorBlock.HALF)) {
            DoubleBlockHalf half = state.get(DoorBlock.HALF);
            BlockPos other = (half == DoubleBlockHalf.LOWER) ? pos.up() : pos.down();
            clearBlockNoDrops(world, other);
        }
    }

    private void clearBlockNoDrops(ServerWorld world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        if (s.isAir()) return;

        if (s.hasBlockEntity()) {
            world.removeBlockEntity(pos);
        }

        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags);
    }

    private void setBarrierNoDrops(ServerWorld world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        if (s.isAir()) return;

        if (s.hasBlockEntity()) {
            world.removeBlockEntity(pos);
        }

        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
        world.setBlockState(pos, Blocks.BARRIER.getDefaultState(), flags);
    }

    private static boolean isBedHead(BlockState state) {
        return state.getBlock() instanceof BedBlock
                && state.contains(BedBlock.PART)
                && state.get(BedBlock.PART) == BedPart.HEAD;
    }

    private static boolean isDoorUpper(BlockState state) {
        return state.getBlock() instanceof DoorBlock
                && state.contains(DoorBlock.HALF)
                && state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    private static boolean isTorchOrLantern(BlockState state) {
        return state.getBlock() instanceof TorchBlock
                || state.getBlock() instanceof WallTorchBlock
                || state.getBlock() instanceof LanternBlock;
    }

    private static BlockState getFireReplacement(BlockState state) {
        if (state.getBlock() == Blocks.SOUL_TORCH
                || state.getBlock() == Blocks.SOUL_WALL_TORCH
                || state.getBlock() == Blocks.SOUL_LANTERN) {
            return Blocks.SOUL_FIRE.getDefaultState();
        }
        return Blocks.FIRE.getDefaultState();
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Power", getPower());
        nbt.putByte("BlastDir", (byte) getBlastDirection().getId());
        nbt.putInt("ChargeTicks", getChargeTicks());
        nbt.putInt("ChargeAge", this.dataTracker.get(CHARGE_AGE));
        nbt.putBoolean("Initialized", initialized);
        nbt.putInt("QueueIndex", queueIndex);

        nbt.putBoolean("PlayedChargeSound", playedChargeSound);

        BlockState state = getDisplayBlockState();
        if (state != null) {
            nbt.put("DisplayState", NbtHelper.fromBlockState(state));
        }

        NbtList q = new NbtList();
        for (BlockPos p : queue) {
            NbtCompound t = new NbtCompound();
            t.putLong("P", p.asLong());
            q.add(t);
        }
        nbt.put("Queue", q);

        NbtList ids = new NbtList();
        for (UUID id : preparedFalling) {
            NbtCompound t = new NbtCompound();
            t.putUuid("U", id);
            ids.add(t);
        }
        nbt.put("Prepared", ids);

        NbtList barriers = new NbtList();
        for (BlockPos p : placedBarriers) {
            NbtCompound t = new NbtCompound();
            t.putLong("P", p.asLong());
            barriers.add(t);
        }
        nbt.put("Barriers", barriers);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("Power")) setPower(nbt.getInt("Power"));

        if (nbt.contains("BlastDir", 1)) {
            setBlastDirection(Direction.byId(nbt.getByte("BlastDir")));
        } else {
            setBlastDirection(Direction.UP);
        }

        if (nbt.contains("ChargeTicks")) setChargeTicks(nbt.getInt("ChargeTicks"));
        if (nbt.contains("ChargeAge")) this.dataTracker.set(CHARGE_AGE, nbt.getInt("ChargeAge"));

        initialized = nbt.getBoolean("Initialized");
        queueIndex = nbt.getInt("QueueIndex");

        playedChargeSound = nbt.getBoolean("PlayedChargeSound");

        if (nbt.contains("DisplayState")) {
            BlockState state = NbtHelper.toBlockState(
                    getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                    nbt.getCompound("DisplayState")
            );
            setDisplayBlockState(state);
        }

        queue.clear();
        if (nbt.contains("Queue")) {
            NbtList q = nbt.getList("Queue", 10);
            for (int i = 0; i < q.size(); i++) {
                NbtCompound t = q.getCompound(i);
                if (t.contains("P")) queue.add(BlockPos.fromLong(t.getLong("P")));
            }
        }

        preparedFalling.clear();
        if (nbt.contains("Prepared")) {
            NbtList ids = nbt.getList("Prepared", 10);
            for (int i = 0; i < ids.size(); i++) {
                NbtCompound t = ids.getCompound(i);
                if (t.containsUuid("U")) preparedFalling.add(t.getUuid("U"));
            }
        }

        placedBarriers.clear();
        if (nbt.contains("Barriers")) {
            NbtList b = nbt.getList("Barriers", 10);
            for (int i = 0; i < b.size(); i++) {
                NbtCompound t = b.getCompound(i);
                if (t.contains("P")) placedBarriers.add(BlockPos.fromLong(t.getLong("P")));
            }
        }
    }
}
