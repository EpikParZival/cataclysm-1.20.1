package parzival.cataclysm.index;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.Blocks;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.grand.item.GerolsteinArmorMaterial;
import parzival.cataclysm.character.type.mackenzie.item.BloodsparkRodItem;
import parzival.cataclysm.character.type.scott.item.PhotodermCapsules;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.compat.arsenal.ArsenalBridge;
import parzival.cataclysm.item.CataclysmWeapons;

public class CataclysmItems {

//    public static final Item CATACLYSMIC_CORE = registerFormattedItem("cataclysmic_core", Formatting.AQUA);
    public static final Item POLLUM = registerFormattedItem("pollum", Formatting.DARK_BLUE);

    public static final Item BLOODSPARK_ROD = registerItem("bloodspark_rod", new BloodsparkRodItem(new FabricItemSettings().maxCount(1)));
//    public static final Item MALIGOLD_INGOT = registerSimpleItem("maligold_ingot");
    public static final Item CURSED_AMETHYST_SHARD = registerSimpleItem("cursed_amethyst_shard");

    // Milked out of a cow morph. Its own item rather than marked-up milk so that no recipe can
    // accept it — vanilla recipes match on the item and ignore NBT. Named and modelled as a plain
    // Milk Bucket on purpose; nothing about it should read as fake until you try to use it.
    public static final Item OBSCURIUM_DAGGER = registerItem("obscurium_dagger", new SwordItem(ToolMaterials.NETHERITE, 2, -2.0f, new FabricItemSettings()));
    public static final Item MALIGOLD_SCYTHE = registerItem("maligold_scythe", CataclysmWeapons.maligoldScythe(ToolMaterials.NETHERITE, 5, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item SPEAR_OF_DIVINITY = registerItem("spear_of_divinity", CataclysmWeapons.spearOfDivinity(ToolMaterials.NETHERITE, 5, -2.4f, new FabricItemSettings().maxCount(1)));

    // Grand's helms. Plain ArmorItems so they slot into the vanilla head slot; the 3D model
    // is drawn by a Fabric ArmorRenderer rather than an armour layer texture.
    public static final Item GEROLSTEIN_HELM = registerItem("gerolstein_helm",
            new ArmorItem(GerolsteinArmorMaterial.INSTANCE, ArmorItem.Type.HELMET, new FabricItemSettings().maxCount(1)));
    public static final Item GEROLSTEIN_FREIKORPS_HELM = registerItem("gerolstein_freikorps_helm",
            new ArmorItem(GerolsteinArmorMaterial.INSTANCE, ArmorItem.Type.HELMET, new FabricItemSettings().maxCount(1)));

    // Scott's sun allergy medicine: a belt trinket that stops Bewitchment's sun setting a vampire alight.
    public static final Item PHOTODERM_CAPSULES = registerItem("photoderm_capsules",
            new PhotodermCapsules(new FabricItemSettings().maxCount(1)));

    public static final Item WOODEN_SCYTHE = registerItem("wooden_scythe", CataclysmWeapons.scythe(ToolMaterials.WOOD, 11, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item STONE_SCYTHE = registerItem("stone_scythe", CataclysmWeapons.scythe(ToolMaterials.STONE, 11, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item IRON_SCYTHE = registerItem("iron_scythe", CataclysmWeapons.scythe(ToolMaterials.IRON, 11, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item GOLDEN_SCYTHE = registerItem("golden_scythe", CataclysmWeapons.scythe(ToolMaterials.GOLD, 11, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item DIAMOND_SCYTHE = registerItem("diamond_scythe", CataclysmWeapons.scythe(ToolMaterials.DIAMOND, 11, -2.4f, new FabricItemSettings().maxCount(1)));
    public static final Item NETHERITE_SCYTHE = registerItem("netherite_scythe", CataclysmWeapons.scythe(ToolMaterials.NETHERITE, 11, -2.4f, new FabricItemSettings().maxCount(1)));

    private static void IngredientTab(FabricItemGroupEntries entries) {
//        entries.addAfter(Items.NETHER_STAR, CATACLYSMIC_CORE);
          entries.addAfter(Items.NETHER_STAR, POLLUM);
//        entries.addAfter(Items.GOLD_INGOT, MALIGOLD_INGOT);
//        entries.addAfter(Items.AMETHYST_SHARD, CURSED_AMETHYST_SHARD);
    }

    private static void CombatTab(FabricItemGroupEntries entries) {
        // Beside Arsenal's own scythe and anchorblade where it is installed; at the end of the tab where not.
        if (ArsenalBackSlotCompat.present()) {
            ArsenalBridge.placeBesideArsenal(entries, MALIGOLD_SCYTHE, SPEAR_OF_DIVINITY);
        } else {
            entries.add(MALIGOLD_SCYTHE);
            entries.add(SPEAR_OF_DIVINITY);
        }
        entries.addAfter(CataclysmItems.MALIGOLD_SCYTHE, WOODEN_SCYTHE);
        entries.addAfter(CataclysmItems.WOODEN_SCYTHE, STONE_SCYTHE);
        entries.addAfter(CataclysmItems.STONE_SCYTHE, IRON_SCYTHE);
        entries.addAfter(CataclysmItems.IRON_SCYTHE, GOLDEN_SCYTHE);
        entries.addAfter(CataclysmItems.GOLDEN_SCYTHE, DIAMOND_SCYTHE);
        entries.addAfter(CataclysmItems.DIAMOND_SCYTHE, NETHERITE_SCYTHE);

//        entries.addBefore(Items.SHIELD, OBSCURIUM_DAGGER);
    }

    private static void RedstoneTab(FabricItemGroupEntries entries) {
        entries.addAfter(Blocks.REDSTONE_ORE, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK);
    }

    private static void NaturalTab(FabricItemGroupEntries entries) {
    }

    public static void registerCataclysmItems() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(CataclysmItems::IngredientTab);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(CataclysmItems::CombatTab);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(CataclysmItems::NaturalTab);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(CataclysmItems::RedstoneTab);
    }

    private static Item registerSimpleItem(String name) {
        return registerItem(name, new Item(new FabricItemSettings()));
    }

    private static Item registerFormattedItem(String name, Formatting formatting) {
        return registerItem(name, new Item(new FabricItemSettings()) {
            @Override
            public Text getName(ItemStack stack) {
                return Text.translatable(this.getTranslationKey(stack)).formatted(formatting);
            }
        });
    }

    private static Item registerItem(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(Cataclysm.MOD_ID, name), item);
    }
}
