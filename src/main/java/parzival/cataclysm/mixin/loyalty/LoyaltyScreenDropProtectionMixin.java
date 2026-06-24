package parzival.cataclysm.mixin.loyalty;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ScreenHandler.class)
public abstract class LoyaltyScreenDropProtectionMixin {
    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$lockThrownLoyaltyPlaceholderSlot(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (player == null) {
            return;
        }
        if (!cataclysm$touchesThrownLoyaltyPlaceholder(slotIndex, button, actionType, player)) {
            return;
        }

        ((ScreenHandler) (Object) this).sendContentUpdates();
        ci.cancel();
    }

    @Unique
    private boolean cataclysm$touchesThrownLoyaltyPlaceholder(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        ScreenHandler handler = (ScreenHandler) (Object) this;

        if (LoyaltySlotReturnHelper.isThrownPlaceholder(handler.getCursorStack())) {
            return true;
        }

        if (slotIndex >= 0 && slotIndex < handler.slots.size()) {
            Slot slot = handler.getSlot(slotIndex);
            if (LoyaltySlotReturnHelper.isThrownPlaceholder(slot.getStack())) {
                return true;
            }
        }

        if (actionType == SlotActionType.SWAP) {
            if (button >= 0 && button < player.getInventory().main.size()) {
                ItemStack hotbarStack = player.getInventory().getStack(button);
                if (LoyaltySlotReturnHelper.isThrownPlaceholder(hotbarStack)) {
                    return true;
                }
            }
            if (button == 40 && LoyaltySlotReturnHelper.isThrownPlaceholder(player.getOffHandStack())) {
                return true;
            }
        }

        return false;
    }
}
