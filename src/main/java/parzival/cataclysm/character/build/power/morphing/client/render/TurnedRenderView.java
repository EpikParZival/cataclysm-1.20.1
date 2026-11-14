package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;
import org.jetbrains.annotations.Nullable;

/**
 * The world as a turned block form sees it, for lighting it.
 *
 * <p>A block model is lit by asking the world about each of its sides: how bright it is to the
 * north, what stands to the north that might shade a corner, how much a north face is shaded. A
 * form drawn turned a quarter still asks about its own north, which is now somebody else's east, so
 * it was lit from the wrong side — a face turned to open air came out black because it read the
 * light inside the solid block behind it. This view turns every question the same way the form is
 * turned, about the block it stands in, so each face is lit from where it actually points.</p>
 *
 * <p>Quarter turns only: a form turning smoothly is lit as the nearest quarter, which is close enough
 * for light, and exact once it is set down, where it is never turned.</p>
 */
final class TurnedRenderView implements BlockRenderView {

    private final BlockRenderView world;
    private final BlockPos origin;
    private final int quarter;

    TurnedRenderView(BlockRenderView world, BlockPos origin, int quarter) {
        this.world = world;
        this.origin = origin;
        this.quarter = Math.floorMod(quarter, 4);
    }

    /** Where a position the model asks about really is: turned about the form's block, as the form is. */
    private BlockPos turned(BlockPos pos) {
        int dx = pos.getX() - origin.getX();
        int dz = pos.getZ() - origin.getZ();
        int x;
        int z;
        switch (quarter) {
            case 1 -> { x = dz; z = -dx; }
            case 2 -> { x = -dx; z = -dz; }
            case 3 -> { x = -dz; z = dx; }
            default -> { x = dx; z = dz; }
        }
        return new BlockPos(origin.getX() + x, pos.getY(), origin.getZ() + z);
    }

    private Direction turned(Direction direction) {
        if (direction.getAxis().isVertical()) return direction;
        int dx = direction.getOffsetX();
        int dz = direction.getOffsetZ();
        return switch (quarter) {
            case 1 -> Direction.fromVector(dz, 0, -dx);
            case 2 -> direction.getOpposite();
            case 3 -> Direction.fromVector(-dz, 0, dx);
            default -> direction;
        };
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return world.getBlockEntity(turned(pos));
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return world.getBlockState(turned(pos));
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return world.getFluidState(turned(pos));
    }

    @Override
    public float getBrightness(Direction direction, boolean shaded) {
        return world.getBrightness(turned(direction), shaded);
    }

    @Override
    public LightingProvider getLightingProvider() {
        return world.getLightingProvider();
    }

    @Override
    public int getLightLevel(LightType type, BlockPos pos) {
        return world.getLightLevel(type, turned(pos));
    }

    @Override
    public int getBaseLightLevel(BlockPos pos, int ambientDarkness) {
        return world.getBaseLightLevel(turned(pos), ambientDarkness);
    }

    @Override
    public boolean isSkyVisible(BlockPos pos) {
        return world.isSkyVisible(turned(pos));
    }

    @Override
    public int getColor(BlockPos pos, ColorResolver colorResolver) {
        return world.getColor(turned(pos), colorResolver);
    }

    @Override
    public int getHeight() {
        return world.getHeight();
    }

    @Override
    public int getBottomY() {
        return world.getBottomY();
    }
}
