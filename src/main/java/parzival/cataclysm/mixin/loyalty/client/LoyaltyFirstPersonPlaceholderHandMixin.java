package parzival.cataclysm.mixin.loyalty.client;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(HeldItemRenderer.class)
public abstract class LoyaltyFirstPersonPlaceholderHandMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private ItemStack cataclysm$renderEmptyHandForThrownLoyaltyPlaceholder(ItemStack stack) {
        if (LoyaltySlotReturnHelper.shouldRenderEmptyFirstPersonHand(stack)) {
            return ItemStack.EMPTY;
        }
        return stack;
    }
}
