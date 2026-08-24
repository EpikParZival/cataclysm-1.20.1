package parzival.cataclysm.compat;

import dev.emi.trinkets.api.SlotType;
import dev.emi.trinkets.api.TrinketsApi;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * Reads what somebody is wearing in their trinket slots, online or offline.
 *
 * <h2>Artifacts comes along for free</h2>
 * <p>On Fabric, Artifacts has no feature renderer of its own — it registers its renderers with
 * {@code TrinketRendererRegistry} and is drawn by Trinkets' single {@code TrinketFeatureRenderer}. The
 * feature-renderer roll call taken during the eye investigation confirms it: {@code TrinketFeatureRenderer}
 * is in the list and no Artifacts class is. So borrowing trinkets borrows artifacts, and there is no
 * second integration to write.</p>
 *
 * <h2>Slots are named, not numbered</h2>
 * <p>A trinket slot is identified by its group, its name and an index within it — {@code "chest/cape/0"} —
 * rather than by position, because two players do not necessarily have the same slots in the same order
 * once a mod adds one. Keying by name is what lets a borrowed trinket be shown in the slot it belongs in
 * rather than the slot that happens to be third.</p>
 *
 * <h2>The save-file layout</h2>
 * <p>Read out of the component's own {@code writeToNbt} rather than guessed:</p>
 *
 * <pre>
 * playerdata/&lt;uuid&gt;.dat
 *   cardinal_components
 *     "trinkets:trinkets"
 *       &lt;group&gt;                  e.g. "chest"
 *         &lt;slot&gt;                 e.g. "cape"
 *           Items    : [ &lt;stack&gt;, ... ]
 *           Metadata : { ... }        // slot sizing and modifiers; not ours to read
 * </pre>
 */
public final class TrinketsCompat {

    private static final String MOD = "trinkets";
    private static final String COMPONENTS = "cardinal_components";
    private static final String COMPONENT = "trinkets:trinkets";
    private static final String ITEMS = "Items";
    private static final String METADATA = "Metadata";

    private TrinketsCompat() {
    }

    public static boolean present() {
        return FabricLoader.getInstance().isModLoaded(MOD);
    }

    /** The identity a borrowed trinket is matched back onto: group, slot name, index within the slot. */
    public static String key(SlotType type, int index) {
        return type.getGroup() + "/" + type.getName() + "/" + index;
    }

    /**
     * What this entity is wearing, keyed by slot.
     *
     * <p>Empty stacks are dropped rather than recorded. An absent key and an empty one mean the same
     * thing to the renderer — draw nothing there — and not writing empties keeps the packet to the size
     * of what is actually worn rather than the size of everyone's slot layout.</p>
     */
    public static Map<String, ItemStack> ofLive(LivingEntity entity) {
        Map<String, ItemStack> worn = new LinkedHashMap<>();
        if (!present()) return worn;

        TrinketsApi.getTrinketComponent(entity).ifPresent(component ->
                component.forEach((reference, stack) -> {
                    if (stack.isEmpty()) return;

                    // Copied: about to be sent to clients and held for the length of a disguise, while
                    // the original is still being mutated by whoever owns it.
                    worn.put(key(reference.inventory().getSlotType(), reference.index()), stack.copy());
                }));

        return worn;
    }

    /** The same answer read out of a save file, for imitating somebody who is not online. */
    public static Map<String, ItemStack> ofSave(NbtCompound playerData) {
        Map<String, ItemStack> worn = new LinkedHashMap<>();
        if (!present()) return worn;

        if (!playerData.contains(COMPONENTS, NbtCompound.COMPOUND_TYPE)) return worn;
        NbtCompound components = playerData.getCompound(COMPONENTS);

        if (!components.contains(COMPONENT, NbtCompound.COMPOUND_TYPE)) return worn;
        NbtCompound trinkets = components.getCompound(COMPONENT);

        for (String group : trinkets.getKeys()) {
            NbtCompound slots = trinkets.getCompound(group);

            for (String slot : slots.getKeys()) {
                if (METADATA.equals(slot)) continue;

                NbtList items = slots.getCompound(slot).getList(ITEMS, NbtCompound.COMPOUND_TYPE);
                for (int index = 0; index < items.size(); index++) {
                    ItemStack stack = ItemStack.fromNbt(items.getCompound(index));
                    if (stack.isEmpty()) continue;

                    worn.put(group + "/" + slot + "/" + index, stack);
                }
            }
        }

        return worn;
    }
}
