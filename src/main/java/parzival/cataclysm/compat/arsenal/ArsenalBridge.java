package parzival.cataclysm.compat.arsenal;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import dev.doctor4t.arsenal.index.ArsenalItems;
import dev.doctor4t.arsenal.item.ScytheItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;
import parzival.cataclysm.character.type.grand.item.SpearOfDivinityItem;
import parzival.cataclysm.character.type.parzival.cursed_phoenix.item.MaligoldScytheItem;

/**
 * Everything outside the mixins that names an Arsenal class, in one place, so it can only be loaded where
 * Arsenal is (2026-10-21: Arsenal is no longer required, and still works with us when it is there). Only
 * ever called behind {@code ArsenalBackSlotCompat.present()}: the back slot through
 * {@code ArsenalBackSlotCompat}, the weapons through {@code CataclysmWeapons}.
 */
public final class ArsenalBridge {

    private ArsenalBridge() {
    }

    // The back slot.

    public static boolean hasBackSlot(PlayerEntity player) {
        return ArsenalComponents.BACK_WEAPON_COMPONENT.isProvidedBy(player);
    }

    /** What is on the back, the very stack (not a copy): the helpers mark it and put it back. */
    public static ItemStack backWeapon(PlayerEntity player) {
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).getBackWeapon();
    }

    public static boolean holdingBackWeapon(PlayerEntity player) {
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static void setBackWeapon(PlayerEntity player, ItemStack stack) {
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(stack);
    }

    // The weapons, as Arsenal's own kinds.

    public static Item scythe(ToolMaterial material, float damage, float speed, Item.Settings settings) {
        return new ScytheItem(material, damage, speed, settings);
    }

    public static Item maligoldScythe(ToolMaterial material, int damage, float speed, Item.Settings settings) {
        return new MaligoldScytheItem(material, damage, speed, settings);
    }

    public static Item spearOfDivinity(ToolMaterial material, int damage, float speed, Item.Settings settings) {
        return new SpearOfDivinityItem(material, damage, speed, settings);
    }

    /** The Maligold Scythe beside Arsenal's scythe in the combat tab, the Spear of Divinity beside its anchorblade. */
    public static void placeBesideArsenal(FabricItemGroupEntries entries, Item maligoldScythe, Item spearOfDivinity) {
        entries.addAfter(ArsenalItems.SCYTHE, maligoldScythe);
        entries.addAfter(ArsenalItems.ANCHORBLADE, spearOfDivinity);
    }
}
