package parzival.cataclysm.mixin.loyalty;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(PlayerInventory.class)
public abstract class LoyaltyThrownDropProtectionMixin {
    @Shadow
    public int selectedSlot;

    @Shadow
    public abstract ItemStack getStack(int slot);

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventDroppingThrownLoyaltyPlaceholder(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        if (LoyaltySlotReturnHelper.isThrownPlaceholder(this.getStack(this.selectedSlot))) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
