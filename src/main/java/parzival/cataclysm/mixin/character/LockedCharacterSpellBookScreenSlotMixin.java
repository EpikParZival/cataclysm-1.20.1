package parzival.cataclysm.mixin.character;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

@Mixin(Slot.class)
public abstract class LockedCharacterSpellBookScreenSlotMixin {
    @Inject(method = "canTakeItems", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockTake(PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        Slot slot = (Slot) (Object) this;

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookScreenSlot(slot, player)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canInsert", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockInsert(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Slot slot = (Slot) (Object) this;

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookScreenSlot(slot)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "takeStack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockTakeStack(int amount, CallbackInfoReturnable<ItemStack> cir) {
        Slot slot = (Slot) (Object) this;

        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookScreenSlot(slot)
                && !CharacterSpellBookAssigner.isInternalBookMutation()) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
