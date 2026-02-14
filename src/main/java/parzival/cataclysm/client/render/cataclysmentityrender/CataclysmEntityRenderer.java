package parzival.cataclysm.client.render.cataclysmentityrender;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;

@Environment(EnvType.CLIENT)
public class CataclysmEntityRenderer<T extends CataclysmEntity> extends EntityRenderer<T> {

    private final BlockRenderManager blockRenderManager;

    // ---- End crystal overlay inside the entity ----
    private EndCrystalEntity crystal;

    private static final Identifier VANILLA_CRYSTAL_TEXTURE =
            new Identifier("textures/entity/end_crystal/end_crystal.png");

    // ----------------------------
    // CHARGE ANIM TUNING
    // ----------------------------
    private static final int PULLDOWN_TICKS = 12;         // last ticks: crystal gets yanked back
    private static final float MAX_RISE_BLOCKS = 7.25f;   // rises ~7+ blocks before pull-down

    // crystal scaling (smaller overall; growth delayed; shrinks on pull-down)
    private static final float MAX_CRYSTAL_SCALE = 1.12f;

    // spin accel (NO snapping: uses integrated angle instead of angle = time * speed)
    private static final float SPIN_BASE_DEG_PER_TICK = 0.25f;
    private static final float SPIN_MAX_DEG_PER_TICK  = 260.0f;
    private static final float SPIN_ACCEL_EXP = 5.0f;

    public CataclysmEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.blockRenderManager = ctx.getBlockRenderManager();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(T entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {

        final int fullBright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        matrices.push();

        // Center like a block entity
        matrices.translate(0.0F, 0.5F, 0.0F);

        // charge tremor
        Vec3d tremor = entity.getChargingTremor(tickDelta);
        if (tremor != Vec3d.ZERO) {
            matrices.translate(tremor.x, tremor.y, tremor.z);
        }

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

        // Render the block model (FULLBRIGHT) in its own push/pop so it can't mess with crystal matrices
        matrices.push();
        matrices.translate(-0.5F, -0.5F, -0.5F);
        BlockState state = getRenderState(entity);
        blockRenderManager.renderBlockAsEntity(state, matrices, vertexConsumers, fullBright, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        // Render the inner crystal
        renderInnerCrystal(entity, tickDelta, matrices, vertexConsumers, fullBright);

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, vertexConsumers, light);
    }

    protected BlockState getRenderState(T entity) {
        return entity.getDisplayBlockState();
    }

    protected Identifier getCrystalTexture(T entity) {
        return VANILLA_CRYSTAL_TEXTURE;
    }

    protected float getCrystalScale(T entity) {
        return 0.24f; // smaller base
    }

    protected double getCrystalYOffset(T entity) {
        return -2.0;
    }

    private void renderInnerCrystal(T entity, float tickDelta,
                                    MatrixStack matrices, VertexConsumerProvider vertexConsumers, int fullBright) {

        World world = entity.getWorld();
        if (world == null) return;

        if (crystal == null || crystal.getWorld() != world) {
            crystal = new EndCrystalEntity(world, 0.0, 0.0, 0.0);
            crystal.setShowBottom(false);
            crystal.setBeamTarget(null);
        }

        // IMPORTANT: endCrystalAge MUST advance with world time.
        // If you freeze it, tickDelta resets every tick -> bob/rotation jumps -> visible "glitch down".
        long time = world.getTime() + entity.getId() * 31L;
        crystal.endCrystalAge = (int) time;

        Identifier tex = getCrystalTexture(entity);

        // Keep this forcing if you need it for shader weirdness.
        // If it still causes translucency flicker, switch forcedProvider to vertexConsumers.
        RenderLayer forcedLayer = RenderLayer.getEntityTranslucent(tex);
        VertexConsumerProvider forcedProvider = layer -> vertexConsumers.getBuffer(forcedLayer);

        float progress = MathHelper.clamp(entity.getChargeProgress(tickDelta), 0.0f, 1.0f);
        int totalTicks = Math.max(1, entity.getChargeTicks());
        float remaining = Math.max(0.0f, entity.getFuse() - tickDelta);

        int pullWindow = Math.min(PULLDOWN_TICKS, Math.max(6, totalTicks / 6));
        float pullT = 0.0f;
        if (remaining <= pullWindow) {
            pullT = 1.0f - (remaining / (float) pullWindow);
            pullT = MathHelper.clamp(pullT, 0.0f, 1.0f);
        }
        float pullEase = easeInCubic(pullT);
        float pullFactor = 1.0f - pullEase; // 1 -> 0 during pull-down

        // Rise: slow at first, continues up, then pulled down at the end.
        float riseUp = (float) Math.pow(progress, 1.35f);
        float riseFactor = riseUp * pullFactor;
        double riseBlocks = MAX_RISE_BLOCKS * riseFactor;

        // Scale: delayed growth, and SHRINKS on pull-down.
        float baseScale = getCrystalScale(entity);
        float maxScale = Math.max(baseScale, MAX_CRYSTAL_SCALE);

        float scaleT = (float) Math.pow(riseUp, 2.5f);
        scaleT = MathHelper.clamp(scaleT, 0.0f, 1.0f);
        scaleT *= pullFactor;
        float s = MathHelper.lerp(scaleT, baseScale, maxScale);

        // Vanilla renderer uses (endCrystalAge + tickDelta) for bob + rotation.
        float vanillaF = (float) crystal.endCrystalAge + tickDelta;

        // Cancel vanilla bob exactly
        float vanillaBob = getVanillaCrystalBob(vanillaF);

        // Cancel vanilla rotation exactly (vanilla does Y rotation at f * 3.0F)
        float vanillaYawDeg = vanillaF * 3.0F;

        // Our spin: continuous acceleration across the entire charge (integrated angle)
        double ageTicks = progress * (double) totalTicks;
        double pPow = Math.pow(progress, SPIN_ACCEL_EXP + 1.0);
        double angleDeg = (SPIN_BASE_DEG_PER_TICK * ageTicks)
                + ((SPIN_MAX_DEG_PER_TICK - SPIN_BASE_DEG_PER_TICK) * (double) totalTicks * (pPow / (SPIN_ACCEL_EXP + 1.0)));

        angleDeg += (entity.getId() * 19.73) % 360.0;

        matrices.push();

        matrices.translate(0.5, 0.5, 0.5);

        // lift out
        matrices.translate(0.0, riseBlocks, 0.0);

        // remove vanilla bob (this was your "glitching down" culprit when age was frozen)
        matrices.translate(0.0F, -vanillaBob, 0.0F);

        // remove vanilla rotation so ONLY our gradual spin applies
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-vanillaYawDeg));

        // apply our smooth spin
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) (angleDeg % 360.0)));

        matrices.scale(s, s, s);

        matrices.translate(0.0, getCrystalYOffset(entity), 0.0);

        this.dispatcher.render(crystal, 0.0, 0.0, 0.0, 0.0f, tickDelta, matrices, forcedProvider, fullBright);

        matrices.pop();
    }

    private static float getVanillaCrystalBob(float age) {
        float f = MathHelper.sin(age * 0.2F) / 2.0F + 0.5F;
        return (f * f + f) * 0.4F;
    }

    private static float easeInCubic(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * x;
    }

    @Override
    public Identifier getTexture(T entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
