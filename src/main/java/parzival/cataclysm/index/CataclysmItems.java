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
import parzival.cataclysm.entity.SpearOfDivinityEntity;
import parzival.cataclysm.item.MaligoldScytheItem;
import parzival.cataclysm.item.SpearOfDivinityItem;


class PollumItem extends Item {
    public PollumItem(Settings settings) {
        super(settings);
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.translatable(this.getTranslationKey(stack)).formatted(Formatting.DARK_BLUE);
    }
}

class CataclysmicCoreItem extends Item {
    public CataclysmicCoreItem(Settings settings) {
        super(settings);
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.translatable(this.getTranslationKey(stack)).formatted(Formatting.AQUA);
    }
}

class MaligoldIngotItem extends Item {
    public MaligoldIngotItem(Settings settings) {
        super(settings);
    }
}

class FollyRedDyeItem extends Item {
    public FollyRedDyeItem(Settings settings) {
        super(settings);
    }
}

class ObscuriumDaggerItem extends SwordItem {
    public ObscuriumDaggerItem(Settings settings) {
        super(ToolMaterials.NETHERITE, 2, -2.0f, settings);
    }
}

    public class CataclysmItems {
        public static final Item CATACLYSMIC_CORE = registerItem("cataclysmic_core",
                new CataclysmicCoreItem(new FabricItemSettings()));
        public static final Item POLLUM = registerItem("pollum",
                new PollumItem(new FabricItemSettings()));
        public static final Item MALIGOLD_INGOT = registerItem("maligold_ingot",
                new MaligoldIngotItem(new FabricItemSettings()));
        public static final Item FOLLY_RED_DYE = registerItem("folly_red_dye",
                new FollyRedDyeItem(new FabricItemSettings()));
        public static final Item OBSCURIUM_DAGGER = registerItem("obscurium_dagger",
                new ObscuriumDaggerItem(new FabricItemSettings()));


        // Weapons
        public static final Item MALIGOLD_SCYTHE = registerItem("maligold_scythe",
                new MaligoldScytheItem(ToolMaterials.NETHERITE, 5, -2.4f,
                        new FabricItemSettings().maxCount(1)
                ) {
                    @Override
                    public Text getName(ItemStack stack) {
                        return Text.translatable(this.getTranslationKey(stack)).formatted(Formatting.GOLD);
                    }
                });

        public static final Item SPEAR_OF_DIVINITY = registerItem("spear_of_divinity",
                new SpearOfDivinityItem(ToolMaterials.NETHERITE, 5, -2.4f,
                        new FabricItemSettings().maxCount(1)
                ) {
                    @Override
                    public Text getName(ItemStack stack) {
                        return Text.translatable(this.getTranslationKey(stack)).formatted(Formatting.DARK_RED);
                    }
                });

        // Adds items to ingredient tab
        private static void IngredientTabItemGroup(FabricItemGroupEntries entries) {
            entries.addAfter(Items.NETHER_STAR, CATACLYSMIC_CORE);
            entries.addAfter(Items.NETHER_STAR, POLLUM);
            entries.addAfter(Items.GOLD_INGOT, MALIGOLD_INGOT);
            entries.addAfter(Items.RED_DYE, FOLLY_RED_DYE);
        }

        private static void NaturalTabItemGroup(FabricItemGroupEntries entries) {
        }

        // Adds items to combat tab
        private static void CombatTabItemGroup(FabricItemGroupEntries entries) {
            entries.addBefore(Items.SHIELD, MALIGOLD_SCYTHE);
            entries.addBefore(Items.SHIELD, SPEAR_OF_DIVINITY);
            entries.addBefore(Items.SHIELD, OBSCURIUM_DAGGER);
        }

        private static void RedstoneTabItemGroup(FabricItemGroupEntries entries) {
            entries.addAfter(Blocks.REDSTONE_ORE, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK);
        }

        public static void registerCataclysmItems() {
            ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(CataclysmItems::IngredientTabItemGroup);
            ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(CataclysmItems::CombatTabItemGroup);
            ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(CataclysmItems::NaturalTabItemGroup);
            ItemGroupEvents.modifyEntriesEvent(ItemGroups.REDSTONE).register(CataclysmItems::RedstoneTabItemGroup);
        }

        private static Item registerItem(String name, Item item) {
            return Registry.register(Registries.ITEM, new Identifier(Cataclysm.MOD_ID, name), item);
        }
    }

