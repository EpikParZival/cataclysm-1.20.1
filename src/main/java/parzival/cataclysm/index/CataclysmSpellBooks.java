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
                "parzival",
                "rafiu",
                "grand",
                "mackenzie",
                "valtr",
                "katya",
                "kjenta",
                "lucina",
                "ace",
                "axel",
                "scott",
                "alys",
                "yureh",
                "lavizrap"
        );

        for (var name : books) {
            SpellBooks.createAndRegister(
                    new Identifier(Cataclysm.MOD_ID, name),
                    CataclysmItemGroups.CATACLYSM_GROUP_KEY
            );
        }
    }
}