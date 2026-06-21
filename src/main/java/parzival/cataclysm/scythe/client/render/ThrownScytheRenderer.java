package parzival.cataclysm.scythe.client.render;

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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

public class ThrownScytheRenderer extends EntityRenderer<ThrownScytheEntity> {

    public ThrownScytheRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(ThrownScytheEntity entity, float entityYaw, float tickDelta,
                       MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        ItemStack stack = entity.getStack();
        if (stack.isEmpty()) {
            super.render(entity, entityYaw, tickDelta, matrices, consumers, light);
            return;
        }

        ScytheHurlingConfig config = ScytheHurlingConfig.get();
        ScytheHurlingConfig.Stage stage = getStage(config, entity);

        matrices.push();
        applyStageRotation(entity, entityYaw, tickDelta, matrices, stage);
        applyStageTransform(matrices, stage);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));

        BakedModel model = MinecraftClient.getInstance()
                .getItemRenderer()
                .getModel(stack, entity.getWorld(), null, 0);

        MinecraftClient.getInstance().getItemRenderer().renderItem(
                stack,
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

    private ScytheHurlingConfig.Stage getStage(ScytheHurlingConfig config, ThrownScytheEntity entity) {
        if (entity.isReturningRenderState()) return config.returning;
        if (entity.isPinnedRenderState()) return config.pinned;
        if (entity.isStuckRenderState()) return config.stuckInBlock;
        return config.throwing;
    }

    private void applyStageRotation(ThrownScytheEntity entity, float entityYaw, float tickDelta, MatrixStack matrices, ScytheHurlingConfig.Stage stage) {
        if (entity.isReturningRenderState()) {
            applyReturningRotation(entity, entityYaw, tickDelta, matrices);
        } else {
            if (stage.useEntityYaw) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entityYaw));
            }

            if (stage.useStuckRotation) {
                applyStuckRotation(entity, matrices);
            }
        }

        if (stage.baseYaw != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(stage.baseYaw));
        }
        if (stage.basePitch != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(stage.basePitch));
        }
        if (stage.baseRoll != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(stage.baseRoll));
        }

        applyStageSpin(entity, tickDelta, matrices, stage);
    }

    private void applyReturningRotation(ThrownScytheEntity entity, float entityYaw, float tickDelta, MatrixStack matrices) {
        float progress = entity.getRecallRenderProgress(tickDelta);
        Vec3d velocity = entity.getVelocity();

        float targetYaw = entityYaw;
        float targetPitch = entity.getStuckPitch();
        if (velocity.lengthSquared() > 1.0E-5D) {
            double horizontal = Math.sqrt((velocity.x * velocity.x) + (velocity.z * velocity.z));
            targetYaw = (float) (MathHelper.atan2(velocity.x, velocity.z) * MathHelper.DEGREES_PER_RADIAN);
            targetPitch = (float) (-(MathHelper.atan2(velocity.y, horizontal) * MathHelper.DEGREES_PER_RADIAN));
        }

        float yaw = lerpDegrees(progress, entity.getStuckYaw(), targetYaw);
        float pitch = MathHelper.lerp(progress, entity.getStuckPitch(), targetPitch);
        float roll = MathHelper.lerp(progress, entity.getStuckRoll(), 0.0F);

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        if (roll != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        }
    }

    private float lerpDegrees(float progress, float start, float end) {
        return start + MathHelper.wrapDegrees(end - start) * progress;
    }

    private void applyStuckRotation(ThrownScytheEntity entity, MatrixStack matrices) {
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getStuckYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getStuckPitch()));
        if (entity.getStuckRoll() != 0f) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getStuckRoll()));
        }
    }

    private void applyStageSpin(ThrownScytheEntity entity, float tickDelta, MatrixStack matrices, ScytheHurlingConfig.Stage stage) {
        if (stage.spinDegreesPerTick != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(((entity.age + tickDelta) * stage.spinDegreesPerTick) % 360.0F));
        }
    }

    private void applyStageTransform(MatrixStack matrices, ScytheHurlingConfig.Stage stage) {
        if (stage.translateX != 0.0D || stage.translateY != 0.0D || stage.translateZ != 0.0D) {
            matrices.translate(stage.translateX, stage.translateY, stage.translateZ);
        }
        if (stage.yawOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(stage.yawOffset));
        }
        if (stage.pitchOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(stage.pitchOffset));
        }
        if (stage.rollOffset != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(stage.rollOffset));
        }
        if (stage.scale != 1.0F) {
            matrices.scale(stage.scale, stage.scale, stage.scale);
        }
    }

    @Override
    public Identifier getTexture(ThrownScytheEntity entity) {
        return null;
    }
}
