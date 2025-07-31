package parzival.cataclysm.entity;

import ladysnake.blast.common.entity.StripminerEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.explosion.DefaultCataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;

public class EarthCataclysmEntity extends CataclysmEntity {
    private int fuse = 200;

    public EarthCataclysmEntity(EntityType<EarthCataclysmEntity> entityType, World world) {
        super(entityType, world, CataclysmBlocks.EARTH_CATACLYSM_BLOCK.getDefaultState());
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.getWorld().isClient) {
            if (fuse > 0) {
                fuse--;
            } else {
                explode();
            }
        }
    }

    @Override
    public void explode() {
        if (!this.getWorld().isClient) {
            Vec3d pos = this.getPos();
            World world = this.getWorld();

            // Directly call static explosion method with proper parameters:
            DefaultCataclysmExplosion.explode(world, this.getBlockPos(), Direction.UP);

            this.discard();
        }
    }


    @Override
    public int getPower() {
        return 4; // Customize as needed, or add tiers/themes later
    }
    private final BlockState blockState = CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState();

    public BlockState getBlockState() {
        return blockState;
    }

    public void setFuse(int fuse) {
        this.fuse = fuse;
    }

    public int getFuse() {
        return fuse;
    }
}
