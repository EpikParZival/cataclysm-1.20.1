package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class PinnedPlayerMovePacketMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedMovementPackets(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        float requestedYaw = packet.getYaw(player.getYaw());
        float requestedPitch = packet.getPitch(player.getPitch());

        if (ScythePinning.enforcePinnedPlayerMovement(player, requestedYaw, requestedPitch)) {
            ci.cancel();
        }
    }
}
