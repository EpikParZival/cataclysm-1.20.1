package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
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
        Vec3d pinnedPosition = ScythePinning.getPinnedPosition(player);
        if (pinnedPosition == null) return;

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.networkHandler.requestTeleport(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, player.getYaw(), player.getPitch());
        ci.cancel();
    }
}
