package parzival.cataclysm.block;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.entity.DefaultCataclysmEntity;

public class DefaultCataclysmBlock extends CataclysmBlock {

    private final EntityType<DefaultCataclysmEntity> entityType;

    public DefaultCataclysmBlock(Settings settings, EntityType<DefaultCataclysmEntity> entityType) {
        super(settings);
        this.entityType = entityType;
    }

    @Override
    protected void igniteServer(BlockState state, World world, BlockPos pos,
                                @Nullable PlayerEntity player, @Nullable Hand hand) {

        Direction dir = state.get(FACING);

        DefaultCataclysmEntity entity = entityType.create(world);
        if (entity == null) return;

        // ✅ render exactly like the placed block (but strip TRIGGERED)
        entity.setDisplayBlockState(state.with(TRIGGERED, false));

        // ✅ explosion shoots in the direction the block faces (now includes UP/DOWN)
        entity.setBlastDirection(dir);

        entity.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, dir.asRotation(), 0);

        world.spawnEntity(entity);
        world.removeBlock(pos, false);
    }
}
