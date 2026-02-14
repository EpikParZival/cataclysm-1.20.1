package parzival.cataclysm.explosion.cataclysmexplosion;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.*;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmSounds;
import parzival.cataclysm.network.CataclysmScreenShakePacket;

import java.util.*;
import java.util.stream.Collectors;

public class CataclysmExplosion {

    private static final Set<Entity> entitiesWithSmokeTrail = new HashSet<>();
    private static final Map<UUID, ParticleEffect> smokeTrailParticles = new HashMap<>();

    private static final double MAX_TRAVEL_DISTANCE = 250.0;

    private static final int DEFAULT_EXPLOSION_SIZE = 9;

    private static final double BLOCK_SPEED_DIV = 10.0;
    private static final double ENTITY_SPEED_DIV = 8.0;

    private static final int HORIZONTAL_NOCLIP_TICKS = 10;

    private static final int FIRE_LAND_SEARCH_DEPTH = 36;

    private static final int LAUNCH_SPREAD_TICKS = 4;

    private static final int SMOKE_TRAIL_INTERVAL_TICKS = 3;

    private static final int YEET_DAMPENER_PERCENT = 45;

    private static final double CENTER_UP_BOOST_MAX = 1.3;

    private static final double CENTER_UP_BOOST_CURVE = 2.0;

    private static final Map<ServerWorld, List<LaunchSequence>> LAUNCH_SEQUENCES = new WeakHashMap<>();

    // 🔊 Explosion sound tuning
    private static final SoundCategory EXPLOSION_SOUND_CATEGORY = SoundCategory.BLOCKS;
    private static final float EXPLOSION_VOLUME_1 = 20.0F;
    private static final float EXPLOSION_VOLUME_2 = 20.0F;
    private static final float EXPLOSION_PITCH_1 = 1.0F;
    private static final float EXPLOSION_PITCH_2 = 1.0F;

    // ✅ Screenshake tuning
    public static int SCREEN_SHAKE_INTENSITY_PERCENT = 300; // 0..300

    static {
        ServerTickEvents.END_WORLD_TICK.register(CataclysmExplosion::tickLaunchSequences);
    }

    public static void explode(World world, BlockPos targetPos, Direction direction) {
        explode(world, targetPos, direction, DEFAULT_EXPLOSION_SIZE);
    }

    public static void explode(World world, BlockPos targetPos, Direction direction, int power) {
        int radius = MathHelper.clamp(power, 1, 64);

        List<BlockPos> affectedBlocks = getAffectedBlocks(world, targetPos, radius);

        applyFallingBlocksPhysics(world, targetPos, affectedBlocks, direction, radius);
        applyEntityPhysics(world, targetPos, radius, direction);
        applyFallingBlocksEntityPhysics(world, targetPos, radius, direction);

        clearAffectedBlocksNoDrops(world, affectedBlocks);

        playCustomExplosionSounds(world, Vec3d.ofCenter(targetPos));

        if (!world.isClient && world instanceof ServerWorld sw) {
            float shakeRadius = Math.max(32f, radius * 8f);

            float shakeStrength = MathHelper.clamp(0.9f + radius * 0.08f, 0.4f, 2.5f);
            shakeStrength = applyShakeIntensity(shakeStrength);

            int shakeDuration = 28 + radius;
            CataclysmScreenShakePacket.send(sw, targetPos, shakeRadius, shakeStrength, shakeDuration);
        }
    }

    public static void launchChargedExplosion(ServerWorld world,
                                              BlockPos targetPos,
                                              Direction direction,
                                              int power,
                                              Collection<UUID> preparedFallingEntities) {

        int radius = MathHelper.clamp(power, 1, 64);
        Vec3d center = Vec3d.ofCenter(targetPos);

        playCustomExplosionSounds(world, center);

        float shakeRadius = Math.max(40f, radius * 9f);

        float shakeStrength = MathHelper.clamp(1.1f + radius * 0.09f, 0.5f, 2.5f);
        shakeStrength = applyShakeIntensity(shakeStrength);

        int shakeDuration = 36 + radius;
        CataclysmScreenShakePacket.send(world, targetPos, shakeRadius, shakeStrength, shakeDuration);

        applyEntityPhysics(world, targetPos, radius, direction);

        List<UUID> ordered = (preparedFallingEntities instanceof List<UUID> l)
                ? new ArrayList<>(l)
                : new ArrayList<>(preparedFallingEntities);

        if (!ordered.isEmpty()) {
            enqueueLaunchSequence(world, new LaunchSequence(world, targetPos, direction, power, ordered));
        }
    }

