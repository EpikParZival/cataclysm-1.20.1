package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(value = ThrownScytheEntity.class, remap = false)
public abstract class ThrownScytheBackSlotReturnMixin {
    @Shadow private boolean recalling;
    @Shadow private int returnHotbarSlot;

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, remap = true)
    private void cataclysm$returnDisabledScytheWithoutDuplicating(CallbackInfo ci) {
        if (!recalling) return;

        ThrownScytheEntity self = (ThrownScytheEntity) (Object) this;
        if (self.getWorld().isClient) return;

        Entity ownerEntity = self.getOwner();
        if (!(ownerEntity instanceof PlayerEntity owner)) return;

        double distance = owner.getEyePos().subtract(self.getPos()).length();
        if (distance >= 1.5D) return;

        ItemStack returningStack = self.getStack().copy();
        if (returningStack.isEmpty()) return;

        if (ScytheBackSlotHelper.isThrownDisabledStack(returningStack)) {
            boolean restoredOriginal = ScytheBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);

            if (!restoredOriginal) {
                ScytheBackSlotHelper.clearThrownMarker(returningStack);
                if (!owner.getInventory().insertStack(returningStack)) {
                    owner.dropItem(returningStack, false);
                }
            }

            self.getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1f, 1f);
            self.discard();
            ci.cancel();
        }
    }
}
