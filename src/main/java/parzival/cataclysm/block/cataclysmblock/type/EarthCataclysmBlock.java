package parzival.cataclysm.block.cataclysmblock.type;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.block.cataclysmblock.CataclysmBlock;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

public class EarthCataclysmBlock extends CataclysmBlock {


    public EarthCataclysmBlock(Settings settings, EntityType<? extends CataclysmEntity> entityType, int powerTier, int chargeTicks) {
        super(settings, entityType, powerTier, chargeTicks);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }
}
