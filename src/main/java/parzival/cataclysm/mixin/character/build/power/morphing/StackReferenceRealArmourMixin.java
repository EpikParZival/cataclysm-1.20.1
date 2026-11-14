package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.morphing.MorphEquipmentSync;

/**
 * An entity's equipment slot as a stack reference reads what is really worn.
 *
 * <p>{@code StackReference.of(LivingEntity, EquipmentSlot)} is the anonymous class behind
 * {@code armor.head}…{@code armor.feet} in {@code /item}. {@code /item modify} reads the slot, changes a
 * copy and writes it back, so under a disguise it wrote a modified copy of the borrowed piece over the
 * wearer's own; {@code /item replace … from entity … armor.chest} copied the borrowed piece out into a real
 * slot. See {@link PlayerEntityMorphEquipmentMixin}.</p>
 */
@Mixin(targets = "net.minecraft.inventory.StackReference$3")
public abstract class StackReferenceRealArmourMixin {

    @Redirect(method = "get",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;getEquippedStack(Lnet/minecraft/entity/EquipmentSlot;)Lnet/minecraft/item/ItemStack;"))
    private ItemStack cataclysm$realArmour(LivingEntity entity, EquipmentSlot slot) {
        return MorphEquipmentSync.underneath(entity, slot);
    }
}
