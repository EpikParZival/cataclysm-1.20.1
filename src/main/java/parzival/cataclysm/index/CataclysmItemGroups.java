package parzival.cataclysm.index;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

public class CataclysmItemGroups {
    public static final RegistryKey<ItemGroup> CATACLYSM_GROUP_KEY =
            RegistryKey.of(Registries.ITEM_GROUP.getKey(), new Identifier(Cataclysm.MOD_ID, "cataclysm"));

    public static final ItemGroup CATACLYSM_GROUP = Registry.register(
            Registries.ITEM_GROUP,
            CATACLYSM_GROUP_KEY,
            FabricItemGroup.builder()
                    .displayName(Text.translatable("itemgroup.cataclysm"))
                    .icon(() -> new ItemStack(Items.DRAGON_EGG))
                    .entries((displayContext, entries) -> {
                        // Items
                //        entries.add(CataclysmItems.CATACLYSMIC_CORE);
                        entries.add(CataclysmItems.POLLUM);
                //        entries.add(CataclysmItems.MALIGOLD_INGOT);
                        entries.add(CataclysmItems.PHOTODERM_CAPSULES);

                        // Weapons
                //        entries.add(CataclysmItems.MALIGOLD_SCYTHE);
                //        entries.add(CataclysmItems.SPEAR_OF_DIVINITY);
                //        entries.add(CataclysmItems.OBSCURIUM_DAGGER);
                //        entries.add(CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK);
                        entries.add(Items.DRAGON_EGG);

                        // Blocks
                  //      entries.add(CataclysmBlocks.MALIGILDED_DEEPSLATE);
                  //      entries.add(CataclysmBlocks.COBBLED_MALIGILDED_DEEPSLATE);
                  //      entries.add(CataclysmBlocks.MALIGILDED_DEEPSLATE_BRICKS);
                  //      entries.add(CataclysmBlocks.POLISHED_MALIGILDED_DEEPSLATE);
                  //      entries.add(CataclysmBlocks.MALIGILDED_DEEPSLATE_TILES);
                  //      entries.add(CataclysmBlocks.CHISELED_MALIGILDED_DEEPSLATE);
                  //      entries.add(CataclysmBlocks.REINFORCED_MALIGILDED_DEEPSLATE);
                  //      entries.add(CataclysmBlocks.CRACKED_MALIGILDED_DEEPSLATE_BRICKS);
                  //      entries.add(CataclysmBlocks.CRACKED_MALIGILDED_DEEPSLATE_TILES);
                  //      entries.add(CataclysmBlocks.CURSED_AMETHYST_BLOCK);
                  //      entries.add(CataclysmBlocks.BUDDING_CURSED_AMETHYST);
                  //      entries.add(CataclysmBlocks.SMALL_CURSED_AMETHYST_BUD);
                  //      entries.add(CataclysmBlocks.MEDIUM_CURSED_AMETHYST_BUD);
                  //      entries.add(CataclysmBlocks.LARGE_CURSED_AMETHYST_BUD);
                  //      entries.add(CataclysmBlocks.CURSED_AMETHYST_CLUSTER);
                  //      entries.add(CataclysmItems.CURSED_AMETHYST_SHARD);
                  //      entries.add(CataclysmBlocks.MYRTLES_FOLLY);
                     //   entries.add(ModBlocks.CATACLYSM_BLOCK_DEFAULT_ONE);


                    }).build());


    public static void registerModItemGroups() {
    }
}