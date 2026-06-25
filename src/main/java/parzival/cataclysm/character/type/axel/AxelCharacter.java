package parzival.cataclysm.character.type.axel;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.axel.ability.FireDamage;
import parzival.cataclysm.character.type.axel.ability.IceProtection;

/**
 * Entry point for all Axel-specific character logic.
 *
 * <p>Axel is immune to freezing/cold damage but takes a little extra damage
 * from fire (see {@link IceProtection} and {@link FireDamage}).</p>
 */
public final class AxelCharacter {

    public static final String BOOK_KEY = "axel";

    private AxelCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        FireDamage.register(AxelCharacter::isOwner);
        IceProtection.register(AxelCharacter::isOwner);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Axel's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        IceProtection.applyTo(player);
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