    private static float applyShakeIntensity(float strength) {
        int pct = MathHelper.clamp(SCREEN_SHAKE_INTENSITY_PERCENT, 0, 300);
        return MathHelper.clamp(strength * (pct / 100.0f), 0.0f, 2.5f);
    }

    private static void playCustomExplosionSounds(World world, Vec3d center) {
        world.playSound(
                null,
                center.x, center.y, center.z,
                CataclysmSounds.CATACLYSM_EXPLOSION_1,
                EXPLOSION_SOUND_CATEGORY,
                EXPLOSION_VOLUME_1,
                EXPLOSION_PITCH_1
        );

        world.playSound(
                null,
                center.x, center.y, center.z,
                CataclysmSounds.CATACLYSM_EXPLOSION_2,
                EXPLOSION_SOUND_CATEGORY,
                EXPLOSION_VOLUME_2,
                EXPLOSION_PITCH_2
        );
    }

    private static void enqueueLaunchSequence(ServerWorld world, LaunchSequence seq) {
        List<LaunchSequence> list = LAUNCH_SEQUENCES.computeIfAbsent(world, w -> new ArrayList<>());
        list.add(seq);
    }

    private static void tickLaunchSequences(ServerWorld world) {
        List<LaunchSequence> list = LAUNCH_SEQUENCES.get(world);
        if (list == null || list.isEmpty()) return;

        for (Iterator<LaunchSequence> it = list.iterator(); it.hasNext(); ) {
            LaunchSequence seq = it.next();
            boolean done = seq.tick();
            if (done) it.remove();
        }

        if (list.isEmpty()) {
            LAUNCH_SEQUENCES.remove(world);
        }
    }

    private static final class LaunchSequence {
        private final ServerWorld world;
        private final Vec3d center;
        private final Direction direction;
        private final boolean horizontal;
        private final int radius;
        private final List<UUID> ids;
        private final Random random;

        private int age = 0;
        private int index = 0;

        private LaunchSequence(ServerWorld world, BlockPos centerPos, Direction direction, int power, List<UUID> ids) {
            this.world = world;
            this.center = Vec3d.ofCenter(centerPos);
            this.direction = direction;
            this.horizontal = direction.getAxis().isHorizontal();
            this.radius = MathHelper.clamp(power, 1, 64);
            this.ids = ids;
            this.random = world.getRandom();
        }

        private boolean tick() {
            if (world == null || world.isClient) return true;

            int totalTicks = Math.max(1, LAUNCH_SPREAD_TICKS);
            int remainingTicks = Math.max(1, totalTicks - age);
            int remaining = Math.max(0, ids.size() - index);

            if (remaining <= 0) return true;

            int perTick = Math.max(1, (int) Math.ceil((double) remaining / (double) remainingTicks));

            for (int i = 0; i < perTick && index < ids.size(); i++) {
                UUID id = ids.get(index++);
                launchOne(id);
            }

            age++;
            return index >= ids.size();
        }

