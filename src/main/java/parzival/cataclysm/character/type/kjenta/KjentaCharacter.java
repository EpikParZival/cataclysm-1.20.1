package parzival.cataclysm.character.type.kjenta;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.type.kjenta.ability.Effects;

/**
 * Entry point for all Kjenta-specific character logic.
 *
 * <p>Kjenta carries permanent Resistance I and Strength I (see {@link Effects}).</p>
 */
public final class KjentaCharacter {

    public static final String BOOK_KEY = "kjenta";

    private KjentaCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Kjenta's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        Effects.applyTo(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }
}
