package parzival.cataclysm.mixin;

import dev.doctor4t.arsenal.util.AnchorOwner;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.entity.SpearOfDivinityEntity;

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {

    @Unique
    private void redirectRenderItem(HeldItemRenderer heldItemRenderer, AbstractClientPlayerEntity player, ItemStack stack,
                                    ModelTransformationMode mode, boolean leftHanded, MatrixStack matrices,
                                    VertexConsumerProvider vertexConsumers, int light) {
        if (player instanceof AnchorOwner owner) {
            if (owner.arsenal$isAnchorActive(player.getActiveHand(), true)) {
                var anchor = owner.arsenal$getAnchor(player.getActiveHand(), true);
                if (anchor instanceof SpearOfDivinityEntity) {
                    return; // Skip rendering held item
                }
            }
        }
        heldItemRenderer.renderItem(player, stack, mode, leftHanded, matrices, vertexConsumers, light);
    }
}

