package parzival.cataclysm.morph.client.render;

import net.minecraft.entity.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

/**
 * Which equipment slot the renderer is drawing right now.
 *
 * <h2>Why the band needs to know</h2>
 * <p>A transformation rims a piece of gear only when what is drawn there actually changes, and that
 * question can only be answered per slot: a chestplate may be identical on both sides while the boots
 * are not. The layer alone cannot say which slot it belongs to — every armour piece on the outer model
 * shares one texture — so the answer has to come from whoever is doing the drawing.</p>
 *
 * <p>Pushed by the vanilla feature renderers that already have the slot in hand: {@code renderArmor}
 * takes an {@link EquipmentSlot} outright, and {@code renderItem} takes an {@code Arm} that resolves to
 * one against the entity's handedness.</p>
 *
 * <p>Arsenal's back slot is not an {@code EquipmentSlot} and is marked separately by
 * {@link MorphGearContext}; the elytra and the cape are recognised by their textures. Anything nobody
 * marks answers null, which the band reads as "no reason to think this moved or changed" and leaves
 * alone rather than rimming on a guess.</p>
 */
public final class MorphGearSlotContext {

    private static EquipmentSlot current;
    private static int depth;

    private MorphGearSlotContext() {
    }

    public static void push(EquipmentSlot slot) {
        current = slot;
        depth++;
    }

    public static void pop() {
        if (depth > 0 && --depth == 0) {
            current = null;
        }
    }

    /** The slot being drawn, or null when nothing has claimed one. */
    @Nullable
    public static EquipmentSlot current() {
        return depth > 0 ? current : null;
    }
}
