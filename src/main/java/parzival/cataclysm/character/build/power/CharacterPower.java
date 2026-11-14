package parzival.cataclysm.character.build.power;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * One of a character's powers, sitting on one hotbar slot.
 *
 * <h2>Why a hotbar slot and not an item</h2>
 * <p>Every other trigger in this pack hangs off something the player holds — a scythe, a rod, a
 * spell book in a trinket slot. That works for a weapon and is wrong for a god power: it spends an
 * inventory slot on a thing that is not an object, and it means the power is unusable the moment
 * you are holding anything else. Binding to the <em>slot</em> instead keeps the power available
 * whatever is in it. The hotbar is already a row of nine things a player selects between with keys
 * they never have to think about, and the selected index is already synced to the server every time
 * it changes — so a "which power am I pointing at" selector costs nothing to build and nothing to
 * send.</p>
 *
 * <h2>Two buttons, because one is not enough for a power with a choice in it</h2>
 * <p>Shapeshifting is the case that sets the shape: picking a form and wearing it are genuinely two
 * actions, and folding them into one key means either a menu you cannot dismiss without morphing or
 * a morph you cannot aim. So every power gets a primary and a secondary, and powers that only need
 * one simply leave {@link #onSecondary} empty — the same floor-not-gap reasoning as {@code VOICE}
 * in {@code MorphTraits}.</p>
 *
 * <p>Implementations run <b>server-side only</b>. The client's half of a power is a keypress and,
 * where the power asks for one, a menu the server told it to open.</p>
 */
public interface CharacterPower {

    /** Shown in feedback messages. */
    Text name();

    /**
     * The Spell Engine spell that fires {@link #onPrimary}, or null if this power has none.
     *
     * <p>Declaring one is what gets the power an <b>icon on the spell hotbar</b>, a cast bar, a
     * cooldown sweep and a keybind the player can see and rebind — all of which Spell Engine
     * already draws, and none of which is worth reimplementing. The spell's data file owns the
     * timing, sound and cooldown; the Java side owns what actually happens, because Spell Engine's
     * impact actions are a closed enum with no room for "become a creeper".</p>
     *
     * <p>Ownership is <b>not</b> established by having the spell: {@code SpellHelper.attemptCasting}
     * checks the registry, the cooldown and ammo, and nothing else — the server performs any
     * registered spell a client asks for. The book gate in {@code PowerSpellCasting} is the real
     * check, and it has to stay there.</p>
     */
    @Nullable
    default Identifier spellId() {
        return null;
    }

    /**
     * The power's main action — fired by casting {@link #spellId()}, and by the primary power key
     * for powers that declare no spell.
     */
    void onPrimary(ServerPlayerEntity player);

    /**
     * The primary button, with how long it was held before being let go.
     *
     * <p>Defaulted so a power that does not care about the hold does not have to say so. The hold is
     * measured client-side and is not to be trusted: whoever uses it clamps it.</p>
     *
     * @param heldTicks ticks the key was down, zero for a press too short to span a tick
     */
    default void onPrimary(ServerPlayerEntity player, int heldTicks) {
        onPrimary(player);
    }

    /**
     * The second power key. Empty by default: a power with nothing to put here is the common case,
     * and requiring an empty override on every one of them would be noise.
     */
    default void onSecondary(ServerPlayerEntity player) {
    }

    /**
     * The first power key went down. For a power that acts on the press rather than the release
     * (Sorcery throws a bolt); nothing by default. {@link #onPrimary(ServerPlayerEntity, int)} still
     * follows on release, and a tap inside a single tick sends the release alone.
     */
    default void onPrimaryDown(ServerPlayerEntity player) {
    }

    /** The second power key came back up after {@code heldTicks}. For a power held on it (a beam). */
    default void onSecondaryUp(ServerPlayerEntity player, int heldTicks) {
    }

    /**
     * Right-click on this power's slot that nothing else took: a door, food, a block to place and the
     * like all go first. {@code down} on the press, then once more on release.
     */
    default void onUse(ServerPlayerEntity player, boolean down) {
    }

    /**
     * Middle mouse (the pick-block key) on this power's slot, {@code down} on the press and once more
     * on release. Only Sorcery's slot takes it (charging a bolt); everywhere else it picks blocks.
     */
    default void onMiddle(ServerPlayerEntity player, boolean down) {
    }

    /**
     * The mouse wheel turned while middle mouse was held on this power's slot, {@code steps} notches,
     * up positive. The hotbar does not scroll meanwhile.
     */
    default void onScroll(ServerPlayerEntity player, int steps) {
    }

    /**
     * A timed press, judged on the presser's own screen, where the timing is: {@code quality} 0 for a
     * perfect one, higher for worse. Sorcery's clash. Whoever acts on it limits how often.
     */
    default void onStrike(ServerPlayerEntity player, int quality) {
    }
}
