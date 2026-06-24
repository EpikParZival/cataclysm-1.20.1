package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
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
public abstract class ThrownScytheScreenDropProtectionMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onClickSlot", at = @At("HEAD"), cancellable = true)
    private void cataclysm$lockThrownScythePlaceholderSlot(ClickSlotC2SPacket packet, CallbackInfo ci) {
        if (this.player == null || this.player.currentScreenHandler == null) return;
        if (!cataclysm$touchesThrownScythePlaceholder(packet)) return;

        this.player.currentScreenHandler.sendContentUpdates();
        ci.cancel();
    }

    private boolean cataclysm$touchesThrownScythePlaceholder(ClickSlotC2SPacket packet) {
        if (ScytheBackSlotHelper.isThrownDisabledStack(this.player.currentScreenHandler.getCursorStack())) {
            return true;
        }

        int slotIndex = packet.getSlot();
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return false;
        }

        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        return ScytheBackSlotHelper.isThrownDisabledStack(slot.getStack());
    }
}
