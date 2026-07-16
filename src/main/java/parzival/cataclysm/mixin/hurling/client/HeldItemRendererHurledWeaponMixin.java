package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;
import parzival.cataclysm.hurling.HurlingPinning;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererHurledWeaponMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack cataclysm$renderDisabledHurledWeaponAsEmptyHand(ItemStack item) {
        return HurlingBackSlotHelper.shouldRenderAsEmptyHand(item) ? ItemStack.EMPTY : item;
    }

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$hideFirstPersonArmsWhilePinned(
            AbstractClientPlayerEntity player,
            float tickDelta,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        if (player == MinecraftClient.getInstance().player && HurlingPinning.isPlayerPinned(player)) {
            ci.cancel();
        }
    }
}
