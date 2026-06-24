package parzival.cataclysm.mixin.scythe;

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
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ScreenHandler.class)
public abstract class ThrownScytheScreenDropProtectionMixin {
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
    private void cataclysm$preventMovingThrownScythePlaceholder(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (player == null) {
            return;
        }
        if (!cataclysm$touchesThrownScythePlaceholder(slotIndex, button, actionType, player)) {
            return;
        }

        this.sendContentUpdates();
        ci.cancel();
    }

    private boolean cataclysm$touchesThrownScythePlaceholder(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
        if (ScytheBackSlotHelper.isThrownDisabledStack(this.getCursorStack())) {
            return true;
        }

        if (slotIndex >= 0 && slotIndex < this.slots.size()) {
            Slot slot = this.getSlot(slotIndex);
            if (ScytheBackSlotHelper.isThrownDisabledStack(slot.getStack())) {
                return true;
            }
        }

        if (actionType == SlotActionType.SWAP && button >= 0 && button < player.getInventory().size()) {
            return ScytheBackSlotHelper.isThrownDisabledStack(player.getInventory().getStack(button));
        }

        return false;
    }
}
