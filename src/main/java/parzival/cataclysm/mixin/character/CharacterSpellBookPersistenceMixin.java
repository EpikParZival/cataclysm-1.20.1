package parzival.cataclysm.mixin.character;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

@Mixin(PlayerInventory.class)
public abstract class CharacterSpellBookPersistenceMixin {
    @Inject(method = "dropAll", at = @At("HEAD"))
    private void cataclysm$keepCharacterSpellBook(CallbackInfo ci) {
        PlayerInventory inventory = (PlayerInventory) (Object) this;
        PlayerEntity player = inventory.player;

        if (player instanceof ServerPlayerEntity serverPlayer) {
            CharacterSpellBookAssigner.purgeAssignedBooks(serverPlayer);
        }
    }

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$deleteInventoryCopyInsteadOfDroppingIt(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        PlayerInventory inventory = (PlayerInventory) (Object) this;
        PlayerEntity player = inventory.player;
        ItemStack selectedStack = inventory.getMainHandStack();

        if (CharacterSpellBookAssigner.isAssignedCharacterBook(selectedStack, player)) {
            inventory.setStack(inventory.selectedSlot, ItemStack.EMPTY);
            inventory.markDirty();
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
