package parzival.cataclysm.scythe;

import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

public final class CataclysmScytheTags {
    public static final TagKey<Item> HURLING_WEAPONS = TagKey.of(
            RegistryKeys.ITEM,
            new Identifier(Cataclysm.MOD_ID, "hurling_weapons")
    );

    public static void init() {
    }

    private CataclysmScytheTags() {
    }
}
