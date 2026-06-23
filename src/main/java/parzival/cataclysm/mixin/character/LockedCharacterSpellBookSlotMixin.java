package parzival.cataclysm.mixin.character;

import dev.emi.trinkets.api.TrinketInventory;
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

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(inventory)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "removeStack(I)Lnet/minecraft/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockWholeRemoval(int slot, CallbackInfoReturnable<ItemStack> cir) {
        TrinketInventory inventory = (TrinketInventory) (Object) this;

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(inventory)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "setStack(ILnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockExternalSet(int slot, ItemStack stack, CallbackInfo ci) {
        TrinketInventory inventory = (TrinketInventory) (Object) this;

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookInventory(inventory)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            ci.cancel();
        }
    }
}
