package parzival.cataclysm.character.type.kjenta;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.ability.ShapeshiftAbility;
import parzival.cataclysm.character.type.kjenta.ability.ChaosMorph;
import parzival.cataclysm.character.power.PowerSlots;

/**
 * Entry point for all Kjenta-specific character logic.
 *
 * <p>Kjenta, the goddess of chaos: the full {@link GodAbility} set (permanent hidden
 * Resistance I + Strength I, half magic damage, kinetic death protection), and shapeshifting, as
 * Parzival has it, with a transformation of her own: chaos, where his is mischief
 * ({@code MorphSwayConfig}). Beside it, {@link ChaosMorph}: she changes other people.</p>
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
        // form and wear it. Her changes are drawn as chaos (MorphSwayConfig's character map).
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ShapeshiftAbility.INSTANCE);
        // Sorcery on the first slot: bolts, the beam, the parry and the bubble. See Sorcery.
        PowerSlots.assign(BOOK_KEY, 0, parzival.cataclysm.character.sorcery.Sorcery.INSTANCE);
        // Telekinesis on the second, beside it and on its chain (2026-10-22). See Telekinesis.
        PowerSlots.assign(BOOK_KEY, 1, parzival.cataclysm.character.telekinesis.Telekinesis.INSTANCE);
        // And changing other people, beside it: see ChaosMorph.
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT - 1, ChaosMorph.INSTANCE);
        ChaosMorph.register();
        // Chaos is purple, as her transformation's edge is.
        PowerSlots.colour(BOOK_KEY, 0xC878FF);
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
