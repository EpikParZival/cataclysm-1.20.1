package parzival.cataclysm.client.render.cataclysmentityrender;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

@Environment(EnvType.CLIENT)
public class CataclysmEntityRenderer<T extends CataclysmEntity> extends EntityRenderer<T> {

    private final BlockRenderManager blockRenderManager;

    public CataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.blockRenderManager = ctx.getBlockRenderManager();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(T entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {

        matrices.push();

        // Center like a block entity
        matrices.translate(0.0F, 0.5F, 0.0F);

        // Fuse swell
        float fuse = entity.getFuse() - tickDelta + 1.0F;
        if (fuse < 10.0F) {
            float scale = 1.0F - fuse / 10.0F;
            scale = MathHelper.clamp(scale, 0.0F, 1.0F);
            scale *= scale;
            scale *= scale;
            float finalScale = 1.0F + scale * 0.3F;
            matrices.scale(finalScale, finalScale, finalScale);
        }

        matrices.translate(-0.5F, -0.5F, -0.5F);

        BlockState state = getRenderState(entity);
        blockRenderManager.renderBlockAsEntity(state, matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV);

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
    }

    protected BlockState getRenderState(T entity) {
        return entity.getDisplayBlockState();
    }

    @Override
    public Identifier getTexture(T entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
