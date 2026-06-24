package parzival.cataclysm.mixin.loyalty;

import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class LoyaltyCreativeDropProtectionMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventActionDroppingOrSwappingThrownLoyaltyPlaceholder(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }

        PlayerActionC2SPacket.Action action = packet.getAction();
        boolean protectedAction = action == PlayerActionC2SPacket.Action.DROP_ITEM
                || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS
                || action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND;
        if (!protectedAction) {
            return;
        }

        if (!LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.getMainHandStack())
                && !LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.getOffHandStack())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    @Inject(method = "onCreativeInventoryAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventCreativeMovingThrownLoyaltyPlaceholder(CreativeInventoryActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        if (!LoyaltySlotReturnHelper.isThrownPlaceholder(packet.getItemStack()) && !cataclysm$slotContainsThrownLoyaltyPlaceholder(packet.getSlot())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    private boolean cataclysm$slotContainsThrownLoyaltyPlaceholder(int slotIndex) {
        if (this.player.currentScreenHandler == null) {
            return false;
        }
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return false;
        }
        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        return LoyaltySlotReturnHelper.isThrownPlaceholder(slot.getStack());
    }
}
