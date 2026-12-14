package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.domain.base.elf.ElfDomain;
import parzival.cataclysm.character.build.domain.overlay.mage.MagicProtection;
import parzival.cataclysm.character.build.lineage.Lineage;
import parzival.cataclysm.character.build.trait.arachnophobia.SpiderWeakness;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.mage.MageDomain;
import parzival.cataclysm.character.build.trait.arachnophobia.ArachnophobiaTrait;

/**
 * Entry point for all Valtr-specific character logic.
 *
 * <p>Valtr is immune to magic damage (see {@link MagicProtection}) but is sapped by
 * Weakness and Slowness near spiders (see {@link SpiderWeakness}).</p>
 */
public final class ValtrCharacter {

    public static final String BOOK_KEY = "valtr";

    private ValtrCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        MagicProtection.register(ValtrCharacter::isOwner);

        // What Valtr is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                .base(ElfDomain.INSTANCE)
                .overlay(MageDomain.INSTANCE)
                // A mage's domain wakes up with arcane essence manifesting: nobody is born one.
                .lineage(new Lineage(
                        Lineage.Pantheon.NORSE,
                        Lineage.Origin.TERRA, "Norse Worship Elf"))
                .essence(parzival.cataclysm.character.build.essence.Essence.of(
                        parzival.cataclysm.character.build.essence.Essence.Kind.ARCANE,
                        parzival.cataclysm.character.build.essence.Essence.Level.MANIFESTED))
                .trait(ArachnophobiaTrait.INSTANCE)
                .build());
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Valtr's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        SpiderWeakness.applyTo(player);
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