        private void launchOne(UUID id) {
            Entity ent = world.getEntity(id);
            if (!(ent instanceof FallingSpinningBlockEntity blockEnt)) return;
            if (!blockEnt.isAlive()) return;

            clearBarrierIfPresent(world, blockEnt.getOriginPos());

            Vec3d target = blockEnt.getPos();
            double distance = Math.min(center.distanceTo(target), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, target, direction, distance, BLOCK_SPEED_DIV, random);

            vel = scaleVerticalByRadius(vel, radius, direction);
            vel = applyYeetDampener(vel);
            vel = applyCenterHeightBoost(vel, center, target, radius, direction);

            blockEnt.setVelocity(vel);
            blockEnt.velocityModified = true;

            if (horizontal) {
                blockEnt.setNoClipTicks(HORIZONTAL_NOCLIP_TICKS);
            }

            blockEnt.setSpinFactorX(world.random.nextFloat() * 20f - 10f);
            blockEnt.setSpinFactorY(world.random.nextFloat() * 20f - 10f);
            blockEnt.setSpinFactorZ(world.random.nextFloat() * 20f - 10f);

            double horizMag = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            float initYaw = (float) Math.toDegrees(Math.atan2(vel.x, vel.z));
            float initPitch = (float) -Math.toDegrees(Math.atan2(vel.y, horizMag));
            float initRoll = world.random.nextFloat() * 360f;
            blockEnt.setInitialRotation(initYaw, initPitch, initRoll);

            blockEnt.setLaunched(true);

            addEntityToSmokeTrail(blockEnt, blockEnt.getTrackedBlockState());
        }
    }

