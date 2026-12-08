package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.domain.base.human.HumanDomain;
import parzival.cataclysm.character.build.power.firedamage.FireDamage;
import parzival.cataclysm.character.build.power.iceprotection.IceProtection;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.mage.MageDomain;
import parzival.cataclysm.character.build.power.firedamage.FireDamagePower;
import parzival.cataclysm.character.build.power.iceprotection.IceProtectionPower;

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

        // What Axel is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                .base(HumanDomain.INSTANCE)
                .overlay(MageDomain.INSTANCE)
                // A mage's domain wakes up with arcane essence manifesting: nobody is born one.
                .essence(parzival.cataclysm.character.build.essence.Essence.of(
                        parzival.cataclysm.character.build.essence.Essence.Kind.ARCANE,
                        parzival.cataclysm.character.build.essence.Essence.Level.MANIFESTED))
                .power(FireDamagePower.INSTANCE)
                .power(IceProtectionPower.INSTANCE)
                .build());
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
