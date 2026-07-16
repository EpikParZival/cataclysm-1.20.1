package parzival.cataclysm.mixin.hurling;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;

@Mixin(ItemStack.class)
public abstract class DisabledHurledWeaponItemStackMixin {
    @Inject(method = "getAttributeModifiers", at = @At("HEAD"), cancellable = true)
    private void cataclysm$disableHurledWeaponWeaponStats(
            EquipmentSlot slot,
            CallbackInfoReturnable<Multimap<EntityAttribute, EntityAttributeModifier>> cir
    ) {
        if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)
                && HurlingBackSlotHelper.isThrownDisabledStack((ItemStack) (Object) this)) {
            cir.setReturnValue(ImmutableMultimap.of());
        }
    }

    @Inject(method = "postHit", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$disableHitEffectsWhileScytheIsThrown(LivingEntity target, PlayerEntity attacker, CallbackInfo ci) {
        if (HurlingBackSlotHelper.isThrownDisabledStack((ItemStack) (Object) this)
                || HurlingBackSlotHelper.isHoldingDisabledBackWeapon(attacker)
                || HurlingBackSlotHelper.isBackWeaponDisabled(attacker)) {
            ci.cancel();
        }
    }
}
