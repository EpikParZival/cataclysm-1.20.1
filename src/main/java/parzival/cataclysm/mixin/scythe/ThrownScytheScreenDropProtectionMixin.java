package parzival.cataclysm.mixin.scythe;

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
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ThrownScytheScreenDropProtectionMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onClickSlot", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventInventoryDroppingThrownScythePlaceholder(ClickSlotC2SPacket packet, CallbackInfo ci) {
        boolean throwAction = packet.getActionType() == SlotActionType.THROW;
        boolean outsideCursorDrop = packet.getSlot() == -999 && ScytheBackSlotHelper.isThrownDisabledStack(this.player.currentScreenHandler.getCursorStack());
        if (!throwAction && !outsideCursorDrop) return;

        ItemStack protectedStack = cataclysm$getThrownScythePlaceholderFromDropPacket(packet);
        if (protectedStack.isEmpty()) return;

        this.player.currentScreenHandler.sendContentUpdates();
        ci.cancel();
    }

    private ItemStack cataclysm$getThrownScythePlaceholderFromDropPacket(ClickSlotC2SPacket packet) {
        ItemStack cursorStack = this.player.currentScreenHandler.getCursorStack();
        if (ScytheBackSlotHelper.isThrownDisabledStack(cursorStack)) {
            return cursorStack;
        }

        int slotIndex = packet.getSlot();
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return ItemStack.EMPTY;
        }

        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        ItemStack slotStack = slot.getStack();
        return ScytheBackSlotHelper.isThrownDisabledStack(slotStack) ? slotStack : ItemStack.EMPTY;
    }
}
