package parzival.cataclysm.character.type.kjenta;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.power.PowerSlots;

/**
 * Entry point for all Kjenta-specific character logic.
 *
 * <p>Kjenta is a plain god: the full {@link GodAbility} set (permanent hidden
 * Resistance I + Strength I, half magic damage, kinetic death protection) and
 * nothing character-specific on top.</p>
 */
public final class KjentaCharacter {

    public static final String BOOK_KEY = "kjenta";

    private KjentaCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        GodAbility.register(KjentaCharacter::isOwner);
        // Chaos is purple. Nothing to tint yet; this is waiting for Kjenta's first power.
        PowerSlots.colour(BOOK_KEY, 0xC878FF);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Kjenta's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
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
