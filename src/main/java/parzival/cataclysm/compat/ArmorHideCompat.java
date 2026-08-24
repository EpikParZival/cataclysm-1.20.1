package parzival.cataclysm.compat;

import java.lang.reflect.Field;
import java.util.UUID;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.nbt.NbtCompound;
import parzival.cataclysm.Cataclysm;

/**
 * Reads ArmorHide's per-player hide settings, so a disguise cannot reveal what its original hid.
 *
 * <h2>Why the morph system has to care</h2>
 * <p>ArmorHide is <b>global</b>, not a personal preference, and it achieves that in two halves:</p>
 * <ul>
 *   <li><b>Everyone else</b> — {@code ServerGamePacketListenerMixin} strips hidden pieces out of the
 *       outgoing equipment packet, so other clients are never told the armour exists.</li>
 *   <li><b>Yourself</b> — a client-side {@code renderArmorPiece} cancel, because you already know
 *       your own inventory and no packet was involved.</li>
 * </ul>
 *
 * <p>A borrowed appearance goes through <em>neither</em>. The morph system reads a player's kit
 * straight out of their save file and sends it on its own channel, which ArmorHide has never heard
 * of — so without this, wearing somebody's face would display armour they have deliberately hidden.
 * That is worse than a missing feature: it is a way to see through somebody else's setting.</p>
 *
 * <h2>Reflection, and no compile dependency</h2>
 * <p>ArmorHide is not on the compile classpath and adding it for one static field would couple the
 * build to a jar it otherwise never needs — the same judgement {@code CampingBackpackKeybindMixin}
 * made. The field is looked up once and cached; if it is absent, renamed, or the mod simply is not
 * installed, every query answers "not hidden" and the disguise behaves as it did before.</p>
 *
 * <h2>The layout, read off the jar</h2>
 * <pre>
 * ServerMod.PLAYER_DATA : NbtCompound
 *   "&lt;player uuid&gt;" : NbtCompound     // one per player
 *       "&lt;hidden name&gt;" : true        // the KEYS are what is hidden
 * </pre>
 * <p>The client builds that inner compound with {@code putBoolean(name, true)} per entry and reads
 * it back with {@code getKeys()}, so presence of a key is the whole signal and the boolean carries
 * nothing. Armour names are {@code EquipmentSlot.getName()} — "head", "chest", "legs", "feet".</p>
 */
public final class ArmorHideCompat {

    private static final String SERVER_MOD = "com.localcc.armorhide.ServerMod";
    private static final String PLAYER_DATA = "PLAYER_DATA";

    /** Null until looked up; {@link #resolved} says whether the lookup has happened. */
    private static Field playerData;
    private static boolean resolved;

    private ArmorHideCompat() {
    }

    /**
     * Whether {@code player} has chosen to hide what is worn in {@code slot}.
     *
     * <p>Answers false for everything when ArmorHide is absent, which is the correct behaviour
     * rather than a fallback: with the mod not installed, nothing is hidden.</p>
     */
    public static boolean isHidden(UUID player, EquipmentSlot slot) {
        NbtCompound settings = settingsFor(player);
        return settings != null && settings.contains(slot.getName());
    }

    /** That player's whole settings compound, or null if there is nothing to read. */
    private static NbtCompound settingsFor(UUID player) {
        NbtCompound all = allSettings();
        if (all == null) return null;

        String key = player.toString();
        return all.contains(key) ? all.getCompound(key) : null;
    }

    private static NbtCompound allSettings() {
        if (!resolved) {
            resolved = true;
            playerData = lookup();
        }

        if (playerData == null) return null;

        try {
            return (NbtCompound) playerData.get(null);
        } catch (ReflectiveOperationException | ClassCastException failed) {
            // Cleared so a mod that changed shape stops being asked every read.
            playerData = null;
            Cataclysm.LOGGER.warn("[Morph] ArmorHide settings could not be read; disguises will not honour them", failed);
            return null;
        }
    }

    private static Field lookup() {
        try {
            Field field = Class.forName(SERVER_MOD).getField(PLAYER_DATA);
            field.setAccessible(true);
            Cataclysm.LOGGER.info("[Morph] ArmorHide found; borrowed appearances will honour hidden armour");
            return field;
        } catch (ClassNotFoundException absent) {
            // Not installed. Not worth a log line — most setups will not have it.
            return null;
        } catch (ReflectiveOperationException | RuntimeException changed) {
            Cataclysm.LOGGER.warn("[Morph] ArmorHide is present but {}.{} could not be reached",
                    SERVER_MOD, PLAYER_DATA, changed);
            return null;
        }
    }
}
