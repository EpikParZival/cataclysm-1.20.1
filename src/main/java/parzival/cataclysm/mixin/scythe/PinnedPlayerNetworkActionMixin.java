package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class PinnedPlayerNetworkActionMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onPlayerInteractItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedItemUse(PlayerInteractItemC2SPacket packet, CallbackInfo ci) {
        if (ScythePinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedBlockUse(PlayerInteractBlockC2SPacket packet, CallbackInfo ci) {
        if (ScythePinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedEntityUse(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (ScythePinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedPlayerActions(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (!ScythePinning.isPlayerPinned(player)) return;

        PlayerActionC2SPacket.Action action = packet.getAction();
        if (action == PlayerActionC2SPacket.Action.DROP_ITEM || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS) {
            return;
        }

        player.clearActiveItem();
        ci.cancel();
    }
}
