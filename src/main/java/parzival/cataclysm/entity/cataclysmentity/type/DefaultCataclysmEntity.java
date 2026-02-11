package parzival.cataclysm.entity.cataclysmentity.type;

import net.minecraft.entity.EntityType;
import net.minecraft.world.World;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

public class DefaultCataclysmEntity extends CataclysmEntity {

    public DefaultCataclysmEntity(EntityType<? extends CataclysmEntity> type, World world) {
        super(type, world);
    }
}
