package parzival.cataclysm.compat;

import dev.emi.trinkets.SurvivalTrinketSlot;
import dev.emi.trinkets.TrinketPlayerScreenHandler;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.Slot;

/**
 * Keeps the client and the server agreeing on which number is which trinket slot.
 *
 * <h2>The bug: one creative click, a trinket in every slot</h2>
 * <p>Arsenal and Trinkets both add slots to the player's inventory screen at the end of its constructor.
 * Whenever Trinkets rebuilds its slots it removes them and appends them again — after Arsenal's back slot,
 * so every trinket slot's number moves up by one. The client rebuilds on every trinket sync (equipping one
 * is enough); the server only at join and when slot sizes change. After a respawn the two sides could be
 * one slot apart.</p>
 *
 * <p>The creative inventory talks to the server in slot numbers: after a click it sends every slot that
 * changed since the last send, and a trinket sync resets that record for all trinket slots, so the next
 * click re-sends all of them. The server wrote each one into its own slot of that number, one slot along,
 * without asking whether the item fits there (Trinkets raises vanilla's creative slot limit and nothing
 * else). The sync that follows shows the moved copies to the client, and the next click moves them on
 * again. lavizraPkipE's save held plastic drinking hats in the first seven trinket slots, one unbroken
 * run, spell-book slot included.</p>
 *
 * <h2>Two fixes</h2>
 * <ul>
 *   <li>{@link #settle}: once a player exists, the trinket slots are rebuilt so they are already behind
 *       every other slot, and every slot's {@code id} is put back in step with its position. Later rebuilds
 *       then change nothing on either side, whenever they happen. Arsenal's back slot, which kept the number
 *       it had before the move, stops pointing at the last trinket slot.</li>
 *   <li>{@link #accepts}: the server refuses a creative write that puts an item into a trinket slot of a
 *       type it is not valid for. Only the slot type's own rules are asked — not {@code canEquip}, whose
 *       "already wearing one" answer would refuse half of a move between two slots and lose the item.</li>
 * </ul>
 */
public final class TrinketSlotNumbering {

    private TrinketSlotNumbering() {
    }

    /** Trinket slots last, and every slot's id equal to its position. Called when a player is created. */
    public static void settle(PlayerScreenHandler handler) {
        if (!TrinketsCompat.present()) return;

        if (handler instanceof TrinketPlayerScreenHandler trinkets) {
            trinkets.trinkets$updateTrinketSlots(false);
        }

        for (int i = 0; i < handler.slots.size(); i++) {
            handler.slots.get(i).id = i;
        }
    }

    /**
     * Whether a creative-mode write may put {@code stack} into {@code slot}.
     *
     * <p>Anything that is not a trinket slot, an empty stack, and the stack already there are always
     * allowed: clearing, and the creative screen re-sending what the server already holds.</p>
     */
    public static boolean accepts(Slot slot, ItemStack stack) {
        if (!TrinketsCompat.present() || !(slot instanceof SurvivalTrinketSlot)) return true;
        if (stack.isEmpty() || ItemStack.areEqual(stack, slot.getStack())) return true;
        if (!(slot.inventory instanceof TrinketInventory inventory)) return true;

        return TrinketsApi.evaluatePredicateSet(inventory.getSlotType().getValidatorPredicates(), stack,
                new SlotReference(inventory, slot.getIndex()), inventory.getComponent().getEntity());
    }

    /** The slot's type, for a log line. */
    public static String describe(Slot slot) {
        return slot.inventory instanceof TrinketInventory inventory
                ? inventory.getSlotType().getGroup() + "/" + inventory.getSlotType().getName() + "/" + slot.getIndex()
                : "slot " + slot.id;
    }
}
