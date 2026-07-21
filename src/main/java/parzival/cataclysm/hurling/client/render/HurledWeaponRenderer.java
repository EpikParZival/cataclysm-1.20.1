package parzival.cataclysm.hurling.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedModelManager;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.hurling.config.HurlingConfig;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

public class HurledWeaponRenderer extends EntityRenderer<HurledWeaponEntity> {
    /** Trail failures repeat every frame; one report is enough to debug from. */
    private static boolean trailFailureReported = false;

    public HurledWeaponRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(HurledWeaponEntity entity, float entityYaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        ItemStack stack = entity.getStack();
        if (stack.isEmpty()) {
            super.render(entity, entityYaw, tickDelta, matrices, consumers, light);
            return;
        }

        HurlingConfig config = HurlingConfig.get();
        HurlingConfig.Stage stage = getStage(config, entity);

        matrices.push();
        applyStageRotation(entity, entityYaw, tickDelta, matrices, stage);
        applyStageTransform(matrices, stage);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));

        BakedModel model = resolveRenderedModel(stack, entity);

        // Rebuild the item's rotations on a FRESH stack for the trails. The
        // stack we render with is in view space — GameRenderer bakes the
        // camera's rotation into it before entities draw — so its transform
        // cannot be undone into world space with the camera position alone.
        // Replaying just the rotations gives a clean entity-local offset.
        MatrixStack tipStack = new MatrixStack();
        applyStageRotation(entity, entityYaw, tickDelta, tipStack, stage);
        applyStageTransform(tipStack, stage);
        tipStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
        Matrix4f tipLocalMatrix = new Matrix4f(tipStack.peek().getPositionMatrix());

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

        // Sample the trail here (this is where the item's transforms live), but
        // draw it later in WorldRenderEvents.LAST so it sits over water and clouds
        // instead of behind them. A trail glitch must never take the client down.
        try {
            HurlingTrailManager.sampleTrails(entity, stack, model, tipLocalMatrix, tickDelta);
        } catch (Exception e) {
            if (!trailFailureReported) {
                trailFailureReported = true;
                Cataclysm.LOGGER.error("Hurling trail sampling failed; trails will look broken or absent", e);
            }
        }

        super.render(entity, entityYaw, tickDelta, matrices, consumers, light);
    }

    /**
     * The model that will actually be drawn for this stack.
     *
     * <p>{@code ItemRendererMixin} swaps in a {@code <item>_pawheld} model inside
     * {@code renderItem} for every transformation mode except GUI and GROUND — and a
     * thrown weapon renders as THIRD_PERSON_RIGHT_HAND, so the pawheld model is what
     * draws. Those models are a different drawing at a different resolution AND
     * inherit a different display transform (e.g. {@code pawheld_weapon} uses
     * rotation [5,-90,55], translation [0,9,1], scale 1.7 against
     * {@code item/generated}'s no-rotation / scale 0.55). Resolving it here means the
     * trail's tip scan and its display transform describe the same drawing that is
     * on screen; using the plain model put the anchors on the wrong artwork at
     * roughly triple the wrong scale.</p>
     */
    private static BakedModel resolveRenderedModel(ItemStack stack, HurledWeaponEntity entity) {
        BakedModel base = MinecraftClient.getInstance()
                .getItemRenderer()
                .getModel(stack, entity.getWorld(), null, 0);

        Identifier itemId = Registries.ITEM.getId(stack.getItem());
        BakedModelManager manager = MinecraftClient.getInstance().getBakedModelManager();
        BakedModel pawheld = manager.getModel(
                new ModelIdentifier(itemId.getNamespace(), itemId.getPath() + "_pawheld", "inventory"));
        return (pawheld != null && pawheld != manager.getMissingModel()) ? pawheld : base;
    }

    private HurlingConfig.Stage getStage(HurlingConfig config, HurledWeaponEntity entity) {
        if (entity.isReturningRenderState()) return config.returning;
        if (entity.isPinnedRenderState()) return config.pinned;
        if (entity.isStuckRenderState()) return config.stuckInBlock;
        return config.throwing;
    }

    private void applyStageRotation(HurledWeaponEntity entity, float entityYaw, float tickDelta, MatrixStack matrices, HurlingConfig.Stage stage) {
        // The returning state deliberately uses the SAME composition as flight
        // (yaw tracking the velocity + easing bank + winding-down spin), so
        // the flip into a recall is fully continuous with no rotation pop.
        if (entity.isReturningRenderState() || stage.useEntityYaw) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entityYaw));

            // Boomerang bank: tilt of the spin plane; eases out on recall.
            float bank = entity.getRenderBankRoll(tickDelta);
            if (bank != 0.0F) {
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(bank));
            }
        } else if (stage.useStuckRotation) {
            applyStuckRotation(entity, matrices);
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

    private void applyStuckRotation(HurledWeaponEntity entity, MatrixStack matrices) {
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getStuckYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getStuckPitch()));
        if (entity.getStuckRoll() != 0.0F) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getStuckRoll()));
        }
    }

    private void applyStageSpin(HurledWeaponEntity entity, float tickDelta, MatrixStack matrices, HurlingConfig.Stage stage) {
        if (entity.isReturningRenderState()) {
            // The recall spin winds down smoothly instead of freezing at the
            // moment of the flip.
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getReturnSpin(tickDelta) % 360.0F));
            return;
        }

        if (stage.spinDegreesPerTick == 0.0F) return;
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getSpin(tickDelta) % 360.0F));
    }

    private void applyStageTransform(MatrixStack matrices, HurlingConfig.Stage stage) {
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
    public Identifier getTexture(HurledWeaponEntity entity) {
        return null;
    }
}
