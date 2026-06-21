package parzival.cataclysm.mixin.scythe;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ItemStack.class)
public abstract class DisabledThrownScytheAttributeMixin {
    @Inject(method = "getAttributeModifiers", at = @At("HEAD"), cancellable = true)
    private void cataclysm$disableThrownScytheWeaponStats(EquipmentSlot slot, CallbackInfoReturnable<Multimap<EntityAttribute, EntityAttributeModifier>> cir) {
        if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)
                && ScytheBackSlotHelper.isThrownDisabledStack((ItemStack) (Object) this)) {
            cir.setReturnValue(ImmutableMultimap.of());
        }
    }
}
