package parzival.cataclysm.client.render.cataclysmentityrender.type;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.entity.EntityRendererFactory;
import parzival.cataclysm.block.cataclysmblock.CataclysmBlock;
import parzival.cataclysm.client.render.cataclysmentityrender.CataclysmEntityRenderer;
import parzival.cataclysm.entity.cataclysmentity.type.DefaultCataclysmEntity;

public class DefaultCataclysmEntityRenderer extends CataclysmEntityRenderer<DefaultCataclysmEntity> {

    public DefaultCataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    protected BlockState getRenderState(DefaultCataclysmEntity entity) {
        // Use the exact placed state (includes facing)
        BlockState s = entity.getDisplayBlockState();

        // Safety: don’t let triggered mess with model matching
        if (s.contains(CataclysmBlock.TRIGGERED)) {
            s = s.with(CataclysmBlock.TRIGGERED, false);
        }
        return s;
    }
}
