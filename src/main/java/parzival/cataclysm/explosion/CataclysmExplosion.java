package parzival.cataclysm.explosion;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.block.WallTorchBlock;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.network.CataclysmNetworking;

import java.util.*;
import java.util.stream.Collectors;

public class CataclysmExplosion {

    private static final Set<Entity> entitiesWithSmokeTrail = new HashSet<>();
    private static final double MAX_TRAVEL_DISTANCE = 150.0;

    // Tweak these to taste
    private static final int EXPLOSION_SIZE = 9;
    private static final double BLOCK_SPEED_DIV = 10.0;
    private static final double ENTITY_SPEED_DIV = 8.0;

    public static void explode(World world, BlockPos targetPos, Direction direction) {
        List<BlockPos> affectedBlocks = getAffectedBlocks(world, targetPos, EXPLOSION_SIZE);

        // Spawn flying entities (INCLUDING torch/lantern -> fire entities)
        applyFallingBlocksPhysics(world, targetPos, affectedBlocks, direction);

        // Knock entities (mobs/players/items/etc)
        applyEntityPhysics(world, targetPos, EXPLOSION_SIZE, direction);

        // Re-push already-flying blocks near the blast
        applyFallingBlocksEntityPhysics(world, targetPos, EXPLOSION_SIZE, direction);

        // Clear all affected blocks AFTER spawning entities
        for (BlockPos pos : affectedBlocks) {
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
        }

        world.playSound(null,
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5,
                SoundEvents.ENTITY_GENERIC_EXPLODE,
                SoundCategory.BLOCKS,
                20.0F,
                0.5F);

        spawnFlashParticle(world, targetPos);

        int shakeDurationTicks = 20;
        if (!world.isClient && world instanceof ServerWorld serverWorld) {
            CataclysmNetworking.sendScreenShakePacketToPlayers(serverWorld, targetPos, shakeDurationTicks);
        }
    }

    private static void spawnFlashParticle(World world, BlockPos targetPos) {
        if (!world.isClient) return;

        world.addParticle(ParticleTypes.FLASH,
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5,
                1.0, 1.0, 1.0);
    }

    // -----------------------------------------
    // Falling block launch (directional)
    // -----------------------------------------

    private static void applyFallingBlocksPhysics(World world, BlockPos explosionCenter, List<BlockPos> affectedBlocks, Direction direction) {
        Random random = new Random();
        Vec3d center = Vec3d.ofCenter(explosionCenter);

        for (BlockPos pos : affectedBlocks) {
            BlockState originalState = world.getBlockState(pos);
            if (originalState.isAir()) continue;

            // ✅ Convert torches/lanterns into fire RIGHT NOW (so they never "drop as torches")
            BlockState launchState = isTorchOrLantern(originalState)
                    ? getFireReplacement(originalState)
                    : originalState;

            FallingSpinningBlockEntity spinningBlock = FallingSpinningBlockEntity.spawn(
                    CataclysmEntities.FALLING_SPINNING_BLOCK, world, pos, launchState
            );
            if (spinningBlock == null) continue;

            Vec3d blockCenter = Vec3d.ofCenter(pos);
            double distance = Math.min(center.distanceTo(blockCenter), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, blockCenter, direction, distance, BLOCK_SPEED_DIV, random);

            spinningBlock.setVelocity(vel);
            spinningBlock.velocityModified = true;

            // rotation seeded from velocity
            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            float initYaw = (float) Math.toDegrees(Math.atan2(vel.x, vel.z));
            float initPitch = (float) -Math.toDegrees(Math.atan2(vel.y, horiz));
            float initRoll = random.nextFloat() * 360f;
            spinningBlock.setInitialRotation(initYaw, initPitch, initRoll);

            world.spawnEntity(spinningBlock);
            addEntityToSmokeTrail(spinningBlock, launchState);
        }
    }

    /**
     * - symmetric randomness
     * - Y bias based on direction
     * - DOWN never becomes upward
     */
    private static Vec3d computeLaunchVelocity(Vec3d explosionCenter, Vec3d target, Direction direction,
                                               double distance, double speedDiv, Random random) {

        Vec3d radial = target.subtract(explosionCenter);
        Vec3d radialN = radial.lengthSquared() < 1e-8 ? Vec3d.ZERO : radial.normalize();

        Vec3d dirV = getDirectionVector(direction);
        Vec3d dirN = dirV.lengthSquared() < 1e-8 ? Vec3d.ZERO : dirV.normalize();

        double radialWeight = 1.0;
        double dirWeight = 1.25;

        Vec3d push = radialN.multiply(radialWeight).add(dirN.multiply(dirWeight));
        if (push.lengthSquared() < 1e-8) {
            push = dirN.lengthSquared() > 0 ? dirN : new Vec3d(0, 1, 0);
        } else {
            push = push.normalize();
        }

        double scale = distance / speedDiv;

        double randXZ = 0.5;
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
            randY = (random.nextDouble() - 0.5) * 0.35;
            biasY = 0.10;
        }

        double vy = push.y * scale + randY + biasY;

        if (direction == Direction.DOWN) {
            vy = -Math.abs(vy);
        }

