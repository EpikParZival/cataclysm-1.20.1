package parzival.cataclysm.character.type.valtr;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.valtr.ability.MagicProtection;
import parzival.cataclysm.character.type.valtr.ability.SpiderWeakness;

/**
 * Entry point for all Valtr-specific character logic.
 *
 * <p>Valtr is immune to magic damage (see {@link MagicProtection}) but is sapped by
 * Weakness and Slowness near spiders (see {@link SpiderWeakness}).</p>
 */
public final class ValtrCharacter {

    public static final String BOOK_KEY = "valtr";

    private ValtrCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        MagicProtection.register(ValtrCharacter::isOwner);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Valtr's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        SpiderWeakness.applyTo(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    // -------------------------------------------------------------------------
    // Predicates / helpers
    // -------------------------------------------------------------------------

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}
