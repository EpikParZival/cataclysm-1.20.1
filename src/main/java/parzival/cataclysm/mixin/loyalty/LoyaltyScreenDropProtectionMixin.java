package parzival.cataclysm.mixin.loyalty;

import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class LoyaltyScreenDropProtectionMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onClickSlot", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventInventoryDroppingThrownLoyaltyPlaceholder(ClickSlotC2SPacket packet, CallbackInfo ci) {
        boolean throwAction = packet.getActionType() == SlotActionType.THROW;
        boolean outsideCursorDrop = packet.getSlot() == -999 && LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.currentScreenHandler.getCursorStack());
        if (!throwAction && !outsideCursorDrop) return;

        ItemStack protectedStack = cataclysm$getThrownLoyaltyPlaceholderFromDropPacket(packet);
        if (protectedStack.isEmpty()) return;

        this.player.currentScreenHandler.sendContentUpdates();
        ci.cancel();
    }

    private ItemStack cataclysm$getThrownLoyaltyPlaceholderFromDropPacket(ClickSlotC2SPacket packet) {
        ItemStack cursorStack = this.player.currentScreenHandler.getCursorStack();
        if (LoyaltySlotReturnHelper.isThrownPlaceholder(cursorStack)) {
            return cursorStack;
        }

        int slotIndex = packet.getSlot();
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return ItemStack.EMPTY;
        }

        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        ItemStack slotStack = slot.getStack();
        return LoyaltySlotReturnHelper.isThrownPlaceholder(slotStack) ? slotStack : ItemStack.EMPTY;
    }
}
