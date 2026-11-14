package parzival.cataclysm.character.build.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
 * gains nothing because nothing reads its claim: trusting a client-supplied ability id would let
 * anyone fire anyone's power.</p>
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

    /** No tint: the power icons are drawn as the greyscale files they are. */
    public static final int NO_COLOUR = -1;

    private static final Map<String, CharacterPower[]> BY_BOOK = new HashMap<>();

    /** Each character's power colour, {@code 0xRRGGBB}. See {@link #colour}. */
    private static final Map<String, Integer> COLOURS = new HashMap<>();

    /**
     * A power given some other way than a character's book: Sorcery's status effect is one. Asked before
     * the book, slot by slot, so what it gives takes that slot whatever the book has there.
     */
    public interface Grant {
        /** The power this gives {@code player} on {@code slot}, or null for none. */
        @org.jetbrains.annotations.Nullable
        CharacterPower power(ServerPlayerEntity player, int slot);

        /** The icon colour for a player with this and no character colour of their own. */
        default int colour(ServerPlayerEntity player) {
            return NO_COLOUR;
        }
    }

    private static final List<Grant> GRANTS = new ArrayList<>();

    /** Adds a way of having powers without the book. Call from a power's {@code register()}. */
    public static void grant(Grant grant) {
        GRANTS.add(grant);
    }

    @org.jetbrains.annotations.Nullable
    private static CharacterPower granted(ServerPlayerEntity player, int slot) {
        // A grant is a power too, and nobody has one in a dream.
        if (parzival.cataclysm.dreamscape.Dreamscape.isDreaming(player)) return null;
        for (Grant grant : GRANTS) {
            CharacterPower power = grant.power(player, slot);
            if (power != null) return power;
        }
        return null;
    }

    private PowerSlots() {}

    /**
     * Tints this character's power icons on the spell hotbar. Call from the character's
     * {@code register()}, next to its {@link #assign} calls.
     *
     * <p>The icons are greyscale so one file serves every character who shares a power: the same
     * shapeshift icon is Parzival's lime and would be Kjenta's purple. They are coloured through a
     * ramp, not multiplied: the file's mid-grey comes out as exactly this colour, its shadows as a
     * deeper and slightly cooler shade, its highlights as a paler and slightly warmer one. See
     * {@code PowerIconColour}.</p>
     */
    public static void colour(String bookKey, int rgb) {
        COLOURS.put(normalise(bookKey), rgb & 0xFFFFFF);
    }

    /** The colour for this player's power icons, or {@link #NO_COLOUR}: their character's, else a grant's. */
    public static int colourFor(ServerPlayerEntity player) {
        int colour = CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(PowerSlots::normalise)
                .map(COLOURS::get)
                .orElse(NO_COLOUR);
        if (colour != NO_COLOUR) return colour;
        for (Grant grant : GRANTS) {
            int given = grant.colour(player);
            if (given != NO_COLOUR) return given;
        }
        return NO_COLOUR;
    }

    /**
     * The power that casts {@code spellId}, whichever character it belongs to.
     *
     * <p>Static registration data, identical on both sides, so the client may ask it too. It is not
     * an ownership check. It only says what the spell <em>is</em>.</p>
     */
    public static Optional<CharacterPower> forSpell(Identifier spellId) {
        for (CharacterPower[] slots : BY_BOOK.values()) {
            for (CharacterPower power : slots) {
                if (power != null && spellId.equals(power.spellId())) return Optional.of(power);
            }
        }
        return Optional.empty();
    }

    /**
     * Every power a character has, in slot order, for anything that wants to <em>list</em> them
     * rather than fire one.
     *
     * <p>Safe on the client: the assignments are made from each character's {@code register()},
     * which runs in the common initialiser on both sides, so this map is identical everywhere. It
     * takes no player and checks no book — the caller decides what it is entitled to show.</p>
     */
    public static List<CharacterPower> forBook(String bookKey) {
        CharacterPower[] slots = BY_BOOK.get(normalise(bookKey));
        if (slots == null) return List.of();

        List<CharacterPower> powers = new ArrayList<>(2);
        for (CharacterPower power : slots) {
            if (power != null) powers.add(power);
        }
        return powers;
    }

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

        CharacterPower granted = granted(player, slot);
        if (granted != null) return Optional.of(granted);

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
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            if (granted(player, slot) == power) return true;
        }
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
        // Granted powers first: they take their slot whatever the book has there.
        Map<Integer, Identifier> spells = new LinkedHashMap<>();
        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            CharacterPower granted = granted(player, slot);
            if (granted != null && granted.spellId() != null) spells.put(slot, granted.spellId());
        }

        String bookKey = CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(PowerSlots::normalise)
                .orElse(null);
        if (bookKey == null) return spells;

        CharacterPower[] slots = BY_BOOK.get(bookKey);
        if (slots == null) return spells;

        if (!CharacterSpellBookAssigner.hasEquippedAssignedBook(player, bookKey)) return spells;

        for (int slot = 0; slot < HOTBAR_SIZE; slot++) {
            if (slots[slot] == null || spells.containsKey(slot)) continue;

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
