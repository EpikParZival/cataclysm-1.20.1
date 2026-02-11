package parzival.cataclysm.block.cataclysmblock.type;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.block.cataclysmblock.CataclysmBlock;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;
import parzival.cataclysm.block.entity.cataclysmblockentity.type.DefaultCataclysmBlockEntity;

public class DefaultCataclysmBlock extends CataclysmBlock {

    public DefaultCataclysmBlock(Settings settings,
                                 EntityType<? extends CataclysmEntity> entityType,
                                 int powerTier,
                                 int chargeTicks) {
        super(settings, entityType, powerTier, chargeTicks);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new DefaultCataclysmBlockEntity(pos, state);
    }
}
