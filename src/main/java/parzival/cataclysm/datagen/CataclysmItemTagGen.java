package parzival.cataclysm.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagProvider;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class CataclysmItemTagGen {} /* extends FabricTagProvider.ItemTagProvider {
    public CataclysmItemTagGen(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup registryLookup) {
        TagKey<Item> BIG_WEAPONS = TagKey.of(RegistryKeys.ITEM, new Identifier("arsenal", "big_weapons"));
        TagKey<Item> DISPLAYABLE = TagKey.of(RegistryKeys.ITEM, new Identifier("arsenal", "displayable"));

        List<ItemEntry> items = List.of(
                // Required
                required("cataclysm:maligold_scythe"),
                required("cataclysm:spear_of_divinity"),
                required("cataclysm:pollum"),
                required("minecraft:white_banner"),
                required("minecraft:light_gray_banner"),
                required("minecraft:gray_banner"),
                required("minecraft:black_banner"),
                required("minecraft:brown_banner"),
                required("minecraft:red_banner"),
                required("minecraft:orange_banner"),
                required("minecraft:yellow_banner"),
                required("minecraft:lime_banner"),
                required("minecraft:green_banner"),
                required("minecraft:cyan_banner"),
                required("minecraft:light_blue_banner"),
                required("minecraft:blue_banner"),
                required("minecraft:purple_banner"),
                required("minecraft:magenta_banner"),
                required("minecraft:pink_banner"),

                // Optional
                optional("malum:soul_stained_steel_scythe"),
                optional("malum:crude_scythe"),
                optional("malum:soul_stained_steel_sword"),
                optional("malum:soul_stained_steel_pickaxe"),
                optional("malum:soul_stained_steel_axe"),
                optional("malum:soul_stained_steel_shovel"),
                optional("malum:soul_stained_steel_hoe"),
                optional("malum:weight_of_worlds"),
                optional("malum:erosion_scepter"),
                optional("malum:mnemonic_hex_staff"),
                optional("malum:staff_of_the_auric_flame"),
                optional("malum:totemic_staff"),
                optional("malum:catalyst_lobber"),
                optional("malum:lamplighters_tongs"),
                optional("malum:tuning_fork"),
                optional("malum:tyrving"),
                optional("lilis_lucky_lures:spear"),
                optional("lilis_lucky_lures:fishing_net"),
                optional("immersive_weathering:ice_sickle"),
                optional("wildernature:blunderbuss"),
                optional("supplementaries:slingshot")
        );

        // Add all items to both tags
        var bigWeapons = getOrCreateTagBuilder(BIG_WEAPONS);
        var displayable = getOrCreateTagBuilder(DISPLAYABLE);

        for (ItemEntry entry : items) {
            if (entry.required) {
                bigWeapons.add(entry.id);
                displayable.add(entry.id);
            } else {
                bigWeapons.addOptional(entry.id);
                displayable.addOptional(entry.id);
            }
        }
    }

    // Mini-record to track required vs optional
    private record ItemEntry(Identifier id, boolean required) {}
    private static ItemEntry required(String id) {
        return new ItemEntry(new Identifier(id), true);
    }
    private static ItemEntry optional(String id) {
        return new ItemEntry(new Identifier(id), false);
    }
}
*/