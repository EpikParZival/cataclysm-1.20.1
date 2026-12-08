package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.base.human.HumanDomain;
import parzival.cataclysm.character.build.power.illagerrts.IllagerRts;
import parzival.cataclysm.character.build.power.illagerrts.IllagerRtsPower;

/**
 * Entry point for the Illager, Rafiu's character: what they are built from. Their one power is the Illager RTS
 * ({@link IllagerRtsPower}); everything it does is in {@code character/build/power/illagerrts/}, started by
 * {@link IllagerRts}.
 */
public final class IllagerCharacter {

    /**
     * The key everything matches on, which is not the player's name.
     *
     * <p>"illager" rather than "rafiu" because that is what the book's item, model, texture and translation are
     * already registered as. See {@code CharacterSpellBookRegistry} for the rule.</p>
     */
    public static final String BOOK_KEY = "illager";

    private IllagerCharacter() {
    }

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        IllagerRts.register();

        // What the Illager is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                // Human for now (2026-12-08: "unless its a different species then human do human for now. Ill ask
                // rafiu later about the actual species")
                .base(HumanDomain.INSTANCE)
                .power(IllagerRtsPower.INSTANCE)
                .build());
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner while the Illager book is worn
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        IllagerRts.tick(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        IllagerRts.onUseEntity(player, entity);
    }
}
