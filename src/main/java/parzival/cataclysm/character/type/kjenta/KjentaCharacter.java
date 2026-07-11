package parzival.cataclysm.character.type.kjenta;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.KineticDeathProtection;
import parzival.cataclysm.character.type.kjenta.ability.Effects;
import parzival.cataclysm.character.type.kjenta.ability.MagicDamageReduction;

/**
 * Entry point for all Kjenta-specific character logic.
 *
 * <p>Kjenta carries permanent Resistance I and Strength I (see {@link Effects}),
 * takes half magic damage (see {@link MagicDamageReduction}), and can't be
 * killed outright by fall/kinetic damage (see {@link KineticDeathProtection}).</p>
 */
public final class KjentaCharacter {

    public static final String BOOK_KEY = "kjenta";

    private KjentaCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        MagicDamageReduction.register(KjentaCharacter::isOwner);
        KineticDeathProtection.register(KjentaCharacter::isOwner);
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

    // -------------------------------------------------------------------------
    // Predicates / helpers
    // -------------------------------------------------------------------------

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}
