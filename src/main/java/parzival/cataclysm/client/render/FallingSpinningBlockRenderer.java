package parzival.cataclysm.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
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
import net.minecraft.world.LightType;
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

    /**
     * Fix for "blocks go fully black in overworld crater":
     * sample lighting from the entity position AND a few blocks above (sky/block),
     * then pack to the lightmap value used by the renderer.
     */
    private int computeBetterLight(FallingSpinningBlockEntity entity) {
        BlockPos base = entity.getBlockPos();

        int block = 0;
        int sky = 0;

        // sample up a bit so crater darkness doesn't nuke the shading
        for (int i = 0; i <= 3; i++) {
            BlockPos p = base.up(i);
            block = Math.max(block, entity.getWorld().getLightLevel(LightType.BLOCK, p));
            sky = Math.max(sky, entity.getWorld().getLightLevel(LightType.SKY, p));
        }

        // Optional: never let it become "void black" even in caves/craters.
        // If you want pure vanilla darkness, remove these clamps.
        block = Math.max(block, 4);

        return WorldRenderer.getLightmapCoordinates(entity.getWorld(), base.withY(base.getY() + 1));
        // If your mappings don't have this overload, use the fallback below:
        // return (sky << 20) | (block << 4);
    }

    @Override
    public void render(FallingSpinningBlockEntity entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {

        BlockState state = entity.getTrackedBlockState();
        if (state.getRenderType() != BlockRenderType.MODEL) return;

        matrices.push();

        matrices.translate(0.0F, 0.5F, 0.0F);

        // ✅ Smooth + stable rotations (Yaw/Pitch/Roll)
        float yaw = entity.getRenderYaw(tickDelta);
        float pitch = entity.getRenderPitch(tickDelta);
        float roll = entity.getRenderRoll(tickDelta);

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));

        matrices.translate(-0.5F, -0.5F, -0.5F);

        BakedModel model = getCachedModel(state);
        RenderLayer layer = RenderLayers.getMovingBlockLayer(state);
        VertexConsumer vertexConsumer = vertexConsumers.getBuffer(layer);

        // ✅ Stable seed so model variants don't flicker while moving
        BlockPos seedPos = entity.getOriginPos();
        long seed = state.getRenderingSeed(seedPos);

        // ✅ Use fixed lighting instead of the crater-dark `light` param
        int fixedLight = computeBetterLight(entity);

        blockRenderManager.getModelRenderer().render(
                entity.getWorld(),
                model,
                state,
                seedPos,
                matrices,
                vertexConsumer,
                false,
                Random.create(seed),
                fixedLight,
                OverlayTexture.DEFAULT_UV
        );

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, fixedLight);
    }

    @Override
    public Identifier getTexture(FallingSpinningBlockEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
