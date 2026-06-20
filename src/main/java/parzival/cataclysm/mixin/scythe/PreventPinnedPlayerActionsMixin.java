package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(PlayerEntity.class)
public abstract class PreventPinnedPlayerActionsMixin {

    @Unique private boolean cataclysm$pinnedCached = false;
    @Unique private int cataclysm$pinnedCacheTicks = 0;

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMelee(Entity target, CallbackInfo ci) {
        if (cataclysm$isPinnedCached((PlayerEntity)(Object)this)) {
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockEntityInteract(Entity target, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (cataclysm$isPinnedCached((PlayerEntity)(Object)this)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$preventUseWhilePinned(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity)(Object)this;
        if (player.getWorld().isClient) return;
        if (!cataclysm$isPinnedCached(player)) return;

        player.clearActiveItem();
        player.handSwinging = false;
        player.setSprinting(false);
        player.setSneaking(false);

        for (Hand hand : Hand.values()) {
            ItemStack stack = player.getStackInHand(hand);
            if (!stack.isEmpty()) player.setStackInHand(hand, stack);
        }
    }

    @Unique
    private boolean cataclysm$isPinnedCached(PlayerEntity player) {
        if (player.getWorld().isClient) return false;

        if (cataclysm$pinnedCacheTicks-- > 0) {
            return cataclysm$pinnedCached;
        }

        cataclysm$pinnedCached = ScythePinning.isPlayerPinned(player);
        cataclysm$pinnedCacheTicks = 2;
        return cataclysm$pinnedCached;
    }
}
