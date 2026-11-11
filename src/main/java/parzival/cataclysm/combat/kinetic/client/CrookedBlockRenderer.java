package parzival.cataclysm.combat.kinetic.client;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;

/**
 * A crooked block drawn: the block it was, pushed by its offset and tilted, lit by the world where it is, as a
 * piston draws the block it moves. Knocked in over its first tick and a half; a dent springs back over its last
 * second before it is the block again.
 */
public class CrookedBlockRenderer implements BlockEntityRenderer<CrookedBlockEntity> {

    @Override
    public void render(CrookedBlockEntity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay) {
        BlockState original = entity.original();
        if (entity.getWorld() == null || original.isAir() || original.getRenderType() == BlockRenderType.INVISIBLE) return;
        float time = entity.getWorld().getTime() + tickDelta;
        float in = MathHelper.clamp((time - entity.since()) / 1.5F, 0.0F, 1.0F);
        float out = entity.until() < 0L ? 1.0F : MathHelper.clamp((entity.until() - time) / 20.0F, 0.0F, 1.0F);
        float shown = in * (out * out * (3.0F - 2.0F * out));
        Vec3d offset = entity.offset().multiply(shown);
        matrices.push();
        matrices.translate(0.5D + offset.x, 0.5D + offset.y, 0.5D + offset.z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.tiltX() * shown));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.tiltY() * shown));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.tiltZ() * shown));
        matrices.translate(-0.5F, -0.5F, -0.5F);
        BlockRenderManager blocks = MinecraftClient.getInstance().getBlockRenderManager();
        if (original.getRenderType() == BlockRenderType.MODEL) {
            blocks.getModelRenderer().render(entity.getWorld(), blocks.getModel(original), original, entity.getPos(), matrices,
                    consumers.getBuffer(RenderLayers.getMovingBlockLayer(original)), false, Random.create(),
                    original.getRenderingSeed(entity.getPos()), OverlayTexture.DEFAULT_UV);
        } else {
            blocks.renderBlockAsEntity(original, matrices, consumers, light, overlay);
        }
        matrices.pop();
    }
}
