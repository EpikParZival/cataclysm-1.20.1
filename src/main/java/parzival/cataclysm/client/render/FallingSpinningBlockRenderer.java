package parzival.cataclysm.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;

import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class FallingSpinningBlockRenderer extends EntityRenderer<FallingSpinningBlockEntity> {

    private final BlockRenderManager blockRenderManager;
    private final Map<BlockState, BakedModel> modelCache = new HashMap<>();

    public FallingSpinningBlockRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
        this.blockRenderManager = context.getBlockRenderManager();
    }

    private BakedModel getCachedModel(BlockState state) {
        return modelCache.computeIfAbsent(state, blockRenderManager::getModel);
    }

    @Override
    public void render(FallingSpinningBlockEntity entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {

        BlockState state = entity.getTrackedBlockState();
        if (state.getRenderType() != BlockRenderType.MODEL) return;

        matrices.push();

        matrices.translate(0.0F, 0.5F, 0.0F);

        float yaw = entity.prevYaw + (entity.getYaw() - entity.prevYaw) * tickDelta;
        float pitch = entity.prevPitch + (entity.getPitch() - entity.prevPitch) * tickDelta;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));

        matrices.translate(-0.5F, -0.5F, -0.5F);

        BakedModel model = getCachedModel(state);
        RenderLayer layer = RenderLayers.getMovingBlockLayer(state);
        VertexConsumer vertexConsumer = vertexConsumers.getBuffer(layer);

        BlockPos pos = entity.getBlockPos();
        int brightness = light;
        int overlay = 0;

        long seed = state.getRenderingSeed(pos);

        blockRenderManager.getModelRenderer().render(
                entity.getWorld(),
                model,
                state,
                pos,
                matrices,
                vertexConsumer,
                false,
                Random.create(seed),
                brightness,
                overlay
        );

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(FallingSpinningBlockEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
