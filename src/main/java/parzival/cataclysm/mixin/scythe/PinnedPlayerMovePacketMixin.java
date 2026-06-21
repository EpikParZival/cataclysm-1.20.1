package parzival.cataclysm.mixin.scythe;

import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class PinnedPlayerMovePacketMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedMovementPackets(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        Vec3d pinnedPosition = ScythePinning.getPinnedPosition(player);
        if (pinnedPosition == null) {
            return;
        }

        float lockedBodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float requestedYaw = packet.changesLook() ? packet.getYaw(player.getYaw()) : player.getYaw();
        float requestedPitch = packet.changesLook() ? packet.getPitch(player.getPitch()) : player.getPitch();

        float clampedHeadYaw = ScythePinning.clampPinnedHeadYaw(player, requestedYaw);
        float clampedPitch = MathHelper.clamp(requestedPitch, -90.0F, 90.0F);

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;

        player.setYaw(clampedHeadYaw);
        player.setPitch(clampedPitch);
        player.bodyYaw = lockedBodyYaw;
        player.headYaw = clampedHeadYaw;
        player.prevBodyYaw = lockedBodyYaw;
        player.prevHeadYaw = clampedHeadYaw;

        player.networkHandler.requestTeleport(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedHeadYaw, clampedPitch);

        player.bodyYaw = lockedBodyYaw;
        player.headYaw = clampedHeadYaw;
        player.prevBodyYaw = lockedBodyYaw;
        player.prevHeadYaw = clampedHeadYaw;

        ci.cancel();
    }
}
