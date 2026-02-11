package parzival.cataclysm.explosion.cataclysmexplosion.type;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PlantBlock;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import parzival.cataclysm.explosion.cataclysmexplosion.CataclysmExplosion;

import java.util.Random;

public class EarthCataclysmExplosion extends CataclysmExplosion {

    // horizontal directions without using MC Random helpers
    private static final Direction[] HORIZ = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    // tweakables
    private static final int SPIKE_COUNT_MIN = 14;
    private static final int SPIKE_COUNT_MAX = 26;

    private static final int SPIKE_HEIGHT_MIN = 3;
    private static final int SPIKE_HEIGHT_MAX = 10;

    private static final int SPIKE_RADIUS = 9;            // match your explosionSize
    private static final int FIND_GROUND_SCAN_UP = 10;     // start scanning from above center
    private static final int FIND_GROUND_SCAN_DOWN = 24;   // scan down to find ground

    public static void explode(World world, BlockPos targetPos, Direction direction) {
        // Do the normal explosion first (flying blocks, torch/lantern -> fire, etc.)
        CataclysmExplosion.explode(world, targetPos, direction);

        // Then add earth spikes
        if (!world.isClient) {
            spawnEarthSpikes(world, targetPos, SPIKE_RADIUS);
        }
    }

    private static void spawnEarthSpikes(World world, BlockPos center, int radius) {
        Random random = new Random();

        int spikeCount = SPIKE_COUNT_MIN + random.nextInt(SPIKE_COUNT_MAX - SPIKE_COUNT_MIN + 1);

        for (int i = 0; i < spikeCount; i++) {
            // random point in a circle
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(random.nextDouble()) * radius;

            int dx = (int) Math.round(Math.cos(angle) * dist);
            int dz = (int) Math.round(Math.sin(angle) * dist);

            BlockPos groundTop = findGroundTop(world, center.add(dx, 0, dz), center.getY() + FIND_GROUND_SCAN_UP, FIND_GROUND_SCAN_DOWN);
            if (groundTop == null) continue;

            int height = SPIKE_HEIGHT_MIN + random.nextInt(SPIKE_HEIGHT_MAX - SPIKE_HEIGHT_MIN + 1);

            buildSpike(world, groundTop, height, random);
        }

        world.playSound(
                null,
                center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                SoundEvents.BLOCK_GRAVEL_BREAK,
                SoundCategory.BLOCKS,
                2.5f,
                0.7f + random.nextFloat() * 0.3f
        );
    }

    /**
     * Finds a spot where:
     *  - ground block is solid
     *  - block above is replaceable (air/plant)
     * Returns the position ABOVE the ground block (spike base).
     */
    private static BlockPos findGroundTop(World world, BlockPos column, int startY, int maxDown) {
        int bottomY = world.getBottomY();
        int x = column.getX();
        int z = column.getZ();

        int y = Math.min(startY, world.getTopY() - 1);

        for (int step = 0; step <= maxDown; step++) {
            int yy = y - step;
            if (yy <= bottomY) break;

            BlockPos ground = new BlockPos(x, yy, z);
            BlockState groundState = world.getBlockState(ground);

            if (groundState.isAir()) continue;
            if (!groundState.isSolidBlock(world, ground)) continue;

            BlockPos above = ground.up();

            if (!world.getFluidState(above).isEmpty()) continue; // don't spike into fluids
            if (isReplaceableForSpike(world, above)) {
                return above;
            }
        }
        return null;
    }

    private static boolean isReplaceableForSpike(World world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        return s.isAir() || s.getBlock() instanceof PlantBlock;
    }

    private static void buildSpike(World world, BlockPos base, int height, Random random) {
        for (int i = 0; i < height; i++) {
            BlockPos p = base.up(i);

            // stop if we hit something non-replaceable
            if (!isReplaceableForSpike(world, p)) break;
            if (!world.getFluidState(p).isEmpty()) break;

            BlockState stateToPlace;

            // heavier base, dirtier body, simple tip
            if (i <= 1) {
                stateToPlace = random.nextFloat() < 0.6f
                        ? Blocks.STONE.getDefaultState()
                        : Blocks.COBBLESTONE.getDefaultState();
            } else if (i < height - 2) {
                stateToPlace = random.nextFloat() < 0.7f
                        ? Blocks.DIRT.getDefaultState()
                        : Blocks.COARSE_DIRT.getDefaultState();
            } else {
                stateToPlace = Blocks.DIRT.getDefaultState();
            }

            world.setBlockState(p, stateToPlace, 3);

            // little debris puff (server-side)
            if (world instanceof ServerWorld sw && random.nextFloat() < 0.35f) {
                sw.spawnParticles(
                        ParticleTypes.CLOUD,
                        p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                        2,
                        0.15, 0.15, 0.15,
                        0.01
                );
            }

            // roughness: tiny chance to add side chunks to make it spikey, not a boring pole
            if (i > 1 && random.nextFloat() < 0.25f) {
                Direction side = HORIZ[random.nextInt(HORIZ.length)];
                BlockPos sPos = p.offset(side);

                if (isReplaceableForSpike(world, sPos) && world.getFluidState(sPos).isEmpty()) {
                    world.setBlockState(sPos, Blocks.DIRT.getDefaultState(), 3);
                }
            }
        }
    }
}
