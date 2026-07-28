package parzival.cataclysm.character.type.grand.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.OverlayTexture;
import parzival.cataclysm.index.CataclysmItems;

/**
 * Draws the Gerolstein helms on the head using their Blockbench models.
 *
 * <p>Registered through Fabric's {@link ArmorRenderer}, which <b>replaces</b> vanilla armour
 * rendering for these items entirely. That matters: the material is named {@code gerolstein}
 * and there is no {@code textures/models/armor/gerolstein_layer_1.png}, so without this the
 * body would render the missing-texture checkerboard. Taking over the render means no layer
 * texture is needed at all.</p>
 *
 * <p>The model is drawn through {@link ModelTransformationMode#HEAD}, so the {@code head}
 * display block already present in the Blockbench export — its rotation, translation and
 * scale — is what positions the helm. Adjust the fit there rather than here.</p>
 */
@Environment(EnvType.CLIENT)
public final class GerolsteinHelmRenderer {

    private GerolsteinHelmRenderer() {
    }

    public static void register() {
        ArmorRenderer renderer = (matrices, vertexConsumers, stack, entity, slot, light, contextModel) -> {
            matrices.push();

            // Ride the model's own head part, so the helm follows look direction, sneaking
            // and any animation another mod applies to the head rather than floating in a
            // fixed spot above the body.
            copyHeadTransform(contextModel, matrices);

            // Same transform vanilla uses to wear an item on the head (HeadFeatureRenderer):
            // drop to the crown, spin to face forward, then scale to 0.625 with Y and Z
            // flipped for model space. The 0.625 matters — rendering at 1.0 made the helm
            // roughly 1.6x too large, since the item's head display transform is authored
            // expecting this factor to already be applied.
            matrices.translate(0.0D, -0.25D, 0.0D);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
            matrices.scale(0.625F, -0.625F, -0.625F);

            MinecraftClient.getInstance().getItemRenderer().renderItem(
                    stack, ModelTransformationMode.HEAD, light, OverlayTexture.DEFAULT_UV,
                    matrices, vertexConsumers, entity.getWorld(), 0);

            matrices.pop();
        };

        ArmorRenderer.register(renderer,
                CataclysmItems.GEROLSTEIN_HELM,
                CataclysmItems.GEROLSTEIN_FREIKORPS_HELM);
    }

    private static void copyHeadTransform(BipedEntityModel<?> model, MatrixStack matrices) {
        if (model == null) return;
        model.head.rotate(matrices);
    }
}
