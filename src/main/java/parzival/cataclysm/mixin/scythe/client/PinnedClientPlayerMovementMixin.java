package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.ScythePinning;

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
    private void cataclysm$freezePinnedLocalBodyAfterTickAndTickReturnPose(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        cataclysm$freezePinnedClientPlayer(player);
        cataclysm$tickPose(player.getMainHandStack());
        cataclysm$tickPose(player.getOffHandStack());
        cataclysm$tickPose(ScytheBackSlotHelper.getBackWeapon(player));
    }

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tickMovement", at = @At("HEAD"), cancellable = true)
    private void cataclysm$cancelPinnedLocalMovementTick(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        if (!ScythePinning.isPlayerPinned(player)) {
            ScythePinning.clearClientPinnedPosition(player);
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
        if (!ScythePinning.isPlayerPinned(player)) {
            ScythePinning.clearClientPinnedPosition(player);
            return;
        }

        Vec3d pinnedPosition = ScythePinning.getPinnedPosition(player);
        if (pinnedPosition == null) {
            pinnedPosition = player.getPos();
            ScythePinning.updatePinnedPosition(player, pinnedPosition);
        }

        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(false);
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
    }

    private void cataclysm$tickPose(ItemStack stack) {
        if (ScytheBackSlotHelper.shouldKeepReturnArmPose(stack)) {
            ScytheBackSlotHelper.tickReturnArmPose(stack);
        }
    }
}
