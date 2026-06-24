package parzival.cataclysm.mixin.scythe;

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
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ThrownScytheCreativeDropProtectionMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventActionDroppingOrSwappingThrownScythePlaceholder(PlayerActionC2SPacket packet, CallbackInfo ci) {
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

        if (!ScytheBackSlotHelper.isThrownDisabledStack(this.player.getMainHandStack())
                && !ScytheBackSlotHelper.isThrownDisabledStack(this.player.getOffHandStack())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    @Inject(method = "onCreativeInventoryAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventCreativeMovingThrownScythePlaceholder(CreativeInventoryActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        if (!ScytheBackSlotHelper.isThrownDisabledStack(packet.getItemStack()) && !cataclysm$slotContainsThrownScythePlaceholder(packet.getSlot())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    private boolean cataclysm$slotContainsThrownScythePlaceholder(int slotIndex) {
        if (this.player.currentScreenHandler == null) {
            return false;
        }
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return false;
        }
        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        return ScytheBackSlotHelper.isThrownDisabledStack(slot.getStack());
    }
}
