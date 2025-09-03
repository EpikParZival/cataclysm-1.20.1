package parzival.cataclysm.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.entity.ThrownScytheEntity;

@Mixin(PlayerEntity.class)
public abstract class PreventPinnedPlayerActionsMixin {

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockMelee(Entity target, CallbackInfo ci) {
        if (isPinned((PlayerEntity)(Object)this)) {
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockEntityInteract(Entity target, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (isPinned((PlayerEntity)(Object)this)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$preventHandUse(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity)(Object)this;
        if (isPinned(player)) {
            player.handSwinging = false;
            player.clearActiveItem();

            for (Hand hand : Hand.values()) {
                ItemStack stack = player.getStackInHand(hand);
                if (!stack.isEmpty()) player.setStackInHand(hand, stack); // refresh
            }
        }
    }

    private boolean isPinned(PlayerEntity player) {
        World world = player.getWorld();
        for (ThrownScytheEntity scythe : world.getEntitiesByClass(ThrownScytheEntity.class, player.getBoundingBox(), Entity::isAlive)) {
            if (scythe.isPlayerPinned(player)) return true;
        }
        return false;
    }
}
