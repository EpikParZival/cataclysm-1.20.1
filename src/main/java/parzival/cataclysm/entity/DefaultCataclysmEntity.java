package parzival.cataclysm.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.world.World;

public class DefaultCataclysmEntity extends CataclysmEntity {

    public DefaultCataclysmEntity(EntityType<? extends CataclysmEntity> type, World world) {
        super(type, world);
    }
}
