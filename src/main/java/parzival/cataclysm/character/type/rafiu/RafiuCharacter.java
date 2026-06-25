package parzival.cataclysm.character.type.rafiu;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.rafiu.ability.PillagerAura;
import parzival.cataclysm.character.type.rafiu.pillager_plus.PillagerPlusGlintTicking;
import parzival.cataclysm.character.type.rafiu.pillager_plus.PillagerPlusRegistry;

/**
 * Entry point for all Rafiu-specific character logic.
 *
 * <p>This class owns the two predicates that drive {@link PillagerAura}:</p>
 * <ul>
 *   <li><b>auraOwner</b> — only Rafiu herself (book equipped). Controls side-effects
 *       like Iron Golem aggro and trade penalties.</li>
 *   <li><b>protected</b> — Rafiu <em>or</em> any current Pillager Plus member.
 *       Controls damage blocking and mob-pacification for the wider protected group.</li>
 * </ul>
 *
 * <p>{@link PillagerAura} never imports anything from {@code pillager_plus} directly;
 * it only receives the two predicates injected here.</p>
 */
public final class RafiuCharacter {

    public static final String BOOK_KEY = "rafiu";

    private RafiuCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        PillagerAura.register(
                RafiuCharacter::isAuraOwner,
                RafiuCharacter::isProtected
        );
        PillagerPlusGlintTicking.register();
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Rafiu's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        // Keep Pillager Plus membership up-to-date from the book Rafiu is carrying.
        // updateFromBook is a no-op when the book is absent, so this is always safe.
        PillagerPlusRegistry.updateFromBook(player);
        PillagerAura.tick(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        PillagerAura.onUseEntity(player, entity);
    }

    // -------------------------------------------------------------------------
    // Predicates (private — only passed as method references to PillagerAura)
    // -------------------------------------------------------------------------

    /**
     * True only for Rafiu herself (the player with Rafiu's spellbook equipped).
     * Used for aura-owner-exclusive effects: Golem aggro, trade price surcharge.
     */
    private static boolean isAuraOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }

    /**
     * True for any player protected by the Pillager Plus system —
     * Rafiu herself OR any character listed in her Pillager Plus book.
     * Used for damage blocking and mob-pacification.
     */
    private static boolean isProtected(ServerPlayerEntity player) {
        return isAuraOwner(player) || PillagerPlusRegistry.hasPillagerPlus(player);
    }
}
