package parzival.cataclysm.loyalty;

import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

public final class CataclysmLoyaltyTags {
    public static final TagKey<Item> LOYALTY_RETURNING_ITEMS = TagKey.of(
            RegistryKeys.ITEM,
            new Identifier(Cataclysm.MOD_ID, "loyalty_returning_items")
    );

    private CataclysmLoyaltyTags() {
    }
}
