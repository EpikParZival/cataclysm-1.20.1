package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.ScythePinnedPlayerPersistence;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(PlayerEntity.class)
public abstract class PinnedPlayerEntityMixin {
    @Unique private boolean cataclysm$pinnedCached = false;
    @Unique private int cataclysm$pinnedCacheTicks = 0;

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMelee(Entity target, CallbackInfo ci) {
        if (cataclysm$isPinnedCached((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "attack",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemStack;postHit(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/entity/player/PlayerEntity;)V"
            ),
            require = 0
    )
    private void cataclysm$skipDisabledThrownScythePostHit(ItemStack stack, LivingEntity target, PlayerEntity attacker) {
        if (ScytheBackSlotHelper.isThrownDisabledStack(stack)
                || ScytheBackSlotHelper.isHoldingDisabledBackWeapon(attacker)
                || ScytheBackSlotHelper.isBackWeaponDisabled(attacker)) {
            return;
        }

        stack.postHit(target, attacker);
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockEntityInteract(Entity target, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (cataclysm$isPinnedCached((PlayerEntity) (Object) this)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$preventUseWhilePinnedAndRestoreReconnects(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;

        if (player instanceof ServerPlayerEntity serverPlayer) {
            ScythePinnedPlayerPersistence.handlePlayerTick(serverPlayer);
        }

        if (!cataclysm$isPinnedCached(player)) return;

        player.clearActiveItem();
        player.handSwinging = false;
        player.setSprinting(false);
        player.setSneaking(false);

        for (Hand hand : Hand.values()) {
            ItemStack stack = player.getStackInHand(hand);
            if (!stack.isEmpty()) {
                player.setStackInHand(hand, stack);
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$lockPinnedBodyButKeepHeadFree(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        ThrownScytheEntity scythe = ScythePinning.getPinnedScythe(player);
        if (scythe == null) {
            return;
        }

        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float headYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float pitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());

        player.setPitch(pitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = headYaw;
        player.prevHeadYaw = headYaw;
    }

    @Unique
    private boolean cataclysm$isPinnedCached(PlayerEntity player) {
        if (cataclysm$pinnedCacheTicks-- > 0) {
            return cataclysm$pinnedCached;
        }

        cataclysm$pinnedCached = ScythePinning.isPlayerPinned(player);
        cataclysm$pinnedCacheTicks = 1;
        return cataclysm$pinnedCached;
    }
}
