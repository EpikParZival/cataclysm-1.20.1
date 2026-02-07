package parzival.cataclysm.entity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import parzival.cataclysm.explosion.EarthCataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;

public class EarthCataclysmEntity extends CataclysmEntity {
    private int fuse = 200;

    public EarthCataclysmEntity(EntityType<EarthCataclysmEntity> entityType, World world) {
        super(entityType, world, CataclysmBlocks.EARTH_CATACLYSM_BLOCK.getDefaultState());
    }
}
