package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(PlayerInventory.class)
public abstract class ThrownScytheDropProtectionMixin {
    @Shadow
    public int selectedSlot;

    @Shadow
    public abstract ItemStack getStack(int slot);

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventDroppingThrownScythePlaceholder(boolean entireStack, CallbackInfoReturnable<ItemStack> cir) {
        if (ScytheBackSlotHelper.isThrownDisabledStack(this.getStack(this.selectedSlot))) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}
