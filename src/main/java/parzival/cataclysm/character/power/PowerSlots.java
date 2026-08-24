package parzival.cataclysm.character.power;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

/**
 * Which power sits on which hotbar slot, per character.
 *
 * <p>A character declares its kit in its own {@code register()}, next to where it registers its
 * passive abilities:</p>
 *
 * <pre>{@code
 * PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ShapeshiftAbility.INSTANCE);
 * }</pre>
 *
 * <h2>The slot index is read from the player, never from the packet</h2>
 * <p>{@link #resolve} takes the selected slot off the server's own copy of the inventory. Vanilla
 * already syncs it — {@code UpdateSelectedSlotC2SPacket} fires on every scroll — so the server
 * always knows which slot is live without being told, and a client that lies about its selection
 * gains nothing because nothing reads its claim. This is the same reasoning that keeps
 * {@code MORPH_TRAIT_ACTIVATE} payload-free: trusting a client-supplied ability id would let anyone
 * fire anyone's power.</p>
 *
 * <h2>Book keys are normalised</h2>
 * <p>{@code CharacterSpellBookRegistry} may hold a capitalised {@code "Parzival"} for display in
 * {@code /character} while every {@code BOOK_KEY} constant is lower-case, so both ends of this map
 * go through {@link #normalise}. Getting that wrong fails silently — the power simply never
 * resolves — which is exactly how Wett ended up with no Pillager Plus protection.</p>
 */
public final class PowerSlots {

    /** Hotbar slots, i.e. what {@code PlayerInventory.selectedSlot} ranges over. */
    public static final int HOTBAR_SIZE = 9;

    /** The rightmost hotbar slot. Shapeshifting lives here. */
    public static final int LAST_SLOT = HOTBAR_SIZE - 1;

    private static final Map<String, CharacterPower[]> BY_BOOK = new HashMap<>();

    private PowerSlots() {}

    /** Puts {@code power} on one of {@code bookKey}'s hotbar slots. Call from the character's {@code register()}. */
    public static void assign(String bookKey, int slot, CharacterPower power) {
        if (slot < 0 || slot >= HOTBAR_SIZE) {
            throw new IllegalArgumentException("Hotbar slot " + slot + " is out of range 0.." + LAST_SLOT);
        }

        CharacterPower[] slots = BY_BOOK.computeIfAbsent(normalise(bookKey), key -> new CharacterPower[HOTBAR_SIZE]);

        if (slots[slot] != null && slots[slot] != power) {
            // Two powers on one slot means one of them is unreachable and nothing says which.
            Cataclysm.LOGGER.warn("[Power] {} slot {} already holds {}; {} is replacing it",
                    bookKey, slot, slots[slot].name().getString(), power.name().getString());
        }

        slots[slot] = power;
    }

    /**
     * The power the player's currently selected hotbar slot drives, if any.
     *
     * <p>Gated on {@link CharacterSpellBookAssigner#hasEquippedAssignedBook} like every other
     * ability in the pack, so losing the book loses the powers. The active character is asked first
     * so this costs one trinket-slot lookup rather than one per registered character.</p>
     */
    public static Optional<CharacterPower> resolve(ServerPlayerEntity player) {
        return resolve(player, player.getInventory().selectedSlot);
    }

    public static Optional<CharacterPower> resolve(ServerPlayerEntity player, int slot) {
        if (slot < 0 || slot >= HOTBAR_SIZE) return Optional.empty();

        return CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(PowerSlots::normalise)
                .map(BY_BOOK::get)
                .map(slots -> slots[slot])
                .filter(power -> hasBook(player));
    }

    /**
     * Whether this player owns {@code power} at all, on any slot.
     *
     * <p>Separate from {@link #resolve} because a power's <em>menu</em> outlives the keypress that
     * opened it: a player can scroll off the slot while the screen is up, and what that menu sends
     * back still has to be checked against something. "Do you have this power" is the honest
     * question there — "is it selected right now" would refuse a legitimate pick.</p>
     */
    public static boolean owns(ServerPlayerEntity player, CharacterPower power) {
        if (!hasBook(player)) return false;

        CharacterPower[] slots = CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(PowerSlots::normalise)
                .map(BY_BOOK::get)
                .orElse(null);
        if (slots == null) return false;

        for (CharacterPower candidate : slots) {
            if (candidate == power) return true;
        }

        return false;
    }

    /**
     * Every hotbar slot of this player's that drives a spell, as {@code slot -> spell id}.
     *
     * <p>This is what gets synced to their client so Spell Engine's hotbar can be filled from the
     * selected slot instead of the held item. Built in one pass with a <b>single</b> book lookup,
     * because {@link #resolve} would otherwise do one per slot — nine trinket-inventory searches a
     * second, for an answer that cannot differ between them.</p>
     *
     * @return an empty map if they have no character, no book, or no spell-backed powers
     */
    public static Map<Integer, Identifier> spellSlotsFor(ServerPlayerEntity player) {
        String bookKey = CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(PowerSlots::normalise)
                .orElse(null);
        if (bookKey == null) return Map.of();

        CharacterPower[] slots = BY_BOOK.get(bookKey);
        if (slots == null) return Map.of();

        if (!CharacterSpellBookAssigner.hasEquippedAssignedBook(player, bookKey)) return Map.of();

        Map<Integer, Identifier> spells = new LinkedHashMap<>();
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            if (slots[slot] == null) continue;

            Identifier spell = slots[slot].spellId();
            if (spell != null) {
                spells.put(slot, spell);
            }
        }

        return spells;
    }

    /** The power on {@code player}'s slot that {@code spellId} belongs to, if it is theirs to cast. */
    public static Optional<CharacterPower> resolveSpell(ServerPlayerEntity player, Identifier spellId) {
        return resolve(player).filter(power -> spellId.equals(power.spellId()));
    }

    private static boolean hasBook(ServerPlayerEntity player) {
        return CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(bookKey -> CharacterSpellBookAssigner.hasEquippedAssignedBook(player, bookKey))
                .orElse(false);
    }

    private static String normalise(String bookKey) {
        return bookKey.toLowerCase(Locale.ROOT);
    }
}
