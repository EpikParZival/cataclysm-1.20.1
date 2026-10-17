package parzival.cataclysm.index;

import net.minecraft.util.Identifier;
import net.spell_engine.api.item.trinket.SpellBooks;
import parzival.cataclysm.Cataclysm;

import java.util.List;

public final class CataclysmSpellBooks {
    private CataclysmSpellBooks() {
    }

    public static void register() {
        var books = List.of(
                "character/parzival",
                "character/illager",
                "character/grand",
                "character/mackenzie",
                "character/valtr",
                "character/katya",
                "character/kjenta",
                "character/lucina",
                "character/ace",
                "character/axel",
                "character/scott",
                "character/yurehhh",
                "character/wett",
        //        "character/crow",
                "character/lavizrap"
        );

        for (var name : books) {
            SpellBooks.createAndRegister(
                    new Identifier(Cataclysm.MOD_ID, name),
                    CataclysmItemGroups.CATACLYSM_GROUP_KEY
            );
        }
    }
}