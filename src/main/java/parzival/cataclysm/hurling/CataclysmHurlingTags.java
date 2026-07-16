package parzival.cataclysm.hurling;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

public final class CataclysmHurlingTags {
    public static final TagKey<Item> HURLING_WEAPONS = TagKey.of(
            RegistryKeys.ITEM,
            new Identifier(Cataclysm.MOD_ID, "hurling_weapons")
    );

    /** Blocks a hurled weapon cuts straight through instead of hitting. */
    public static final TagKey<Block> HURLING_PASS_THROUGH = TagKey.of(
            RegistryKeys.BLOCK,
            new Identifier(Cataclysm.MOD_ID, "hurling_pass_through")
    );

    public static void init() {
    }

    private CataclysmHurlingTags() {
    }
}
