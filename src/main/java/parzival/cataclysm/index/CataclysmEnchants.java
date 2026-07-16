package parzival.cataclysm.index;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import parzival.cataclysm.hurling.enchant.HurlingEnchantment;

public class CataclysmEnchants {

    public static final Enchantment HURLING = Registry.register(
            Registries.ENCHANTMENT,
            new Identifier("cataclysm", "hurling"),
            new HurlingEnchantment(Enchantment.Rarity.RARE, EquipmentSlot.MAINHAND)
    );

    public static void registerEnchants() {
    }
}
