package parzival.cataclysm.character.type;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.godstrength.GodAbility;
import parzival.cataclysm.character.build.power.morphing.ShapeshiftAbility;
import parzival.cataclysm.character.build.domain.overlay.chaosgod.ChaosMorph;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.overlay.chaosgod.ChaosGodDomain;
import parzival.cataclysm.character.build.power.godstrength.GodStrengthPower;
import parzival.cataclysm.character.build.power.morphing.MorphingPower;
import parzival.cataclysm.character.build.power.sorcery.SorceryPower;
import parzival.cataclysm.character.build.power.telekinesis.TelekinesisPower;

/**
 * Entry point for all Kjenta-specific character logic.
 *
 * <p>Kjenta, the goddess of chaos: the full {@link GodAbility} set (permanent hidden
 * Resistance I + Strength I, half magic damage, kinetic death protection), and shapeshifting, as
 * Parzival has it, with a transformation of her own: chaos, where his is mischief (the Chaos God's
 * style, {@link ChaosGodDomain#style}: pixel by pixel, which also forms her bubble). Beside it,
 * {@link ChaosMorph}: she changes other people.</p>
 */
public final class KjentaCharacter {

    public static final String BOOK_KEY = "kjenta";

    private KjentaCharacter() {}

    // -------------------------------------------------------------------------
    // Lifecycle — called by CharacterSpellBookAssigner.register()
    // -------------------------------------------------------------------------

    public static void register() {
        GodAbility.register(KjentaCharacter::isOwner);
        // Shapeshifting, on the last hotbar slot as Parzival has it: the two power keys there pick a
        // form and wear it. Her changes are drawn as chaos: the Chaos God's style.
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ShapeshiftAbility.INSTANCE);
        // Sorcery on the first slot: bolts, the beam, the parry and the bubble. See Sorcery.
        PowerSlots.assign(BOOK_KEY, 0, parzival.cataclysm.character.build.power.sorcery.Sorcery.INSTANCE);
        // Telekinesis on the second, beside it and on its chain (2026-10-22). See Telekinesis.
        PowerSlots.assign(BOOK_KEY, 1, parzival.cataclysm.character.build.power.telekinesis.Telekinesis.INSTANCE);
        // And changing other people, beside it: see ChaosMorph.
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT - 1, ChaosMorph.INSTANCE);
        ChaosMorph.register();
        // Chaos is purple, as her transformation's edge is.
        PowerSlots.colour(BOOK_KEY, 0xC878FF);

        // What she is built from (CharacterBuild). Their powers take these domains' style (Domain#style);
        // one of their own goes here too: .style(...) on top of it, .styleInstead(...) in place of it.
        CharacterBuilds.define(BOOK_KEY, CharacterBuild.builder()
                // TODO species not decided
                .overlay(ChaosGodDomain.INSTANCE)
                // From another universe; her pantheon is not decided.
                .lineage(new parzival.cataclysm.character.build.lineage.Lineage(null,
                        parzival.cataclysm.character.build.lineage.Lineage.Origin.OTHER_UNIVERSE, "not decided"))
                .standing(parzival.cataclysm.character.build.lineage.Standing.GOD)
                .essence(parzival.cataclysm.character.build.essence.Essence.of(
                        parzival.cataclysm.character.build.essence.Essence.Kind.DIVINE,
                        parzival.cataclysm.character.build.essence.Essence.Level.MANIFESTED))
                .power(GodStrengthPower.INSTANCE)
                .power(SorceryPower.INSTANCE)
                .power(TelekinesisPower.INSTANCE)
                .power(MorphingPower.INSTANCE)
                .build());
    }

    // -------------------------------------------------------------------------
    // Per-tick — called by CharacterSpellBookAssigner when Kjenta's book is active
    // -------------------------------------------------------------------------

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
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
