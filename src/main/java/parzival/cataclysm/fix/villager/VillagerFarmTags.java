package parzival.cataclysm.fix.villager;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * The single tag that drives every villager farming extension in this package.
 *
 * <p>Vanilla hardcodes what a villager will touch in several unrelated places — a fixed
 * {@code GATHERABLE_ITEMS} set for picking things up, a fixed food-value map for sharing, and a
 * hardcoded seed if-chain for replanting. None of them are data-driven, which is why modded crops
 * like flax and oat are invisible to villagers no matter what the mod does.</p>
 *
 * <p>This tag is the one place to list a crop and have every supported behaviour pick it up. See
 * {@code data/cataclysm/tags/items/villager_shareable_food.json}.</p>
 *
 * <p><b>Mark every modded entry {@code "required": false}.</b> A tag that references something
 * absent does not skip that entry — the whole tag fails to load and resolves empty, silently
 * disabling all of this with one line in the log.</p>
 */
public final class VillagerFarmTags {

    private static final String TAG_PATH = "villager_shareable_food";

    /** Items villagers treat as farm produce: pick up, carry, and hand off. */
    public static final TagKey<Item> FARM_PRODUCE =
            TagKey.of(RegistryKeys.ITEM, new Identifier(Cataclysm.MOD_ID, TAG_PATH));

    private VillagerFarmTags() {
    }

    public static boolean isFarmProduce(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(FARM_PRODUCE);
    }
}
