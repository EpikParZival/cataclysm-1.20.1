package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.build.trait.tanker.Tanker;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.trait.tanker.TankerTrait;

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
        // What Katya is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                // TODO species not decided
                .trait(TankerTrait.INSTANCE)
                .build());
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
