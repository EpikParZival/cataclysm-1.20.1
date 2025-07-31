package parzival.cataclysm.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import parzival.cataclysm.entity.SpearOfDivinityEntity;
import parzival.cataclysm.item.SpearOfDivinityItem;

public class SpearOfDivinityEntityRenderer extends EntityRenderer<SpearOfDivinityEntity> {

    private static final Identifier SPEAR_MODEL_ID = SpearOfDivinityItem.SPEAR_MODEL_ID;
    private static final Identifier CHAIN_TEXTURE = SpearOfDivinityItem.CHAIN_TEXTURE;

    public SpearOfDivinityEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(SpearOfDivinityEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        matrices.push();

        float pitch = MathHelper.lerp(tickDelta, entity.prevPitch, entity.getPitch());
        float yawRot = MathHelper.lerp(tickDelta, entity.prevYaw, entity.getYaw());
        matrices.translate(0.0, 0.6, 0.0);
        matrices.scale(1.6f, 1.6f, 1.6f);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yawRot + 90.0F));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-pitch + 45.0F));

        ItemStack stack = entity.getStack();
        BakedModel model = MinecraftClient.getInstance().getBakedModelManager().getModel(SPEAR_MODEL_ID);
        MinecraftClient.getInstance().getItemRenderer()
                .renderItem(stack, ModelTransformationMode.GROUND, false, matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, model);

        matrices.pop();

        if (entity.getOwner() instanceof LivingEntity owner) {
            matrices.push();

            Vec3d from = entity.getLerpedPos(tickDelta).add(0, entity.getHeight() * 0.5, 0);
            Vec3d to = owner.getLerpedPos(tickDelta).add(0, owner.getHeight() * 0.5, 0);
            Vec3d diff = to.subtract(from);
            float length = (float) diff.length();

            MatrixStack.Entry entry = matrices.peek();
            Matrix4f positionMatrix = entry.getPositionMatrix();
            Matrix3f normalMatrix = entry.getNormalMatrix();
            VertexConsumer vertexConsumer = vertexConsumers.getBuffer(RenderLayer.getEntityCutout(CHAIN_TEXTURE));

            Vec3d offset = diff.normalize().crossProduct(new Vec3d(0, 1, 0)).multiply(0.1);
            Vec3d[] verts = {
                    from.add(offset),
                    to.add(offset),
                    to.subtract(offset),
                    from.subtract(offset)
            };

            vertex(vertexConsumer, verts[0], positionMatrix, normalMatrix, 0.0F, 0.0F, light);
            vertex(vertexConsumer, verts[1], positionMatrix, normalMatrix, 0.0F, length / 8.0F, light);
            vertex(vertexConsumer, verts[2], positionMatrix, normalMatrix, 1.0F, length / 8.0F, light);
            vertex(vertexConsumer, verts[3], positionMatrix, normalMatrix, 1.0F, 0.0F, light);

            matrices.pop();
        }
    }

    private void vertex(VertexConsumer vc, Vec3d pos, Matrix4f posMat, Matrix3f normMat, float u, float v, int light) {
        vc.vertex(posMat, (float) pos.x, (float) pos.y, (float) pos.z)
                .color(255, 255, 255, 255)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(normMat, 0.0F, 1.0F, 0.0F)
                .next();
    }

    @Override
    public Identifier getTexture(SpearOfDivinityEntity entity) {
        // Not used directly but required override
        return SPEAR_MODEL_ID;
    }
}
