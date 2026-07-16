package parzival.cataclysm.mixin.hurling;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;

@Mixin(ScreenHandler.class)
public abstract class HurledWeaponScreenDropProtectionMixin {
    @Shadow
    @Final
    public DefaultedList<Slot> slots;

    @Shadow
    public abstract ItemStack getCursorStack();

    @Shadow
    public abstract Slot getSlot(int index);

    @Shadow
    public abstract void sendContentUpdates();

    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventMovingHurledWeaponPlaceholder(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (player == null) {
            return;
        }
        if (!cataclysm$touchesHurledWeaponPlaceholder(slotIndex, button, actionType, player)) {
            return;
        }

        this.sendContentUpdates();
        ci.cancel();
    }

    private boolean cataclysm$touchesHurledWeaponPlaceholder(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        if (HurlingBackSlotHelper.isThrownDisabledStack(this.getCursorStack())) {
            return true;
        }

        if (slotIndex >= 0 && slotIndex < this.slots.size()) {
            Slot slot = this.getSlot(slotIndex);
            if (HurlingBackSlotHelper.isThrownDisabledStack(slot.getStack())) {
                return true;
            }
        }

        if (actionType == SlotActionType.SWAP && button >= 0 && button < player.getInventory().size()) {
            return HurlingBackSlotHelper.isThrownDisabledStack(player.getInventory().getStack(button));
        }

        return false;
    }
}
