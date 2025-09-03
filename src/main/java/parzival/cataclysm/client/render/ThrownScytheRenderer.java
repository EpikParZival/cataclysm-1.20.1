package parzival.cataclysm.client.render;

import dev.doctor4t.arsenal.index.ArsenalItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Direction;
import parzival.cataclysm.entity.ThrownScytheEntity;

public class ThrownScytheRenderer extends EntityRenderer<ThrownScytheEntity> {
    private final ItemStack scytheStack;

    public ThrownScytheRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.scytheStack = new ItemStack(ArsenalItems.SCYTHE);
    }

    @Override
    public void render(ThrownScytheEntity entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        matrices.push();

        if (entity.isInGround()) {
            if (entity.hasPinnedEntities()) {
                Direction face = entity.getStuckFace();
                Vec3d normal = Vec3d.of(face.getVector()).normalize();
                matrices.translate(-normal.x * 0.12, -normal.y * 0.12, -normal.z * 0.12);

                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getStuckYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getStuckPitch()));
                if (entity.getStuckRoll() != 0f) {
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getStuckRoll()));
                }
            } else {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getStuckYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getStuckPitch()));
                if (entity.getStuckRoll() != 0f) {
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getStuckRoll()));
                }
            }
        } else {
            float spin = entity.getSpin(tickDelta);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entityYaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));

        BakedModel model = MinecraftClient.getInstance()
                .getItemRenderer()
                .getModel(scytheStack, entity.getWorld(), null, 0);

        MinecraftClient.getInstance().getItemRenderer().renderItem(
                scytheStack,
                ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                false,
                matrices,
                consumers,
                light,
                OverlayTexture.DEFAULT_UV,
                model
        );

        matrices.pop();
        super.render(entity, entityYaw, tickDelta, matrices, consumers, light);
    }

    @Override
    public Identifier getTexture(ThrownScytheEntity entity) {
        return null;
    }
}
