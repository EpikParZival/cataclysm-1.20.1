package parzival.cataclysm.mixin.character;

import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

@Mixin(TrinketInventory.class)
public abstract class LockedCharacterSpellBookSlotMixin {
    @Inject(method = "removeStack(II)Lnet/minecraft/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockSplitRemoval(int slot, int amount, CallbackInfoReturnable<ItemStack> cir) {
        TrinketInventory inventory = (TrinketInventory) (Object) this;

        if (CharacterSpellBookAssigner.isInternalBookMutation()) {
            return;
        }

        if (isLockedAssignedBook(inventory, slot)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "removeStack(I)Lnet/minecraft/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockWholeRemoval(int slot, CallbackInfoReturnable<ItemStack> cir) {
        TrinketInventory inventory = (TrinketInventory) (Object) this;

        if (CharacterSpellBookAssigner.isInternalBookMutation()) {
            return;
        }

        if (isLockedAssignedBook(inventory, slot)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "setStack(ILnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockExternalSet(int slot, ItemStack stack, CallbackInfo ci) {
        TrinketInventory inventory = (TrinketInventory) (Object) this;

        if (CharacterSpellBookAssigner.isInternalBookMutation()) {
            return;
        }

        if (!CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(inventory)) {
            return;
        }

        if (slot < 0 || slot >= inventory.size()) {
            return;
        }

        Entity entity = inventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return;
        }

        ItemStack currentStack = inventory.getStack(slot);

        if (CharacterSpellBookAssigner.isAssignedCharacterBook(stack, player)) {
            return;
        }

        if (CharacterSpellBookAssigner.isAssignedCharacterBook(currentStack, player)) {
            ci.cancel();
        }
    }

    private boolean isLockedAssignedBook(TrinketInventory inventory, int slot) {
        if (!CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(inventory)) {
            return false;
        }

        if (slot < 0 || slot >= inventory.size()) {
            return false;
        }

        Entity entity = inventory.getComponent().getEntity();
        if (!(entity instanceof PlayerEntity player)) {
            return false;
        }

        return CharacterSpellBookAssigner.isAssignedCharacterBook(inventory.getStack(slot), player);
    }
}