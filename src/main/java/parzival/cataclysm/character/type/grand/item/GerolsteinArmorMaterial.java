package parzival.cataclysm.character.type.grand.item;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/**
 * Material for the Gerolstein helms. Iron-tier, since they cost five iron.
 *
 * <p>The name deliberately does <b>not</b> correspond to any armour layer texture. Vanilla
 * would look for {@code textures/models/armor/gerolstein_layer_1.png} and fall back to the
 * missing-texture checkerboard on the body. These helms are drawn instead by a Fabric
 * {@code ArmorRenderer} registered in {@code GerolsteinHelmRenderer}, which replaces the
 * vanilla layer outright with the Blockbench model, so no layer texture is ever needed.</p>
 */
public enum GerolsteinArmorMaterial implements ArmorMaterial {
    INSTANCE;

    @Override
    public int getDurability(ArmorItem.Type type) {
        return 165;
    }

    @Override
    public int getProtection(ArmorItem.Type type) {
        return type == ArmorItem.Type.HELMET ? 2 : 0;
    }

    @Override
    public int getEnchantability() {
        return 9;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SoundEvents.ITEM_ARMOR_EQUIP_IRON;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.ofItems(Items.IRON_INGOT);
    }

    @Override
    public String getName() {
        return "gerolstein";
    }

    @Override
    public float getToughness() {
        return 0.0F;
    }

    @Override
    public float getKnockbackResistance() {
        return 0.0F;
    }
}
