/* package parzival.cataclysm.client.render;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.Identifier;
import parzival.cataclysm.entity.CataclysmEntity;
import parzival.cataclysm.entity.DefaultCataclysmEntity;
import parzival.cataclysm.entity.EarthCataclysmEntity;

public abstract class CataclysmEntityRenderer<D extends CataclysmEntity> extends EntityRenderer<CataclysmEntity> {

    private final BlockRenderManager blockRenderManager;

    public CataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.blockRenderManager = ctx.getBlockRenderManager();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(CataclysmEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();
        matrices.translate(0.0F, 0.5F, 0.0F);

        float fuse = entity.getFuse() - tickDelta + 1.0F;
        if (fuse < 10.0F) {
            float scale = 1.0F - fuse / 10.0F;
            scale = MathHelper.clamp(scale, 0.0F, 1.0F);
            scale *= scale;
            scale *= scale;
            float finalScale = 1.0F + scale * 0.3F;
            matrices.scale(finalScale, finalScale, finalScale);
        }

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90.0F));
        matrices.translate(-0.5F, -0.5F, 0.5F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));

        BlockState state = entity.getBlockState();
        blockRenderManager.renderBlockAsEntity(state, matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV);

        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(CataclysmEntity entity) {
        return null; // Block texture used by renderBlockAsEntity
    }

    public abstract Identifier getTexture(DefaultCataclysmEntity entity);

    public abstract Identifier getTexture(EarthCataclysmEntity entity);
} */