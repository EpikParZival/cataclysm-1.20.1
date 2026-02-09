package parzival.cataclysm.block;

import net.minecraft.entity.EntityType;
import parzival.cataclysm.entity.CataclysmEntity;

public class DefaultCataclysmBlock extends CataclysmBlock {

    public DefaultCataclysmBlock(Settings settings,
                                 EntityType<? extends CataclysmEntity> entityType,
                                 int powerTier,
                                 int chargeTicks) {
        super(settings, entityType, powerTier, chargeTicks);
    }
}
