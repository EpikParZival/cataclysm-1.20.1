package parzival.cataclysm.index;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.spell_engine.fabric.compat.trinkets.SpellBookTrinketItem;
import net.spell_engine.fx.SpellEngineSounds;
import parzival.cataclysm.Cataclysm;

import java.util.ArrayList;
import java.util.List;

/**
 * Each character's book: what {@code CharacterSpellBookAssigner} binds into the player's spell book slot,
 * and what every character ability checks for. Spell books of Spell Engine's own kind, worn in its
 * {@code spell}/{@code book} trinket slot (the {@code spell_engine:spell_books} item tag lets them in), and
 * empty: a character's powers live on hotbar slots ({@code PowerSlots}), not in the book.
 *
 * <p>Registered under the ids Spell Engine 0.15's {@code SpellBooks.createAndRegister} gave them,
 * {@code cataclysm:character/<key>_spell_book}, so every book already out there is still one (Spell
 * Engine 1.10, 2026-10-21, has one universal book of its own and no such helper).</p>
 */
public final class CataclysmSpellBooks {
    private CataclysmSpellBooks() {
    }

    public static void register() {
        var books = List.of(
                "parzival",
                "illager",
                "grand",
                "mackenzie",
                "valtr",
                "katya",
                "kjenta",
                "lucina",
                "ace",
                "axel",
                "scott",
                "yurehhh",
                "wett",
        //        "crow",
                "lavizrap"
        );

        List<Item> registered = new ArrayList<>();
        for (var name : books) {
            Item book = new SpellBookTrinketItem(new Item.Settings().maxCount(1), SpellEngineSounds.SPELLBOOK_EQUIP.soundEvent());
            registered.add(Registry.register(Registries.ITEM, new Identifier(Cataclysm.MOD_ID, "character/" + name + "_spell_book"), book));
        }
        ItemGroupEvents.modifyEntriesEvent(CataclysmItemGroups.CATACLYSM_GROUP_KEY).register(entries -> registered.forEach(entries::add));
    }
}
