package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(HeldItemRenderer.class)
public abstract class DisabledBackSlotHeldItemRendererMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hideDisabledBackSlotFirstPersonItem(AbstractClientPlayerEntity player,
                                                              float tickDelta,
                                                              float pitch,
                                                              Hand hand,
                                                              float swingProgress,
                                                              ItemStack item,
                                                              float equipProgress,
                                                              MatrixStack matrices,
                                                              VertexConsumerProvider vertexConsumers,
                                                              int light,
                                                              CallbackInfo ci) {
        if (ScytheBackSlotHelper.shouldHideBackWeaponRender(player, item)) {
            ci.cancel();
        }
    }
}
