package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(ClientPlayerEntity.class)
public abstract class PinnedClientPlayerMovementMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$clampPinnedCameraAndBody(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!ScythePinning.isPlayerPinned(player)) return;

        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());

        player.setYaw(clampedYaw);
        player.setPitch(clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setNoGravity(true);
        player.noClip = true;
    }

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void cataclysm$freezePinnedLocalMovementInput(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!ScythePinning.isPlayerPinned(player)) return;

        if (player.input != null) {
            player.input.movementForward = 0.0F;
            player.input.movementSideways = 0.0F;
            player.input.jumping = false;
            player.input.sneaking = false;
        }

        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(false);
        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setNoGravity(true);
        player.noClip = true;
        player.setNoGravity(true);
        player.noClip = true;
    }
}
