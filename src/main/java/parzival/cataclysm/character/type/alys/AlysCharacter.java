package parzival.cataclysm.character.type.alys;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.alys.ability.MagicProtection;

/**
 * Entry point for all Alys-specific character logic.
 *
 * <p>Alys is immune to magic damage (see {@link MagicProtection}).</p>
 */
public final class AlysCharacter {

    public static final String BOOK_KEY = "alys";

    private AlysCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        MagicProtection.register(AlysCharacter::isOwner);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Alys's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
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
