package parzival.cataclysm.character.build.power.morphing.block;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.EnchantingTableBlock;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * An enchanting table form's slots, shared by everyone using it, the way its crafting table's grid
 * is ({@link BlockFormCrafting}).
 *
 * <p>A real table's slots belong to whoever has it open. A form's belong to the form: somebody else
 * puts a sword and lapis in, and the wearer, opening their own table from their inventory key, sees
 * the same sword and the same lapis and the same offers for it, and either of them can take it back
 * out. Items left in it stay there when a screen closes, and come back to the wearer when they stop
 * being an enchanting table or leave.</p>
 *
 * <h2>Whichever screen it is</h2>
 * <p>Vanilla's screen or Enchancement's, the table keeps its slots in one inventory of its own that
 * its slots point at. So once it is made, that inventory is swapped for the shared one — in the
 * screen and in each slot that pointed at it — and the screen is told whenever the shared one
 * changes, so it works its offers out again from what is now in it. Found by type rather than by
 * name, which differs between the two screens and between the game's mappings.</p>
 */
public final class BlockFormEnchanting {

    private static final Map<UUID, SharedTable> TABLES = new HashMap<>();

    private BlockFormEnchanting() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BlockFormEnchanting::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> giveBack(handler.getPlayer()));
    }

    /**
     * Points a freshly made enchanting screen's slots at the wearer's shared table, and returns it.
     * If its slots cannot be found, it is left with its own, as a real table's.
     */
    public static ScreenHandler share(ScreenHandler handler, ServerPlayerEntity wearer) {
        try {
            Field own = inventoryFieldOf(handler);
            if (own == null) return handler;
            Inventory original = (Inventory) own.get(handler);
            if (original == null) return handler;

            SharedTable table = TABLES.get(wearer.getUuid());
            if (table == null || table.size() != original.size()) {
                if (table != null) table.returnTo(wearer);
                table = new SharedTable(original.size());
                TABLES.put(wearer.getUuid(), table);
            }

            Field slotInventory = SLOT_INVENTORY;
            for (Slot slot : handler.slots) {
                if (slot.inventory == original) slotInventory.set(slot, table);
            }
            own.set(handler, table);
            table.listen(handler);
            handler.onContentChanged(table);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            Cataclysm.LOGGER.warn("[BlockForm] Could not share an enchanting table's slots; it keeps its own", failed);
        }
        return handler;
    }

    /** Whether this is a form's shared table, which keeps its items when a screen on it closes. */
    public static boolean isShared(Inventory inventory) {
        return inventory instanceof SharedTable;
    }

    /** A screen on a shared table has closed: it no longer needs telling about changes. */
    public static void closed(ScreenHandler handler, Inventory inventory) {
        if (inventory instanceof SharedTable table) table.unlisten(handler);
    }

    private static Field inventoryFieldOf(ScreenHandler handler) {
        for (Class<?> type = handler.getClass(); type != null && type != ScreenHandler.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != Inventory.class) continue;
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    private static final Field SLOT_INVENTORY = slotInventoryField();

    private static Field slotInventoryField() {
        for (Field field : Slot.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && field.getType() == Inventory.class) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new IllegalStateException("Slot has no inventory field");
    }

    private static void tick(MinecraftServer server) {
        if (TABLES.isEmpty()) return;
        Iterator<Map.Entry<UUID, SharedTable>> it = TABLES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, SharedTable> entry = it.next();
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(entry.getKey());
            if (wearer == null) {
                it.remove();
                continue;
            }
            MorphState worn = MorphManager.get(wearer);
            if (worn.kind() == MorphState.Kind.BLOCK && worn.blockState().getBlock() instanceof EnchantingTableBlock) continue;
            entry.getValue().returnTo(wearer);
            it.remove();
        }
    }

    private static void giveBack(ServerPlayerEntity wearer) {
        SharedTable table = TABLES.remove(wearer.getUuid());
        if (table != null) table.returnTo(wearer);
    }

    /** The table's slots, telling every screen on them when they change. */
    private static final class SharedTable extends SimpleInventory {

        private final Set<ScreenHandler> listeners = Collections.newSetFromMap(new WeakHashMap<>());
        private boolean telling;

        SharedTable(int size) {
            super(size);
        }

        void listen(ScreenHandler handler) {
            listeners.add(handler);
        }

        void unlisten(ScreenHandler handler) {
            listeners.remove(handler);
        }

        @Override
        public void markDirty() {
            super.markDirty();
            if (telling) return;
            telling = true;
            try {
                for (ScreenHandler handler : new ArrayList<>(listeners)) handler.onContentChanged(this);
            } finally {
                telling = false;
            }
        }

        void returnTo(ServerPlayerEntity wearer) {
            for (int i = 0; i < size(); i++) {
                ItemStack stack = removeStack(i);
                if (!stack.isEmpty()) wearer.getInventory().offerOrDrop(stack);
            }
        }
    }
}
