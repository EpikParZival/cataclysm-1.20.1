package parzival.cataclysm.character.type.ace;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.type.ace.ability.LavaFireImmunity;
import parzival.cataclysm.character.type.ace.ability.NetherBuffs;
import parzival.cataclysm.character.type.ace.ability.PiglinAura;
import parzival.cataclysm.character.type.ace.ability.WitherImmunity;

/**
 * Entry point for all Ace-specific character logic.
 *
 * <p>Ace is immune to fire/lava and the Wither effect, nether mobs (Piglins,
 * Piglin Brutes, Hoglins, Blazes, Magma Cubes, Ghasts, and every undead mob
 * short of the Wither itself) refuse to fight him, and he carries permanent
 * Strength II / Resistance II / Regeneration I while in the Nether — all
 * hidden from the HUD.</p>
 */
public final class AceCharacter {

    public static final String BOOK_KEY = "ace";

    private AceCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        LavaFireImmunity.register(AceCharacter::isOwner);
        PiglinAura.register(AceCharacter::isOwner);
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Ace's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        LavaFireImmunity.applyTo(player);
        WitherImmunity.applyTo(player);
        NetherBuffs.applyTo(player);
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
