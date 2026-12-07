package parzival.cataclysm.character.type.illager;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.illager.ability.PillagerAura;
import parzival.cataclysm.character.type.illager.pillager_plus.PillagerPlusGlintTicking;
import parzival.cataclysm.character.type.illager.pillager_plus.PillagerPlusRegistry;

/**
 * Entry point for all Rafiu-specific character logic.
 *
 * <p>This class owns the single predicate that drives {@link PillagerAura}:
 * <b>protected</b> — Rafiu herself <em>or</em> any current Pillager Plus member.
 * Every aura effect (damage blocking, mob-pacification, Golem aggro, villager fear,
 * trade penalties) targets this group.</p>
 *
 * <p>{@link PillagerAura} never imports anything from {@code pillager_plus} directly;
 * it only receives the predicate injected here.</p>
 */
public final class IllagerCharacter {

    /**
     * The key everything matches on, which is not this class's name.
     *
     * <p>"illager" rather than "rafiu" because that is what the book's item, model, texture and
     * translation are already registered as. The class and its package keep the character's own name;
     * only the key answers to the item. See {@code CharacterSpellBookRegistry} for the rule.</p>
     */
    public static final String BOOK_KEY = "illager";

    private IllagerCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        parzival.cataclysm.character.type.illager.rts.RtsEngine.register();
        parzival.cataclysm.character.type.illager.raid.SeekHornRaid.register();
        parzival.cataclysm.character.type.illager.ability.RavagerRiding.register();
        parzival.cataclysm.character.type.illager.raid.BeastTamer.register();
        parzival.cataclysm.character.type.illager.raid.Duskbinder.init();
        parzival.cataclysm.character.type.illager.raid.WardTotemEntity.register();
        parzival.cataclysm.character.type.illager.raid.RaidCaptains.register();
        parzival.cataclysm.character.type.illager.raid.IllusionerCaptain.register();
        PillagerAura.register(IllagerCharacter::isProtected);
        PillagerPlusGlintTicking.register(IllagerCharacter::isAuraOwner);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Rafiu's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        // Keep Pillager Plus membership up-to-date from the book Rafiu is carrying.
        // tickFromBook rate-limits the scan itself, and is a no-op when the book is
        // absent, so this is always safe.
        PillagerPlusRegistry.tickFromBook(player);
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
     */
    private static boolean isAuraOwner(ServerPlayerEntity player) {
        return IllagerBook.isWearing(player);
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
