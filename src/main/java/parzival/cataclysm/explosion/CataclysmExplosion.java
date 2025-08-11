package parzival.cataclysm.explosion;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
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
import team.lodestar.lodestone.handlers.ScreenshakeHandler;
import team.lodestar.lodestone.systems.screenshake.ScreenshakeInstance;

import java.util.*;
import java.util.stream.Collectors;

public class CataclysmExplosion {

    private static final Set<Entity> entitiesWithSmokeTrail = new HashSet<>();
    private static final double MAX_TRAVEL_DISTANCE = 150.0;

    private static final Map<FallingSpinningBlockEntity, BlockPos> spinningBlockTargets = new HashMap<>();

    public static void explode(World world, BlockPos targetPos, Direction direction) {
        int explosionSize = 9;
        List<BlockPos> affectedBlocks = getAffectedBlocks(world, targetPos, explosionSize);

        applyFallingBlocksPhysics(world, targetPos, affectedBlocks, direction);
        applyEntityPhysics(world, targetPos, explosionSize, direction);
        applyFallingBlocksEntityPhysics(world, targetPos, explosionSize, direction);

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
                1.0,
                1.0,
                1.0);
    }

    private static void applyFallingBlocksPhysics(World world, BlockPos explosionCenter, List<BlockPos> affectedBlocks, Direction direction) {
        Random random = new Random();
        Vec3d explosionCenterVec = Vec3d.ofCenter(explosionCenter);
        Vec3d directionVector = getDirectionVector(direction);

        for (BlockPos pos : affectedBlocks) {
            BlockState blockState = world.getBlockState(pos);
            if (blockState.isAir()) continue;

            FallingSpinningBlockEntity spinningBlock = FallingSpinningBlockEntity.spawn(
                    CataclysmEntities.FALLING_SPINNING_BLOCK,
                    world,
                    pos,
                    blockState
            );

            if (spinningBlock == null) continue;

            Vec3d blockPosVec = Vec3d.ofCenter(pos);
            Vec3d adjustedDirection = blockPosVec.subtract(explosionCenterVec).normalize().add(directionVector).normalize();

            double distance = Math.min(explosionCenterVec.distanceTo(blockPosVec), MAX_TRAVEL_DISTANCE);

            double velocityX = adjustedDirection.x * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;
            double velocityY = adjustedDirection.y * (distance / 10.0) + random.nextDouble();
            double velocityZ = adjustedDirection.z * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;

            spinningBlock.setVelocity(velocityX, velocityY, velocityZ);
            spinningBlock.velocityModified = true;
            spinningBlock.setNoGravity(true);

            BlockPos landingSpot = findNearestLandingSpot(world, pos);
            if (landingSpot != null) {
                spinningBlockTargets.put(spinningBlock, landingSpot);
            }

            world.spawnEntity(spinningBlock);
            addEntityToSmokeTrail(spinningBlock, blockState);
        }
    }

    private static BlockPos findNearestLandingSpot(World world, BlockPos origin) {
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        double closestDistance = Double.MAX_VALUE;
        BlockPos closestSpot = null;

        for (BlockPos candidate : BlockPos.iterate(
                origin.add(-3, -3, -3),
                origin.add(3, 3, 3))) {
            mutable.set(candidate);
            BlockPos below = candidate.down();

            if (!world.isAir(candidate)) continue;
            if (world.isAir(below) || !world.getBlockState(below).isSolidBlock(world, below)) continue;

            double distance = candidate.getSquaredDistance(origin);
            if (distance < closestDistance) {
                closestDistance = distance;
                closestSpot = candidate.toImmutable();
            }
        }
        return closestSpot;
    }

    private static void addEntityToSmokeTrail(Entity entity, BlockState blockState) {
        synchronized (entitiesWithSmokeTrail) {
            entitiesWithSmokeTrail.add(entity);
            if (blockState.getBlock() != null) {
                entity.setCustomName(blockState.getBlock().getName());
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
                    ((ServerWorld) world).spawnParticles(
                            particle,
                            pos.x, pos.y, pos.z,
                            3, 0.1, 0.1, 0.1,
                            0.0
                    );
                } else {
                    world.addParticle(particle, pos.x, pos.y, pos.z, 0, 0, 0);
                }

                if (entity instanceof FallingSpinningBlockEntity spinningBlock) {
                    BlockPos target = spinningBlockTargets.get(spinningBlock);
                    if (target != null && spinningBlock.isOnGround()) {
                        Vec3d targetCenter = Vec3d.ofCenter(target);
                        Vec3d direction = targetCenter.subtract(pos).normalize().multiply(0.2);
                        spinningBlock.setVelocity(direction);
                        spinningBlock.velocityModified = true;

                        if (pos.distanceTo(targetCenter) < 0.3) {
                            spinningBlock.discard();
                            world.setBlockState(target, spinningBlock.getBlockStateAtPos(), 3);
                            spinningBlockTargets.remove(spinningBlock);
                            toRemove.add(spinningBlock);
                        }
                    }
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
            switch (name) {
                case "Lava" -> {
                    return ParticleTypes.DRIPPING_LAVA;
                }
                case "Water" -> {
                    return ParticleTypes.DRIPPING_WATER;
                }
                case "Powder Snow" -> {
                    return ParticleTypes.SNOWFLAKE;
                }
                case "Honey Block" -> {
                    return ParticleTypes.DRIPPING_HONEY;
                }
            }
        }
        return ParticleTypes.CAMPFIRE_SIGNAL_SMOKE;
    }

    private static void applyEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Random random = new Random();
        Vec3d explosionCenterVec = Vec3d.ofCenter(explosionCenter);
        Vec3d directionVector = getDirectionVector(direction);

        Box affectedArea = new Box(
                Vec3d.ofCenter(explosionCenter).subtract(radius, radius, radius),
                Vec3d.ofCenter(explosionCenter).add(radius, radius, radius)
        );

        List<Entity> nearbyEntities = world.getEntitiesByClass(Entity.class, affectedArea, entity -> !(entity instanceof FallingSpinningBlockEntity));

        for (Entity entity : nearbyEntities) {
            Vec3d entityPos = entity.getPos();
            Vec3d adjustedDirection = entityPos.subtract(explosionCenterVec).normalize().add(directionVector).normalize();

            double distance = Math.min(explosionCenterVec.distanceTo(entityPos), MAX_TRAVEL_DISTANCE);
            double velocityX = adjustedDirection.x * (distance / 8.0) + (random.nextDouble() - 0.5) * 0.5;
            double velocityY = directionVector.y * (distance / 10.0) + 1.5 + random.nextDouble();
            double velocityZ = adjustedDirection.z * (distance / 8.0) + (random.nextDouble() - 0.5) * 0.5;

            Vec3d velocity = new Vec3d(velocityX, velocityY, velocityZ);
            entity.setVelocity(velocity);
            entity.damage(world.getDamageSources().explosion(null), (float) Math.max(20, radius - distance * 3));
            entity.velocityModified = true;
            world.addParticle(ParticleTypes.EXPLOSION, entity.getX(), entity.getY(), entity.getZ(), 0, 0, 0);
        }
    }

    private static void applyFallingBlocksEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Random random = new Random();
        Vec3d explosionCenterVec = Vec3d.ofCenter(explosionCenter);
        Vec3d directionVector = getDirectionVector(direction);

        Box affectedArea = new Box(
                Vec3d.ofCenter(explosionCenter).subtract(radius, radius, radius),
                Vec3d.ofCenter(explosionCenter).add(radius, radius, radius)
        );

        List<FallingSpinningBlockEntity> fallingBlocks = world.getEntitiesByClass(FallingSpinningBlockEntity.class, affectedArea, entity -> true);

        for (FallingSpinningBlockEntity spinningBlock : fallingBlocks) {
            Vec3d entityPos = spinningBlock.getPos();
            Vec3d adjustedDirection = entityPos.subtract(explosionCenterVec).normalize().add(directionVector).normalize();

            double distance = Math.min(explosionCenterVec.distanceTo(entityPos), MAX_TRAVEL_DISTANCE);
            double velocityX = adjustedDirection.x * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;
            double velocityY = directionVector.y * (distance / 10.0) + random.nextDouble();
            double velocityZ = adjustedDirection.z * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;

            Vec3d velocity = new Vec3d(velocityX, velocityY, velocityZ);
            spinningBlock.setVelocity(velocity);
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
}
