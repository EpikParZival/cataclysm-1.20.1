package parzival.cataclysm.client.render.cataclysmblockentityrender.types;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import parzival.cataclysm.client.render.cataclysmblockentityrender.CataclysmBlockEntityRenderer;
import parzival.cataclysm.block.entity.cataclysmblockentity.type.DefaultCataclysmBlockEntity;

@Environment(EnvType.CLIENT)
public class DefaultCataclysmBlockEntityRenderer extends CataclysmBlockEntityRenderer<DefaultCataclysmBlockEntity> {

    public DefaultCataclysmBlockEntityRenderer(BlockEntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(DefaultCataclysmBlockEntity be, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                       int light, int overlay) {
        super.render(be, tickDelta, matrices, vertexConsumers, light, overlay);
    }
}
