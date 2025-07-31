package parzival.cataclysm.explosion;

import com.ibm.icu.text.MessagePattern;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class CataclysmExplosion {

    private static final Set<Entity> entitiesWithSmokeTrail = new HashSet<>();
    private static final double MAX_TRAVEL_DISTANCE = 150.0;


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
    }

    private static void spawnFlashParticle(World world, BlockPos targetPos) {
        if (!world.isClient) return;  // Add this guard

        world.addParticle(ParticleTypes.FLASH,
                targetPos.getX() + 0.5,
                targetPos.getY() + 0.5,
                targetPos.getZ() + 0.5,
                0.0,
                0.0,
                0.0);
    }


    private static void applyFallingBlocksPhysics(World world, BlockPos explosionCenter, List<BlockPos> affectedBlocks, Direction direction) {
        Random random = new Random();
        Vec3d explosionCenterVec = Vec3d.ofCenter(explosionCenter);
        Vec3d directionVector = getDirectionVector(direction);

        for (BlockPos pos : affectedBlocks) {
            BlockState blockState = world.getBlockState(pos);
            if (blockState.isAir()) continue;

            FallingBlockEntity fallingBlock = FallingBlockEntity.spawnFromBlock(world, pos, blockState);

            Vec3d blockPosVec = Vec3d.ofCenter(pos);
            Vec3d adjustedDirection = blockPosVec.subtract(explosionCenterVec).normalize().add(directionVector).normalize();

            double distance = Math.min(explosionCenterVec.distanceTo(blockPosVec), MAX_TRAVEL_DISTANCE);

            double velocityX = adjustedDirection.x * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;
            double velocityY = adjustedDirection.y * (distance / 10.0) + random.nextDouble();
            double velocityZ = adjustedDirection.z * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;

            fallingBlock.setVelocity(velocityX, velocityY, velocityZ);
            fallingBlock.setHurtEntities(6, 6);
            fallingBlock.setNoGravity(false);

            world.spawnEntity(fallingBlock);
            addEntityToSmokeTrail(fallingBlock, blockState);
        }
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
        if (!world.isClient) return;

        synchronized (entitiesWithSmokeTrail) {
            Set<Entity> toRemove = new HashSet<>();
            for (Entity entity : new HashSet<>(entitiesWithSmokeTrail)) {
                if (!entity.isAlive() || entity.isOnGround() || entity.getVelocity().lengthSquared() < 0.1) {
                    toRemove.add(entity);
                } else {
                    Vec3d pos = entity.getPos();
                    ParticleEffect particle = getEntitySpecificParticle(entity);
                    world.addParticle(particle, pos.x, pos.y, pos.z, 0.0, 0.0, 0.0);
                }
            }
            entitiesWithSmokeTrail.removeAll(toRemove);
        }
    }


    private static ParticleEffect getEntitySpecificParticle(Entity entity) {
        if (entity.getCustomName() != null) {
            String name = entity.getCustomName().getString();
            if (name.equals("Lava")) return ParticleTypes.DRIPPING_LAVA;
            if (name.equals("Water")) return ParticleTypes.DRIPPING_WATER;
            if (name.equals("Powder Snow")) return ParticleTypes.ITEM_SNOWBALL;
            if (name.equals("Honey Block")) return ParticleTypes.DRIPPING_HONEY;
        }
        return ParticleTypes.CAMPFIRE_COSY_SMOKE;
    }

    private static void applyEntityPhysics(World world, BlockPos explosionCenter, int radius, Direction direction) {
        Random random = new Random();
        Vec3d explosionCenterVec = Vec3d.ofCenter(explosionCenter);
        Vec3d directionVector = getDirectionVector(direction);

        Box affectedArea = new Box(
                Vec3d.ofCenter(explosionCenter).subtract(radius, radius, radius),
                Vec3d.ofCenter(explosionCenter).add(radius, radius, radius)
        );

        List<Entity> nearbyEntities = world.getEntitiesByClass(Entity.class, affectedArea, entity -> !(entity instanceof FallingBlockEntity));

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

        List<FallingBlockEntity> fallingBlockEntities = world.getEntitiesByClass(FallingBlockEntity.class, affectedArea, entity -> true);

        for (FallingBlockEntity fallingBlock : fallingBlockEntities) {
            Vec3d entityPos = fallingBlock.getPos();
            Vec3d adjustedDirection = entityPos.subtract(explosionCenterVec).normalize().add(directionVector).normalize();

            double distance = Math.min(explosionCenterVec.distanceTo(entityPos), MAX_TRAVEL_DISTANCE);
            double velocityX = adjustedDirection.x * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;
            double velocityY = directionVector.y * (distance / 10.0) + random.nextDouble();
            double velocityZ = adjustedDirection.z * (distance / 10.0) + (random.nextDouble() - 0.5) * 0.5;

            Vec3d velocity = new Vec3d(velocityX, velocityY, velocityZ);
            fallingBlock.setVelocity(velocity);
            fallingBlock.velocityModified = true;
            world.addParticle(ParticleTypes.EXPLOSION, fallingBlock.getX(), fallingBlock.getY(), fallingBlock.getZ(), 0, 0, 0);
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
