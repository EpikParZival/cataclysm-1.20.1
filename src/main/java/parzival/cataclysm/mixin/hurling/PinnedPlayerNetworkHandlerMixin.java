package parzival.cataclysm.mixin.hurling;

import net.minecraft.entity.EntityPose;
import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;
import parzival.cataclysm.hurling.HurlingPinning;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

/**
 * Server-side packet handling for the scythe system: freezes pinned players
 * (body locked, clamped head) and protects thrown-scythe placeholder stacks
 * from being dropped, swapped, or moved via creative inventory packets.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class PinnedPlayerNetworkHandlerMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void cataclysm$freezePinnedPlayerBodyButAllowClampedHead(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (!HurlingPinning.isPlayerPinned(player)) return;

        HurledWeaponEntity pinningWeapon = HurlingPinning.getPinningWeapon(player);
        boolean groundPin = pinningWeapon != null && pinningWeapon.isGroundPin();

        Vec3d pinnedPosition = HurlingPinning.getPinnedPosition(player);
        if (pinnedPosition == null) pinnedPosition = player.getPos();

        float bodyYaw = HurlingPinning.getPinnedBodyYaw(player);
        float requestedYaw = packet.changesLook() ? packet.getYaw(player.getYaw()) : player.getYaw();
        float requestedPitch = packet.changesLook() ? packet.getPitch(player.getPitch()) : player.getPitch();
        float clampedYaw = HurlingPinning.clampPinnedHeadYaw(player, requestedYaw);
        float clampedPitch = HurlingPinning.clampPinnedHeadPitch(requestedPitch);

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(groundPin);
        player.setJumping(false);
        player.setNoGravity(true);
        player.noClip = true;
        player.refreshPositionAndAngles(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
        if (groundPin) {
            player.setPose(EntityPose.SWIMMING);
        }
        ci.cancel();
    }

    @Inject(method = "onPlayerInteractItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedItemUse(PlayerInteractItemC2SPacket packet, CallbackInfo ci) {
        if (HurlingPinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedBlockUse(PlayerInteractBlockC2SPacket packet, CallbackInfo ci) {
        if (HurlingPinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedEntityUse(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (HurlingPinning.isPlayerPinned(player)) {
            player.clearActiveItem();
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedPlayerActions(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (!HurlingPinning.isPlayerPinned(player)) return;

        PlayerActionC2SPacket.Action action = packet.getAction();
        if (action == PlayerActionC2SPacket.Action.DROP_ITEM || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS) {
            return;
        }

        player.clearActiveItem();
        ci.cancel();
    }

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventActionDroppingOrSwappingHurledWeaponPlaceholder(PlayerActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }

        PlayerActionC2SPacket.Action action = packet.getAction();
        boolean protectedAction = action == PlayerActionC2SPacket.Action.DROP_ITEM
                || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS
                || action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND;
        if (!protectedAction) {
            return;
        }

        if (!HurlingBackSlotHelper.isThrownDisabledStack(this.player.getMainHandStack())
                && !HurlingBackSlotHelper.isThrownDisabledStack(this.player.getOffHandStack())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    @Inject(method = "onCreativeInventoryAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventCreativeMovingHurledWeaponPlaceholder(CreativeInventoryActionC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        if (!HurlingBackSlotHelper.isThrownDisabledStack(packet.getItemStack()) && !cataclysm$slotContainsHurledWeaponPlaceholder(packet.getSlot())) {
            return;
        }

        if (this.player.currentScreenHandler != null) {
            this.player.currentScreenHandler.sendContentUpdates();
        }
        ci.cancel();
    }

    private boolean cataclysm$slotContainsHurledWeaponPlaceholder(int slotIndex) {
        if (this.player.currentScreenHandler == null) {
            return false;
        }
        if (slotIndex < 0 || slotIndex >= this.player.currentScreenHandler.slots.size()) {
            return false;
        }
        Slot slot = this.player.currentScreenHandler.getSlot(slotIndex);
        return HurlingBackSlotHelper.isThrownDisabledStack(slot.getStack());
    }
}
