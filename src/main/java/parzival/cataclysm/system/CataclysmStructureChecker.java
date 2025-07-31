package parzival.cataclysm.system;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class CataclysmStructureChecker {

    public static boolean isValidStructure(World world, BlockPos eggPos) {
        // Egg must sit directly on Crying Obsidian
        BlockPos baseCenter = eggPos.down();
        if (!isBlock(world, baseCenter, Blocks.CRYING_OBSIDIAN)) return false;

        // Check 4 pillars at corners, 2 blocks high
        return isPillar(world, eggPos.add(1, -1, 1)) &&
                isPillar(world, eggPos.add(-1, -1, 1)) &&
                isPillar(world, eggPos.add(1, -1, -1)) &&
                isPillar(world, eggPos.add(-1, -1, -1));
    }

    private static boolean isPillar(World world, BlockPos basePos) {
        return isBlock(world, basePos, Blocks.DEEPSLATE_BRICKS) &&
                isBlock(world, basePos.up(), Blocks.DEEPSLATE_BRICKS);
    }

    private static boolean isBlock(World world, BlockPos pos, Block block) {
        return world.getBlockState(pos).isOf(block);
    }
}
