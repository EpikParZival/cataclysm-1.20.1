package parzival.cataclysm.character.type;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.build.domain.overlay.vampire.GrandVampireBlood;
import parzival.cataclysm.character.build.domain.overlay.vampire.Nyctophilia;
import parzival.cataclysm.character.build.domain.overlay.vampire.ThresholdCurse;
import parzival.cataclysm.character.build.domain.overlay.vampire.UndeadAura;
import parzival.cataclysm.item.PhotodermCapsules;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.vampire.VampireDomain;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Entry point for Scott — the Grand Vampire.
 *
 * <ul>
 *   <li>{@link Nyctophilia} — strong at night (Strength, Resistance, Speed), weak by day (Slowness,
 *       Weakness II).</li>
 *   <li>{@link UndeadAura} — the undead leave him alone, unless he attacks one, and then only that one
 *       fights back.</li>
 *   <li>{@link ThresholdCurse} — he cannot cross a threshold, or enter the home behind it, uninvited.</li>
 *   <li>{@link GrandVampireBlood} — with Bewitchment: healing is free, blood is a boost that runs out.</li>
 *   <li>{@link PhotodermCapsules} — the belt trinket that stops the sun burning him.</li>
 * </ul>
 *
 * <p>Everything is gated on his character, as with every other character, not on being a vampire: Scott is
 * one by definition. The Bewitchment-only parts additionally need Bewitchment's vampirism, since that is what
 * they change. Each part has its own switch in {@code config/cataclysm/powers.json}.</p>
 */
public final class ScottCharacter {

    public static final String BOOK_KEY = "scott";

    /**
     * Player → the server tick Scott's abilities last ran for them.
     *
     * <p>The undead aura is asked from {@code canTarget}, which every hostile mob calls many times a tick;
     * the spell-book check behind every other character's {@code isOwner} walks the open screen's slots and
     * the trinket inventory, and is not something to run there. The ability tick already establishes, every
     * tick, that the book is on — so "it ran last tick" is the same answer for the price of a map read.</p>
     */
    private static final Map<UUID, Integer> LAST_TICKED = new HashMap<>();

    private ScottCharacter() {
    }

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        UndeadAura.register(ScottCharacter::isScott);
        ThresholdCurse.register(ScottCharacter::isScott);
        GrandVampireBlood.register(ScottCharacter::isScott);
        PhotodermCapsules.register();

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            LAST_TICKED.remove(handler.player.getUuid());
            Nyctophilia.forget(handler.player.getUuid());
        });

        // What Scott is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                // TODO species not decided
                .overlay(VampireDomain.INSTANCE)
                .build());
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Scott's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        LAST_TICKED.put(player.getUuid(), player.server.getTicks());

        Nyctophilia.applyTo(player);
        ThresholdCurse.tick(player);
        GrandVampireBlood.tick(player);
    }

    // -------------------------------------------------------------------------
    // Interaction — called by CharacterSpellBookAssigner on UseEntity events
    // -------------------------------------------------------------------------

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    // -------------------------------------------------------------------------
    // Predicates / helpers
    // -------------------------------------------------------------------------

    /**
     * Whether this player is playing Scott with his book on — true from the tick his abilities first run
     * until one tick after they last did. The ability tick runs at the end of the server tick, so during the
     * world tick that follows the last record is exactly one tick old.
     */
    public static boolean isScott(ServerPlayerEntity player) {
        Integer last = LAST_TICKED.get(player.getUuid());
        return last != null && player.server.getTicks() - last <= 1;
    }
}
