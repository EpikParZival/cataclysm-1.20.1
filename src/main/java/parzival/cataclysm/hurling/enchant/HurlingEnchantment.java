package parzival.cataclysm.hurling.enchant;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentTarget;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import parzival.cataclysm.hurling.CataclysmHurlingTags;

public class HurlingEnchantment extends Enchantment {

    public HurlingEnchantment(Rarity weight, EquipmentSlot... slots) {
        super(weight, EnchantmentTarget.WEAPON, slots);
    }

    @Override
    public int getMaxLevel() {
        return 3;
    }

    @Override
    public boolean isAcceptableItem(ItemStack stack) {
        return stack.isIn(CataclysmHurlingTags.HURLING_WEAPONS);
    }
}
