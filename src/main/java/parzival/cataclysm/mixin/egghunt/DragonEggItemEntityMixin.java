package parzival.cataclysm.mixin.egghunt;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.egghunt.events.DragonEggTracker;

@Mixin(ItemEntity.class)
public abstract class DragonEggItemEntityMixin {
    @Shadow
    public abstract void setNeverDespawn();

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void egghunt$preventDragonEggDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ItemEntity self = (ItemEntity) (Object) this;
        ItemStack stack = self.getStack();

        if (stack.isOf(Items.DRAGON_EGG)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void egghunt$keepDragonEggAliveAndTracked(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;

        // containsDragonEgg walks container NBT recursively; doing that every
        // tick for every dropped item adds up, so only re-check once a second.
        if (self.age % 20 != 0) {
            return;
        }

        ItemStack stack = self.getStack();

        if (DragonEggTracker.containsDragonEgg(stack)) {
            setNeverDespawn();
            DragonEggTracker.updateDroppedEgg(self);
        } else if (DragonEggTracker.isDroppedEggTracked(self)) {
            DragonEggTracker.untrackDroppedEgg(self);
        }
    }

    @Inject(method = "onPlayerCollision", at = @At("TAIL"))
    private void egghunt$dirtyAfterPickup(PlayerEntity player, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;

        if (DragonEggTracker.containsDragonEgg(self.getStack()) || DragonEggTracker.isDroppedEggTracked(self)) {
            DragonEggTracker.updateDroppedEgg(self);
        }
    }
}
