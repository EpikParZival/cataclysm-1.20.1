package parzival.cataclysm.block.entity.cataclysmblockentity.type;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.block.entity.cataclysmblockentity.CataclysmBlockEntity;
import parzival.cataclysm.index.CataclysmBlockEntities;

public class DefaultCataclysmBlockEntity extends CataclysmBlockEntity {

    public DefaultCataclysmBlockEntity(BlockPos pos, BlockState state) {
        super(CataclysmBlockEntities.DEFAULT_CATACLYSM_BLOCK_ENTITY, pos, state);
    }
}
