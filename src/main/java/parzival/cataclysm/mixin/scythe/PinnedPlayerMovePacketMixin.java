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
    private void cataclysm$freezePinnedPlayerBodyButAllowClampedHead(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (!ScythePinning.isPlayerPinned(player)) return;

        Vec3d pinnedPosition = ScythePinning.getPinnedPosition(player);
        if (pinnedPosition == null) pinnedPosition = player.getPos();

        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float requestedYaw = packet.changesLook() ? packet.getYaw(player.getYaw()) : player.getYaw();
        float requestedPitch = packet.changesLook() ? packet.getPitch(player.getPitch()) : player.getPitch();
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, requestedYaw);
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(requestedPitch);

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(false);
        player.setJumping(false);

        player.refreshPositionAndAngles(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        player.networkHandler.requestTeleport(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        ci.cancel();
    }
}
