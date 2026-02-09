package parzival.cataclysm.block;

import net.minecraft.entity.EntityType;
import parzival.cataclysm.entity.CataclysmEntity;
import parzival.cataclysm.entity.EarthCataclysmEntity;

public class EarthCataclysmBlock extends CataclysmBlock {


    public EarthCataclysmBlock(Settings settings, EntityType<? extends CataclysmEntity> entityType, int powerTier, int chargeTicks) {
        super(settings, entityType, powerTier, chargeTicks);
    }
}
