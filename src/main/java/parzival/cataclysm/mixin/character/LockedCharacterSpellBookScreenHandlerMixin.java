package parzival.cataclysm.mixin.character;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

@Mixin(ScreenHandler.class)
public abstract class LockedCharacterSpellBookScreenHandlerMixin {
    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockLockedCharacterBookSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (CharacterSpellBookAssigner.isInternalBookMutation()) {
            return;
        }

        ScreenHandler screenHandler = (ScreenHandler) (Object) this;
        if (slotIndex < 0 || slotIndex >= screenHandler.slots.size()) {
            return;
        }

        Slot slot = screenHandler.slots.get(slotIndex);
        if (CharacterSpellBookAssigner.shouldLockCharacterSpellBookScreenSlot(slot, player)) {
            ci.cancel();
        }
    }
}
