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
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LightType;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;

import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class FallingSpinningBlockRenderer extends EntityRenderer<FallingSpinningBlockEntity> {

    private final BlockRenderManager blockRenderManager;
    private final Map<BlockState, BakedModel> modelCache = new HashMap<>();

    // tremor tuning
    private static final double TREMOR_MAX_XZ = 0.695;  // max sideways shake
    private static final double TREMOR_MAX_Y  = 0.648;  // max vertical shake
    private static final double PROGRESS_CURVE = 1.15;  // higher = calmer start, nastier end
    private static final double CENTER_CURVE   = 10.15;  // higher = much stronger near center

    public FallingSpinningBlockRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
        this.blockRenderManager = context.getBlockRenderManager();
    }

    private BakedModel getCachedModel(BlockState state) {
        return modelCache.computeIfAbsent(state, blockRenderManager::getModel);
    }

    @Override
    public void render(FallingSpinningBlockEntity entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {

        BlockState state = entity.getTrackedBlockState();
        if (state == null || state.isAir()) return;

        matrices.push();

        // center like a falling block
        matrices.translate(0.0F, 0.5F, 0.0F);

        // ✅ Tremor only during charging phase (unlaunched)
        if (!entity.isLaunched()) {
            Vec3d tremor = computeChargingTremor(entity, tickDelta);
            matrices.translate((float) tremor.x, (float) tremor.y, (float) tremor.z);
        }

        float yaw = entity.getRenderYaw(tickDelta);
        float pitch = entity.getRenderPitch(tickDelta);
        float roll = entity.getRenderRoll(tickDelta);

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));

        matrices.translate(-0.5F, -0.5F, -0.5F);

        BlockPos renderPos = entity.getBlockPos();

        int packedLight;
        if (!entity.getWorld().isSkyVisible(renderPos)) {
            int blockLight = entity.getWorld().getLightLevel(LightType.BLOCK, renderPos);
            packedLight = LightmapTextureManager.pack(blockLight, 0);
        } else {
            packedLight = WorldRenderer.getLightmapCoordinates(entity.getWorld(), renderPos);
        }

        BlockPos seedPos = entity.getOriginPos();
        long seed = state.getRenderingSeed(seedPos);

        BlockRenderType type = state.getRenderType();

        if (type == BlockRenderType.MODEL) {
            BakedModel model = getCachedModel(state);
            RenderLayer layer = RenderLayers.getMovingBlockLayer(state);
            VertexConsumer vertexConsumer = vertexConsumers.getBuffer(layer);

            blockRenderManager.getModelRenderer().render(
                    entity.getWorld(),
                    model,
                    state,
                    renderPos,
                    matrices,
                    vertexConsumer,
                    false,
                    Random.create(seed),
                    packedLight,
                    OverlayTexture.DEFAULT_UV
            );
        } else {
            blockRenderManager.renderBlockAsEntity(
                    state,
                    matrices,
                    vertexConsumers,
                    packedLight,
                    OverlayTexture.DEFAULT_UV
            );
        }

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static Vec3d computeChargingTremor(FallingSpinningBlockEntity e, float tickDelta) {
        // time in ticks (smooth)
        double t = e.getWorld().getTime() + tickDelta;

        long start = e.getChargeStartTime();
        int dur = Math.max(1, e.getChargeDuration());

        double prog = (t - start) / (double) dur;
        prog = MathHelper.clamp(prog, 0.0, 1.0);
        double progFactor = Math.pow(prog, PROGRESS_CURVE);

        // distance to charge center (horizontal)
        BlockPos cPos = e.getChargeCenter();
        BlockPos oPos = e.getOriginPos();

        double dx = (oPos.getX() + 0.5) - (cPos.getX() + 0.5);
        double dz = (oPos.getZ() + 0.5) - (cPos.getZ() + 0.5);
        double dist = Math.sqrt(dx * dx + dz * dz);

        double radius = Math.max(1.0, (double) e.getChargeRadius());
        double norm = MathHelper.clamp(dist / radius, 0.0, 1.0);

        // 1 at center -> 0 at edge
        double center = 1.0 - norm;
        double centerFactor = Math.pow(center, CENTER_CURVE);

        // overall intensity: grows with time, boosted at center
        double intensity = progFactor * (0.12 + 0.88 * centerFactor);

        int seed = e.getTremorSeed();

        // per-axis phase offsets from seed
        double p1 = (seed * 0.017) % (Math.PI * 2.0);
        double p2 = (seed * 0.031) % (Math.PI * 2.0);
        double p3 = (seed * 0.049) % (Math.PI * 2.0);

        // frequencies: “earthquake jitter”
        double f1 = 1.25;
        double f2 = 1.75;
        double f3 = 2.35;

        double ampXZ = TREMOR_MAX_XZ * intensity;
        double ampY  = TREMOR_MAX_Y  * intensity;

        double ox = (Math.sin(t * f1 + p1) + Math.sin(t * (f1 * 0.52) + p2) * 0.55) * 0.5 * ampXZ;
        double oz = (Math.sin(t * f2 + p2) + Math.sin(t * (f2 * 0.47) + p3) * 0.55) * 0.5 * ampXZ;
        double oy = (Math.sin(t * f3 + p3) + Math.sin(t * (f3 * 0.41) + p1) * 0.35) * 0.5 * ampY;

        return new Vec3d(ox, oy, oz);
    }

    @Override
    public Identifier getTexture(FallingSpinningBlockEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
