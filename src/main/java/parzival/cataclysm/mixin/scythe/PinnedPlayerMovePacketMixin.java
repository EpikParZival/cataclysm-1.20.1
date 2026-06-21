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

        float requestedYaw = packet.changesLook() ? packet.getYaw(player.getYaw()) : player.getYaw();
        float requestedPitch = packet.changesLook() ? packet.getPitch(player.getPitch()) : player.getPitch();
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, requestedYaw);
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(requestedPitch);
        float lockedBodyYaw = ScythePinning.getPinnedBodyYaw(player);

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setYaw(clampedYaw);
        player.setPitch(clampedPitch);
        player.bodyYaw = lockedBodyYaw;
        player.prevBodyYaw = lockedBodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        double packetX = packet.changesPosition() ? packet.getX(player.getX()) : player.getX();
        double packetY = packet.changesPosition() ? packet.getY(player.getY()) : player.getY();
        double packetZ = packet.changesPosition() ? packet.getZ(player.getZ()) : player.getZ();
        double dx = packetX - pinnedPosition.x;
        double dy = packetY - pinnedPosition.y;
        double dz = packetZ - pinnedPosition.z;
        boolean triedToMove = (dx * dx) + (dy * dy) + (dz * dz) > 1.0E-4D;

        player.refreshPositionAndAngles(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        player.bodyYaw = lockedBodyYaw;
        player.prevBodyYaw = lockedBodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        if (triedToMove) {
            player.networkHandler.requestTeleport(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        }

        ci.cancel();
    }
}
