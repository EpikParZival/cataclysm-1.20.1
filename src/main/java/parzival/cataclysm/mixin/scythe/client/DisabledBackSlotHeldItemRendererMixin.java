package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(HeldItemRenderer.class)
public abstract class DisabledBackSlotHeldItemRendererMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private ItemStack cataclysm$renderDisabledThrownScytheAsEmptyHand(ItemStack item) {
        return ScytheBackSlotHelper.shouldRenderAsEmptyHand(item) ? ItemStack.EMPTY : item;
    }
}
