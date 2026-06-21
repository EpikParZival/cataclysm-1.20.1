package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(HeldItemFeatureRenderer.class)
public abstract class DisabledBackSlotHeldItemFeatureRendererMixin {
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hideDisabledBackSlotThirdPersonItem(LivingEntity entity,
                                                             ItemStack stack,
                                                             ModelTransformationMode transformationMode,
                                                             Arm arm,
                                                             MatrixStack matrices,
                                                             VertexConsumerProvider vertexConsumers,
                                                             int light,
                                                             CallbackInfo ci) {
        if (entity instanceof PlayerEntity player && ScytheBackSlotHelper.shouldHideBackWeaponRender(player, stack)) {
            ci.cancel();
        }
    }
}
