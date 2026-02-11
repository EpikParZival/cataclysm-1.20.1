package parzival.cataclysm.block.entity.cataclysmblockentity;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.util.math.BlockPos;

public class CataclysmBlockEntity extends BlockEntity {

    protected CataclysmBlockEntity(BlockEntityType<? extends CataclysmBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }
}
