package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingPinning;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

@Mixin(ClientPlayerEntity.class)
public abstract class PinnedClientPlayerMovementMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$freezePinnedLocalBodyBeforeTick(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        cataclysm$freezePinnedClientPlayer(player);
    }

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$freezePinnedLocalBodyAfterTick(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        cataclysm$freezePinnedClientPlayer(player);
    }

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tickMovement", at = @At("HEAD"), cancellable = true)
    private void cataclysm$cancelPinnedLocalMovementTick(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!HurlingPinning.isPlayerPinned(player)) {
            HurlingPinning.clearClientPinnedPosition(player);
            return;
        }

        if (player.input != null) {
            player.input.movementForward = 0.0F;
            player.input.movementSideways = 0.0F;
            player.input.pressingForward = false;
            player.input.pressingBack = false;
            player.input.pressingLeft = false;
            player.input.pressingRight = false;
            player.input.jumping = false;
            player.input.sneaking = false;
        }

        cataclysm$freezePinnedClientPlayer(player);
        ci.cancel();
    }

    private void cataclysm$freezePinnedClientPlayer(ClientPlayerEntity player) {
        if (!HurlingPinning.isPlayerPinned(player)) {
            HurlingPinning.clearClientPinnedPosition(player);
            return;
        }

        HurledWeaponEntity pinningWeapon = HurlingPinning.getPinningWeapon(player);
        boolean groundPin = pinningWeapon != null && pinningWeapon.isGroundPin();

        Vec3d pinnedPosition = HurlingPinning.getPinnedPosition(player);
        if (pinnedPosition == null) {
            pinnedPosition = player.getPos();
            HurlingPinning.updatePinnedPosition(player, pinnedPosition);
        }

        float bodyYaw = HurlingPinning.getPinnedBodyYaw(player);
        float clampedYaw = HurlingPinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = HurlingPinning.clampPinnedHeadPitch(player.getPitch());

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(groundPin);
        player.setJumping(false);
        player.handSwinging = false;
        player.limbAnimator.setSpeed(0.0F);
        player.setNoGravity(true);
        player.noClip = true;
        player.refreshPositionAndAngles(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        player.prevX = pinnedPosition.x;
        player.prevY = pinnedPosition.y;
        player.prevZ = pinnedPosition.z;
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        // Ground pins hold the player flat in the crawl pose.
        if (groundPin) {
            player.setPose(EntityPose.SWIMMING);
        }
    }
}
