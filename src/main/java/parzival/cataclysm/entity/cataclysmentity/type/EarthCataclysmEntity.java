package parzival.cataclysm.entity.cataclysmentity.type;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.world.World;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

public class EarthCataclysmEntity extends CataclysmEntity {

    public EarthCataclysmEntity(EntityType<? extends CataclysmEntity> type, World world, BlockState defaultState) {
        super(type, world, defaultState);
    }
}
