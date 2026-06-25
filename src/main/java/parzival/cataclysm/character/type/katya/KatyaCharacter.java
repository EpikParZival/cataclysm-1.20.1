package parzival.cataclysm.character.type.katya;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.type.katya.ability.Tanker;

/**
 * Entry point for all Katya-specific character logic.
 *
 * <p>Katya is a tank: permanent Resistance I plus a movement penalty that feels
 * like Slowness I without the FOV-driven screen-sink (see {@link Tanker}).</p>
 */
public final class KatyaCharacter {

    public static final String BOOK_KEY = "katya";

    private KatyaCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Katya's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        Tanker.applyTo(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }
}
