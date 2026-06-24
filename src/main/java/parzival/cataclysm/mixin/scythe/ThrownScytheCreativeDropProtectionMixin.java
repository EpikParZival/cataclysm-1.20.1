package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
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

    @Inject(method = "onCreativeInventoryAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventCreativeDroppingThrownScythePlaceholder(CreativeInventoryActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) return;
        if (!ScytheBackSlotHelper.isThrownDisabledStack(packet.getItemStack()) && !cataclysm$slotContainsThrownScythePlaceholder(packet.getSlot())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    private boolean cataclysm$slotContainsThrownScythePlaceholder(int slotIndex) {
        if (this.player.currentScreenHandler == null) return false;
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) return false;

        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        return ScytheBackSlotHelper.isThrownDisabledStack(slot.getStack());
    }
}
