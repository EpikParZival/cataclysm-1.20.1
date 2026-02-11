package parzival.cataclysm.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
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
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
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
    private static final double PROGRESS_CURVE = 1.55;  // higher = calmer start, nastier end
    private static final double CENTER_CURVE   = 10.15; // higher = much stronger near center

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

        matrices.translate(0.0F, 0.5F, 0.0F);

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
        } else if (type != BlockRenderType.INVISIBLE) {
            blockRenderManager.renderBlockAsEntity(
                    state,
                    matrices,
                    vertexConsumers,
                    packedLight,
                    OverlayTexture.DEFAULT_UV
            );
        }

        FluidState fluidState = state.getFluidState();
        if (!fluidState.isEmpty()) {
            renderFluidCube(entity.getWorld(), renderPos, fluidState, matrices, vertexConsumers, packedLight);
        }

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static void renderFluidCube(World world, BlockPos pos, FluidState fluidState,
                                        MatrixStack matrices, VertexConsumerProvider vcp, int packedLight) {

        // ✅ Lava renders fullbright for “dynamic lighting look”
        int fluidPackedLight = packedLight;
        if (fluidState.isIn(FluidTags.LAVA)) {
            fluidPackedLight = LightmapTextureManager.pack(15, 15);
        }

        FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluidState.getFluid());

        Sprite sprite = null;
        int color = 0xFFFFFF;

        if (handler != null) {
            Sprite[] sprites = handler.getFluidSprites(world, pos, fluidState);
            if (sprites != null && sprites.length > 0) sprite = sprites[0];
            color = handler.getFluidColor(world, pos, fluidState);
        }

        if (sprite == null) {
            sprite = MinecraftClient.getInstance()
                    .getSpriteAtlas(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE)
                    .apply(new Identifier("minecraft", "block/water_still"));
        }

        float h = fluidState.getHeight(world, pos);
        h = MathHelper.clamp(h, 0.01f, 1.0f);

        float eps = 0.0015f;

        float x0 = 0.0f + eps;
        float x1 = 1.0f - eps;
        float z0 = 0.0f + eps;
        float z1 = 1.0f - eps;

        float y0 = 0.0f + eps;
        float y1 = h - eps;
        if (y1 <= y0) y1 = y0 + 0.01f;

        int r = (color >> 16) & 255;
        int g = (color >> 8) & 255;
        int b = (color) & 255;

        int a = 200;

        RenderLayer layer = RenderLayer.getEntityTranslucent(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
        VertexConsumer vc = vcp.getBuffer(layer);

        MatrixStack.Entry entry = matrices.peek();
        Matrix4f mat = entry.getPositionMatrix();
        Matrix3f nmat = entry.getNormalMatrix();

        float u0 = sprite.getMinU();
        float u1 = sprite.getMaxU();
        float v0 = sprite.getMinV();
        float v1 = sprite.getMaxV();

        quad(vc, mat, nmat,
                x0, y1, z0,  x1, y1, z0,  x1, y1, z1,  x0, y1, z1,
                u0, v0, u1, v1,
                0, 1, 0,
                r, g, b, a,
                fluidPackedLight
        );

        quad(vc, mat, nmat,
                x0, y0, z1,  x1, y0, z1,  x1, y0, z0,  x0, y0, z0,
                u0, v0, u1, v1,
                0, -1, 0,
                r, g, b, a,
                fluidPackedLight
        );

        quad(vc, mat, nmat,
                x0, y0, z0,  x1, y0, z0,  x1, y1, z0,  x0, y1, z0,
                u0, v1, u1, v0,
                0, 0, -1,
                r, g, b, a,
                fluidPackedLight
        );

        quad(vc, mat, nmat,
                x1, y0, z1,  x0, y0, z1,  x0, y1, z1,  x1, y1, z1,
                u0, v1, u1, v0,
                0, 0, 1,
                r, g, b, a,
                fluidPackedLight
        );

        quad(vc, mat, nmat,
                x0, y0, z1,  x0, y0, z0,  x0, y1, z0,  x0, y1, z1,
                u0, v1, u1, v0,
                -1, 0, 0,
                r, g, b, a,
                fluidPackedLight
        );

        quad(vc, mat, nmat,
                x1, y0, z0,  x1, y0, z1,  x1, y1, z1,  x1, y1, z0,
                u0, v1, u1, v0,
                1, 0, 0,
                r, g, b, a,
                fluidPackedLight
        );
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, Matrix3f nmat,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz,
                             int r, int g, int b, int a,
                             int packedLight) {

        int overlay = OverlayTexture.DEFAULT_UV;
        int ou = overlay & 0xFFFF;
        int ov = (overlay >>> 16) & 0xFFFF;

        int lu = packedLight & 0xFFFF;
        int lv = (packedLight >>> 16) & 0xFFFF;

        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).texture(u0, v1).overlay(ou, ov).light(lu, lv).normal(nmat, nx, ny, nz).next();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).texture(u1, v1).overlay(ou, ov).light(lu, lv).normal(nmat, nx, ny, nz).next();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).texture(u1, v0).overlay(ou, ov).light(lu, lv).normal(nmat, nx, ny, nz).next();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).texture(u0, v0).overlay(ou, ov).light(lu, lv).normal(nmat, nx, ny, nz).next();
    }

    private static Vec3d computeChargingTremor(FallingSpinningBlockEntity e, float tickDelta) {
        double t = e.getWorld().getTime() + tickDelta;

        long start = e.getChargeStartTime();
        int dur = Math.max(1, e.getChargeDuration());

        double prog = (t - start) / (double) dur;
        prog = MathHelper.clamp(prog, 0.0, 1.0);
        double progFactor = Math.pow(prog, PROGRESS_CURVE);

        BlockPos cPos = e.getChargeCenter();
        BlockPos oPos = e.getOriginPos();

        double dx = (oPos.getX() + 0.5) - (cPos.getX() + 0.5);
        double dz = (oPos.getZ() + 0.5) - (cPos.getZ() + 0.5);
        double dist = Math.sqrt(dx * dx + dz * dz);

        double radius = Math.max(1.0, (double) e.getChargeRadius());
        double norm = MathHelper.clamp(dist / radius, 0.0, 1.0);

        double center = 1.0 - norm;
        double centerFactor = Math.pow(center, CENTER_CURVE);

        double intensity = progFactor * (0.12 + 0.88 * centerFactor);

        int seed = e.getTremorSeed();

        double p1 = (seed * 0.017) % (Math.PI * 2.0);
        double p2 = (seed * 0.031) % (Math.PI * 2.0);
        double p3 = (seed * 0.049) % (Math.PI * 2.0);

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
