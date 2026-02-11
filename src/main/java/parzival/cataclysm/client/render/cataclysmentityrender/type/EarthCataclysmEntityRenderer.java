package parzival.cataclysm.client.render.cataclysmentityrender.type;

import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRendererFactory;
import parzival.cataclysm.client.render.cataclysmentityrender.CataclysmEntityRenderer;
import parzival.cataclysm.entity.cataclysmentity.type.EarthCataclysmEntity;

public class EarthCataclysmEntityRenderer extends CataclysmEntityRenderer<EarthCataclysmEntity> {
    public EarthCataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        BlockRenderManager blockRenderManager = ctx.getBlockRenderManager();
        this.shadowRadius = 0.0F;
    }
}
