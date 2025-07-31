package parzival.cataclysm.entity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.explosion.DefaultCataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;

public class DefaultCataclysmEntity extends CataclysmEntity {
    private int fuse = 120;

    // Constructor used by FabricEntityTypeBuilder::create — exact generic type here
    public DefaultCataclysmEntity(EntityType<DefaultCataclysmEntity> entityType, World world) {
        super(entityType, world, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState());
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
            // The explode method now takes just World and BlockPos, Direction per your fix
            DefaultCataclysmExplosion.explode(world, this.getBlockPos(), Direction.UP);
            this.discard();
        }
    }

    @Override
    public int getPower() {
        return 4; // Or dynamic based on tier later
    }

    public void setFuse(int fuse) {
        this.fuse = fuse;
    }

    public int getFuse() {
        return fuse;
    }
}
