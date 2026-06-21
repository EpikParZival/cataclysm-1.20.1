package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.mixin.scythe.accessor.ServerPlayNetworkHandlerAccessor;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(value = ThrownScytheEntity.class, remap = false)
public abstract class PinnedScythePlayerTeleportMixin {
    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;refreshPositionAndAngles(DDDFF)V"
            ),
            require = 0
    )
    private void cataclysm$holdPinnedPositionWithoutLockingPlayerHead(LivingEntity entity, double x, double y, double z, float yaw, float pitch) {
        if (!(entity instanceof PlayerEntity player)) {
            entity.refreshPositionAndAngles(x, y, z, yaw, pitch);
            return;
        }

        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);

        player.refreshPositionAndAngles(x, y, z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
    }

    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;refreshPositionAndAngles(DDDFF)V",
                    remap = true
            ),
            require = 0
    )
    private void cataclysm$holdPinnedLivingPositionWithoutLockingPlayerHead(LivingEntity entity, double x, double y, double z, float yaw, float pitch) {
        cataclysm$holdPinnedPositionWithoutLockingPlayerHead(entity, x, y, z, yaw, pitch);
    }

    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayNetworkHandler;requestTeleport(DDDFF)V",
                    remap = true
            ),
            require = 0
    )
    private void cataclysm$onlyTeleportPinnedPlayerWhenPositionActuallyDrifts(ServerPlayNetworkHandler handler, double x, double y, double z, float yaw, float pitch) {
        ServerPlayerEntity player = ((ServerPlayNetworkHandlerAccessor) handler).cataclysm$getPlayer();
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);

        double dx = player.getX() - x;
        double dy = player.getY() - y;
        double dz = player.getZ() - z;
        boolean drifted = (dx * dx) + (dy * dy) + (dz * dz) > 1.0E-4D;

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.refreshPositionAndAngles(x, y, z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        if (drifted) {
            handler.requestTeleport(x, y, z, clampedYaw, clampedPitch);
        }
    }
}