        return new Vec3d(vx, vy, vz);
    }

    // -----------------------------------------
    // Smoke trail
    // -----------------------------------------

    private static void addEntityToSmokeTrail(Entity entity, BlockState state) {
        synchronized (entitiesWithSmokeTrail) {
            entitiesWithSmokeTrail.add(entity);
            if (state.getBlock() != null) {
                entity.setCustomName(state.getBlock().getName());
            }
        }
    }

    public static void tickEntitySmokeTrail(World world) {
        boolean isServer = !world.isClient;

        synchronized (entitiesWithSmokeTrail) {
            Set<Entity> toRemove = new HashSet<>();

            for (Entity entity : new HashSet<>(entitiesWithSmokeTrail)) {
                if (!entity.isAlive()) {
                    toRemove.add(entity);
                    continue;
                }

                Vec3d pos = entity.getPos();
                ParticleEffect particle = getEntitySpecificParticle(entity);

                if (isServer) {
                    ((ServerWorld) world).spawnParticles(particle, pos.x, pos.y, pos.z, 3, 0.1, 0.1, 0.1, 0.0);
                } else {
                    world.addParticle(particle, pos.x, pos.y, pos.z, 0, 0, 0);
                }

                if (entity.isOnGround() && entity.getVelocity().lengthSquared() < 0.001) {
                    toRemove.add(entity);
                }
            }

            entitiesWithSmokeTrail.removeAll(toRemove);
        }
    }

    private static ParticleEffect getEntitySpecificParticle(Entity entity) {
        if (entity.getCustomName() != null) {
            String name = entity.getCustomName().getString();
            return switch (name) {
                case "Lava" -> ParticleTypes.DRIPPING_LAVA;
                case "Water" -> ParticleTypes.DRIPPING_WATER;
                case "Powder Snow" -> ParticleTypes.SNOWFLAKE;
                case "Honey Block" -> ParticleTypes.DRIPPING_HONEY;
                default -> ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
            };
        }
        return ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
    }

    // -----------------------------------------
    // Entity knockback (directional)
    // -----------------------------------------

    private static void applyEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Random random = new Random();
        Vec3d center = Vec3d.ofCenter(explosionCenter);

        Box affectedArea = new Box(
                Vec3d.ofCenter(explosionCenter).subtract(radius, radius, radius),
                Vec3d.ofCenter(explosionCenter).add(radius, radius, radius)
        );

        List<Entity> nearbyEntities = world.getEntitiesByClass(Entity.class, affectedArea,
                e -> !(e instanceof FallingSpinningBlockEntity));

        for (Entity entity : nearbyEntities) {
            Vec3d entityPos = entity.getPos();
            double distance = Math.min(center.distanceTo(entityPos), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, entityPos, direction, distance, ENTITY_SPEED_DIV, random);
            vel = new Vec3d(vel.x * 0.9, vel.y, vel.z * 0.9);

            entity.setVelocity(vel);
            entity.damage(world.getDamageSources().explosion(null), (float) Math.max(20, radius - distance * 3));
            entity.velocityModified = true;
            world.addParticle(ParticleTypes.EXPLOSION, entity.getX(), entity.getY(), entity.getZ(), 0, 0, 0);
        }
    }

    private static void applyFallingBlocksEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Random random = new Random();
        Vec3d center = Vec3d.ofCenter(explosionCenter);

        Box affectedArea = new Box(
                Vec3d.ofCenter(explosionCenter).subtract(radius, radius, radius),
                Vec3d.ofCenter(explosionCenter).add(radius, radius, radius)
        );

        List<FallingSpinningBlockEntity> fallingBlocks =
                world.getEntitiesByClass(FallingSpinningBlockEntity.class, affectedArea, e -> true);

        for (FallingSpinningBlockEntity spinningBlock : fallingBlocks) {
            Vec3d entityPos = spinningBlock.getPos();
            double distance = Math.min(center.distanceTo(entityPos), MAX_TRAVEL_DISTANCE);

            Vec3d vel = computeLaunchVelocity(center, entityPos, direction, distance, BLOCK_SPEED_DIV, random);

            spinningBlock.setVelocity(vel);
            spinningBlock.velocityModified = true;
            world.addParticle(ParticleTypes.EXPLOSION, spinningBlock.getX(), spinningBlock.getY(), spinningBlock.getZ(), 0, 0, 0);
        }
    }

    private static Vec3d getDirectionVector(Direction facing) {
        return new Vec3d(facing.getOffsetX(), facing.getOffsetY(), facing.getOffsetZ());
    }

    private static List<BlockPos> getAffectedBlocks(World world, BlockPos explosionCenter, int radius) {
        double radiusSquared = radius * radius;
        return BlockPos.stream(
                        explosionCenter.add(-radius, -radius, -radius),
                        explosionCenter.add(radius, radius, radius)
                )
                .filter(pos -> !world.getBlockState(pos).isAir())
                .filter(pos -> pos.getSquaredDistance(explosionCenter.getX(), explosionCenter.getY(), explosionCenter.getZ()) <= radiusSquared)
                .map(BlockPos::toImmutable)
                .collect(Collectors.toList());
    }

    // -----------------------------------------
    // Torch/Lantern detection + fire mapping
    // -----------------------------------------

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
}
