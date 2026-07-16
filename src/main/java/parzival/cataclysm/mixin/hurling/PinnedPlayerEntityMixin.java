package parzival.cataclysm.mixin.hurling;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.hurling.HurlingPinnedPlayerPersistence;
import parzival.cataclysm.hurling.HurlingPinning;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

@Mixin(PlayerEntity.class)
public abstract class PinnedPlayerEntityMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMelee(Entity target, CallbackInfo ci) {
        if (HurlingPinning.isPlayerPinned((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockEntityInteract(Entity target, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (HurlingPinning.isPlayerPinned((PlayerEntity) (Object) this)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$preventUseWhilePinnedAndRestoreReconnects(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;

        if (player instanceof ServerPlayerEntity serverPlayer) {
            HurlingPinnedPlayerPersistence.handlePlayerTick(serverPlayer);
        }

        if (!HurlingPinning.isPlayerPinned(player)) return;

        player.clearActiveItem();
        player.handSwinging = false;
        player.setSprinting(false);
        player.setSneaking(false);

        // Do NOT write the held stacks back into the inventory here: while an
        // Arsenal back weapon is drawn, getStackInHand() returns the back-slot
        // stack, and writing it to the hand would clone it over the selected
        // hotbar slot (deleting whatever was there).
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$lockPinnedBodyButKeepHeadFree(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        HurledWeaponEntity scythe = HurlingPinning.getPinningWeapon(player);
        if (scythe == null) {
            return;
        }

        float bodyYaw = HurlingPinning.getPinnedBodyYaw(player);
        float headYaw = HurlingPinning.clampPinnedHeadYaw(player, player.getYaw());
        float pitch = HurlingPinning.clampPinnedHeadPitch(player.getPitch());

        player.setPitch(pitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = headYaw;
        player.prevHeadYaw = headYaw;

        // Ground pins keep the target flat in the crawl pose, overriding the
        // pose vanilla recomputed earlier in this tick.
        if (scythe.isGroundPin()) {
            player.setSwimming(true);
            player.setPose(net.minecraft.entity.EntityPose.SWIMMING);
        }
    }
}