    private static void clearBarrierIfPresent(ServerWorld world, BlockPos pos) {
        if (world == null || pos == null) return;
        BlockState at = world.getBlockState(pos);
        if (!at.isOf(Blocks.BARRIER)) return;

        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags);
    }

    private static Vec3d applyYeetDampener(Vec3d vel) {
        int pct = MathHelper.clamp(YEET_DAMPENER_PERCENT, 1, 300);
        double m = pct / 100.0;
        return new Vec3d(vel.x, vel.y * m, vel.z);
    }

    private static double getHeightFactor(int radius) {
        double f = radius / 9.0;
        return MathHelper.clamp(f, 0.55, 1.85);
    }

    private static Vec3d scaleVerticalByRadius(Vec3d vel, int radius, Direction direction) {
        if (direction == Direction.DOWN) return vel;
        double factor = getHeightFactor(radius);
        return new Vec3d(vel.x, vel.y * factor, vel.z);
    }

    private static Vec3d applyCenterHeightBoost(Vec3d vel, Vec3d center, Vec3d target, int radius, Direction direction) {
        if (radius <= 0) return vel;
        if (direction == Direction.DOWN) return vel;

        double dx = target.x - center.x;
        double dz = target.z - center.z;

        double horizDist = Math.sqrt(dx * dx + dz * dz);
        double norm = MathHelper.clamp(horizDist / (double) radius, 0.0, 1.0);

        double t = 1.0 - norm;
        double factor = getHeightFactor(radius);

        double boost = Math.pow(t, CENTER_UP_BOOST_CURVE) * (CENTER_UP_BOOST_MAX * factor);

        return new Vec3d(vel.x, vel.y + boost, vel.z);
    }

    private static void applyFallingBlocksPhysics(World world, BlockPos explosionCenter, List<BlockPos> affectedBlocks, Direction direction, int radius) {
        Random random = world.getRandom();
        Vec3d center = Vec3d.ofCenter(explosionCenter);

        boolean horizontalBlast = direction.getAxis().isHorizontal();

        for (BlockPos pos : affectedBlocks) {
            BlockState originalState = world.getBlockState(pos);
            if (originalState.isAir()) continue;

            if (isBedHead(originalState) || isDoorUpper(originalState)) continue;

            boolean firePlacer = isFirePlacer(originalState);
            BlockState launchState = firePlacer ? getFireVisualReplacement(originalState) : originalState;

            FallingSpinningBlockEntity spinningBlock = FallingSpinningBlockEntity.spawn(
                    CataclysmEntities.FALLING_SPINNING_BLOCK, world, pos, launchState
            );
            if (spinningBlock == null) continue;

            if (horizontalBlast) spinningBlock.setNoClipTicks(HORIZONTAL_NOCLIP_TICKS);

            if (firePlacer) {
                spinningBlock.setLandingReplacement(Blocks.FIRE.getDefaultState(), FIRE_LAND_SEARCH_DEPTH);
            }

            Vec3d blockCenter = Vec3d.ofCenter(pos);
            double distance = Math.min(center.distanceTo(blockCenter), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, blockCenter, direction, distance, BLOCK_SPEED_DIV, random);

            vel = scaleVerticalByRadius(vel, radius, direction);
            vel = applyYeetDampener(vel);
            vel = applyCenterHeightBoost(vel, center, blockCenter, radius, direction);

            spinningBlock.setVelocity(vel);
            spinningBlock.velocityModified = true;

            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            float initYaw = (float) Math.toDegrees(Math.atan2(vel.x, vel.z));
            float initPitch = (float) -Math.toDegrees(Math.atan2(vel.y, horiz));
            float initRoll = random.nextFloat() * 360f;
            spinningBlock.setInitialRotation(initYaw, initPitch, initRoll);

            world.spawnEntity(spinningBlock);

            addEntityToSmokeTrail(spinningBlock, originalState);
        }
    }

    private static Vec3d computeLaunchVelocity(Vec3d explosionCenter, Vec3d target, Direction direction,
                                               double distance, double speedDiv, Random random) {

        boolean horizontal = direction.getAxis().isHorizontal();

        Vec3d radial = target.subtract(explosionCenter);
        Vec3d radialN = radial.lengthSquared() < 1e-8 ? Vec3d.ZERO : radial.normalize();

        Vec3d dirV = getDirectionVector(direction);
        Vec3d dirN = dirV.lengthSquared() < 1e-8 ? Vec3d.ZERO : dirV.normalize();

        double radialWeight = 1.0;
        double dirWeight = horizontal ? 1.65 : 1.25;

        Vec3d push = radialN.multiply(radialWeight).add(dirN.multiply(dirWeight));
        if (push.lengthSquared() < 1e-8) {
            push = dirN.lengthSquared() > 0 ? dirN : new Vec3d(0, 1, 0);
        } else {
            push = push.normalize();
        }

        if (horizontal) {
            push = new Vec3d(push.x, push.y * 0.35, push.z);
            if (push.lengthSquared() > 1e-8) push = push.normalize();
        }

        double scale = distance / speedDiv;
        if (horizontal) scale *= 1.60;

        double randXZ = horizontal ? 0.55 : 0.5;
        double vx = push.x * scale + (random.nextDouble() - 0.5) * randXZ;
        double vz = push.z * scale + (random.nextDouble() - 0.5) * randXZ;

        double randY;
        double biasY;

        if (direction == Direction.UP) {
            randY = (random.nextDouble() - 0.5) * 0.8;
            biasY = 0.75;
        } else if (direction == Direction.DOWN) {
            randY = (random.nextDouble() - 0.5) * 0.6;
            biasY = -0.85;
        } else {
            randY = (random.nextDouble() - 0.5) * 0.28;
            biasY = 0.28;
        }

        double vy = push.y * scale + randY + biasY;
        if (direction == Direction.DOWN) vy = -Math.abs(vy);

        return new Vec3d(vx, vy, vz);
    }

    private static void clearAffectedBlocksNoDrops(World world, List<BlockPos> affectedBlocks) {
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
        BlockState air = Blocks.AIR.getDefaultState();

        Set<BlockPos> toClear = new HashSet<>(affectedBlocks.size() * 2);

        for (BlockPos pos : affectedBlocks) {
            BlockState state = world.getBlockState(pos);
            if (state.isAir()) continue;

            toClear.add(pos.toImmutable());

            if (state.getBlock() instanceof BedBlock && state.contains(BedBlock.FACING) && state.contains(BedBlock.PART)) {
                Direction facing = state.get(BedBlock.FACING);
                BedPart part = state.get(BedBlock.PART);
                BlockPos other = (part == BedPart.FOOT) ? pos.offset(facing) : pos.offset(facing.getOpposite());
                toClear.add(other.toImmutable());
            }

            if (state.getBlock() instanceof DoorBlock && state.contains(DoorBlock.HALF)) {
                DoubleBlockHalf half = state.get(DoorBlock.HALF);
                BlockPos other = (half == DoubleBlockHalf.LOWER) ? pos.up() : pos.down();
                toClear.add(other.toImmutable());
            }
        }

        boolean server = !world.isClient;

        for (BlockPos p : toClear) {
            BlockState state = world.getBlockState(p);
            if (state.isAir()) continue;

            if (server && state.hasBlockEntity()) {
                world.removeBlockEntity(p);
            }

            world.setBlockState(p, air, flags);
        }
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

    private static void addEntityToSmokeTrail(Entity entity, BlockState state) {
        synchronized (entitiesWithSmokeTrail) {
            entitiesWithSmokeTrail.add(entity);
            smokeTrailParticles.put(entity.getUuid(), getParticleForState(state));
        }
    }

    public static void tickEntitySmokeTrail(World world) {
        boolean isServer = !world.isClient;

        int interval = Math.max(1, SMOKE_TRAIL_INTERVAL_TICKS);
        boolean spawnThisTick = (world.getTime() % interval) == 0;

        if (!spawnThisTick) return;

        List<Entity> snapshot;
        synchronized (entitiesWithSmokeTrail) {
            snapshot = new ArrayList<>(entitiesWithSmokeTrail);
        }

        for (Entity entity : snapshot) {
            if (entity == null || !entity.isAlive()) {
                synchronized (entitiesWithSmokeTrail) {
                    if (entity != null) smokeTrailParticles.remove(entity.getUuid());
                    entitiesWithSmokeTrail.remove(entity);
                }
                continue;
            }

            ParticleEffect particle = smokeTrailParticles.getOrDefault(entity.getUuid(), ParticleTypes.SMOKE);
            spawnSmokeTrailParticles(world, entity.getPos(), particle, isServer);
        }
    }

    private static void spawnSmokeTrailParticles(World world, Vec3d pos, ParticleEffect particle, boolean isServer) {
        double x = pos.x;
        double y = pos.y + 0.25;
        double z = pos.z;

        if (isServer && world instanceof ServerWorld sw) {
            sw.spawnParticles(particle, x, y, z, 2, 0.08, 0.08, 0.08, 0.01);
        } else {
            world.addParticle(particle, x, y, z, 0, 0.0, 0);
            world.addParticle(particle, x, y, z, 0, 0.0, 0);
        }
    }

    private static boolean isFirePlacer(BlockState state) {
        Block b = state.getBlock();
        return b instanceof TorchBlock
                || b instanceof WallTorchBlock
                || b instanceof LanternBlock;
    }

    private static BlockState getFireVisualReplacement(BlockState state) {
        Block b = state.getBlock();

        if (b == Blocks.SOUL_TORCH || b == Blocks.SOUL_WALL_TORCH || b == Blocks.SOUL_LANTERN) {
            return Blocks.SOUL_FIRE.getDefaultState();
        }

        return Blocks.FIRE.getDefaultState();
    }

    private static ParticleEffect getParticleForState(BlockState state) {
        Block b = state.getBlock();

        if (b == Blocks.FIRE) return ParticleTypes.FLAME;
        if (b == Blocks.SOUL_FIRE) return ParticleTypes.SOUL_FIRE_FLAME;

        if (b == Blocks.WATER) return ParticleTypes.SPLASH;
        if (b == Blocks.LAVA) return ParticleTypes.LAVA;

        if (b == Blocks.OAK_LEAVES || b == Blocks.BIRCH_LEAVES || b == Blocks.SPRUCE_LEAVES
                || b == Blocks.JUNGLE_LEAVES || b == Blocks.ACACIA_LEAVES || b == Blocks.DARK_OAK_LEAVES
                || b == Blocks.MANGROVE_LEAVES || b == Blocks.AZALEA_LEAVES || b == Blocks.FLOWERING_AZALEA_LEAVES) {
            return ParticleTypes.FALLING_SPORE_BLOSSOM;
        }

        if (b == Blocks.SAND || b == Blocks.RED_SAND) return ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
        if (b == Blocks.GRAVEL) return ParticleTypes.ASH;

        if (b == Blocks.NETHERRACK) return ParticleTypes.ASH;
        if (b == Blocks.SOUL_SAND || b == Blocks.SOUL_SOIL) return ParticleTypes.SOUL;
        if (b == Blocks.MAGMA_BLOCK) return ParticleTypes.FLAME;

        if (b == Blocks.HONEY_BLOCK) return ParticleTypes.DRIPPING_HONEY;

        if (b == Blocks.SLIME_BLOCK) return new DustParticleEffect(Vec3d.unpackRgb(0x63FF63).toVector3f(), 1.0f);

        return ParticleTypes.SMOKE;
    }

    private static void applyEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Vec3d center = Vec3d.ofCenter(explosionCenter);
        Random random = world.getRandom();

        double r2 = (double) radius * (double) radius;

        Box box = new Box(
                explosionCenter.getX() - radius, explosionCenter.getY() - radius, explosionCenter.getZ() - radius,
                explosionCenter.getX() + radius + 1, explosionCenter.getY() + radius + 1, explosionCenter.getZ() + radius + 1
        );

        List<Entity> entities = world.getOtherEntities(null, box, e -> e != null && e.isAlive());

        for (Entity entity : entities) {
            Vec3d entityPos = entity.getPos();
            double d2 = entityPos.squaredDistanceTo(center);
            if (d2 > r2) continue;

            double distance = Math.min(Math.sqrt(d2), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, entityPos, direction, distance, ENTITY_SPEED_DIV, random);

            vel = scaleVerticalByRadius(vel, radius, direction);
            vel = applyYeetDampener(vel);
            vel = applyCenterHeightBoost(vel, center, entityPos, radius, direction);

            entity.addVelocity(vel.x, vel.y, vel.z);
            entity.velocityModified = true;

            world.addParticle(ParticleTypes.EXPLOSION, entity.getX(), entity.getY(), entity.getZ(), 0, 0, 0);
        }
    }

    private static void applyFallingBlocksEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Vec3d center = Vec3d.ofCenter(explosionCenter);
        Random random = world.getRandom();

        double r2 = (double) radius * (double) radius;

        Box box = new Box(
                explosionCenter.getX() - radius, explosionCenter.getY() - radius, explosionCenter.getZ() - radius,
                explosionCenter.getX() + radius + 1, explosionCenter.getY() + radius + 1, explosionCenter.getZ() + radius + 1
        );

        List<FallingSpinningBlockEntity> entities = world.getEntitiesByClass(
                FallingSpinningBlockEntity.class,
                box,
                e -> e != null && e.isAlive()
        );

        for (FallingSpinningBlockEntity spinningBlock : entities) {
            Vec3d entityPos = spinningBlock.getPos();
            double d2 = entityPos.squaredDistanceTo(center);
            if (d2 > r2) continue;

            double distance = Math.min(Math.sqrt(d2), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, entityPos, direction, distance, BLOCK_SPEED_DIV, random);

            vel = scaleVerticalByRadius(vel, radius, direction);
            vel = applyYeetDampener(vel);
            vel = applyCenterHeightBoost(vel, center, entityPos, radius, direction);

            spinningBlock.addVelocity(vel.x, vel.y, vel.z);
            spinningBlock.velocityModified = true;

            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            float initYaw = (float) Math.toDegrees(Math.atan2(vel.x, vel.z));
            float initPitch = (float) -Math.toDegrees(Math.atan2(vel.y, horiz));
            float initRoll = random.nextFloat() * 360f;
            spinningBlock.setInitialRotation(initYaw, initPitch, initRoll);

            world.addParticle(ParticleTypes.EXPLOSION, spinningBlock.getX(), spinningBlock.getY(), spinningBlock.getZ(), 0, 0, 0);
        }
    }

    private static Vec3d getDirectionVector(Direction facing) {
        return new Vec3d(facing.getOffsetX(), facing.getOffsetY(), facing.getOffsetZ());
    }

    public static List<BlockPos> getAffectedBlocks(World world, BlockPos explosionCenter, int radius) {
        int r = MathHelper.clamp(radius, 1, 64);
        int r2 = r * r;

        return BlockPos.stream(
                        explosionCenter.add(-r, -r, -r),
                        explosionCenter.add(r, r, r)
                )
                .filter(pos -> pos.getSquaredDistance(explosionCenter.getX(), explosionCenter.getY(), explosionCenter.getZ()) <= r2)
                .map(BlockPos::toImmutable)
                .collect(Collectors.toList());
    }
}
