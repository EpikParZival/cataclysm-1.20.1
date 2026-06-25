package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@SuppressWarnings({
        "UnresolvedMixinReference",
        "InvalidInjectorMethodSignature",
        "MixinAnnotationTarget"
})
@Mixin(value = ThrownScytheEntity.class, priority = 1500, remap = false)
public abstract class ThrownScytheReturnSoundMixin {
    @Shadow private boolean recalling;
    @Shadow private int returnHotbarSlot;

    @Dynamic
    @Inject(method = "startRecall", at = @At("HEAD"), require = 0, remap = false)
    private void cataclysm$playRecallSoundWhenRecallStarts(CallbackInfo ci) {
        if (recalling) {
            return;
        }

        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) {
            return;
        }

        scythe.getWorld().playSound(
                null,
                scythe.getX(),
                scythe.getY(),
                scythe.getZ(),
                SoundEvents.ITEM_TRIDENT_RETURN,
                SoundCategory.PLAYERS,
                1.0F,
                1.0F
        );
    }

    @Dynamic
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cataclysm$returnDisabledScytheWithPickupSound(CallbackInfo ci) {
        if (!recalling) {
            return;
        }

        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) {
            return;
        }

        Entity ownerEntity = scythe.getOwner();
        if (!(ownerEntity instanceof PlayerEntity owner)) {
            return;
        }

        double distance = owner.getEyePos().subtract(scythe.getPos()).length();
        if (distance >= 1.5D) {
            return;
        }

        ItemStack returningStack = scythe.getStack().copy();
        if (returningStack.isEmpty() || !ScytheBackSlotHelper.isThrownDisabledStack(returningStack)) {
            return;
        }

        boolean restoredOriginal = ScytheBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);
        if (!restoredOriginal) {
            ScytheBackSlotHelper.clearThrownMarker(returningStack);
            if (!owner.getInventory().insertStack(returningStack)) {
                owner.dropItem(returningStack, false);
            }
        }

        scythe.getWorld().playSound(
                null,
                owner.getX(),
                owner.getY(),
                owner.getZ(),
                SoundEvents.ENTITY_ITEM_PICKUP,
                SoundCategory.PLAYERS,
                0.2F,
                2.0F
        );

        scythe.discard();
        ci.cancel();
    }
}
