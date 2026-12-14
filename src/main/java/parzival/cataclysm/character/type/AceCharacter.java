package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.domain.base.piglin.LavaFireImmunity;
import parzival.cataclysm.character.build.domain.overlay.wither.NetherBuffs;
import parzival.cataclysm.character.build.domain.base.piglin.PiglinAura;
import parzival.cataclysm.character.build.domain.overlay.wither.WitherImmunity;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.base.piglin.PiglinDomain;
import parzival.cataclysm.character.build.domain.overlay.wither.WitherDomain;
import parzival.cataclysm.character.build.lineage.Lineage;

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

        // What Ace is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                .base(PiglinDomain.INSTANCE)
                .overlay(WitherDomain.INSTANCE)
                .lineage(new Lineage(
                        Lineage.Pantheon.NORSE,
                        Lineage.Origin.OTHERWORLD, "Possibly Muspelheim"))
                .build());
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
