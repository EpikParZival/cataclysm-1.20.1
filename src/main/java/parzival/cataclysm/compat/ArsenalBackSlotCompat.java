package parzival.cataclysm.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.compat.arsenal.ArsenalBridge;

/**
 * Reads what a player carries on their back, whether or not they are online.
 *
 * <h2>Two sources, because a disguise is usually of somebody absent</h2>
 * <p>Arsenal keeps the back slot in a Cardinal Components component, which is easy to ask for while its
 * owner is logged in and does not exist at all while they are not. The interesting person to imitate is
 * usually the one who is not standing next to you, so the save file has to be read too — the same split
 * {@code MorphLoadouts} already makes for armour.</p>
 *
 * <p>The layout, from the component's own {@code writeToNbt}:</p>
 *
 * <pre>
 * playerdata/&lt;uuid&gt;.dat
 *   cardinal_components
 *     "arsenal:back_weapon"
 *       backWeapon : [ &lt;item&gt; ]        // a one-slot inventory, written as a list
 *       holdingBackWeapon : byte
 * </pre>
 *
 * <h2>Guarded, not reflective</h2>
 * <p>Arsenal is compiled against but not required (2026-10-21), so unlike {@link ArmorHideCompat} there is
 * nothing to gain from reflection: every call that names an Arsenal class is in {@link ArsenalBridge}, and
 * this asks it only once {@link #present} says Arsenal is there, so without it no Arsenal class is ever
 * loaded. Every method answers "no back slot, nothing on it" when Arsenal is absent, which is the truth in
 * that case. The hurling and loyalty helpers go through here too.</p>
 */
public final class ArsenalBackSlotCompat {

    private static final String MOD = "arsenal";
    private static final String COMPONENTS = "cardinal_components";
    private static final String COMPONENT = "arsenal:back_weapon";
    private static final String INVENTORY = "backWeapon";

    private ArsenalBackSlotCompat() {
    }

    public static boolean present() {
        return FabricLoader.getInstance().isModLoaded(MOD);
    }

    /** Whether this player has a back slot at all: Arsenal is here, and gave them one. */
    public static boolean hasBackSlot(@Nullable PlayerEntity player) {
        return player != null && present() && ArsenalBridge.hasBackSlot(player);
    }

    /** What this player carries on their back, the very stack (not a copy); empty without a back slot. */
    public static ItemStack backWeapon(@Nullable PlayerEntity player) {
        return hasBackSlot(player) ? ArsenalBridge.backWeapon(player) : ItemStack.EMPTY;
    }

    /** Puts {@code stack} on this player's back, if they have a back slot. */
    public static void setBackWeapon(@Nullable PlayerEntity player, ItemStack stack) {
        if (hasBackSlot(player)) ArsenalBridge.setBackWeapon(player, stack);
    }

    /** Whether this player has drawn their back weapon into their hands. */
    public static boolean isHoldingBackWeapon(@Nullable PlayerEntity player) {
        return hasBackSlot(player) && ArsenalBridge.holdingBackWeapon(player);
    }

    /** What this online player carries on their back, or null when Arsenal is not installed. */
    @Nullable
    public static ItemStack ofLive(PlayerEntity player) {
        if (!present()) return null;

        ItemStack carried = backWeapon(player);
        // Copied because it is about to be sent to clients and held for the length of a disguise,
        // while the original is still being mutated by whoever owns it.
        return carried == null ? ItemStack.EMPTY : carried.copy();
    }

    /**
     * The same answer read out of a save file.
     *
     * <p>Returns an <b>empty</b> stack rather than null when the component is missing but Arsenal is
     * installed: a player who has never picked anything up genuinely carries nothing, and a disguise
     * showing nothing there is correct. Null is reserved for "there is no such thing as a back slot
     * here", which is only true without the mod.</p>
     */
    @Nullable
    public static ItemStack ofSave(NbtCompound playerData) {
        if (!present()) return null;
        if (!playerData.contains(COMPONENTS, NbtCompound.COMPOUND_TYPE)) return ItemStack.EMPTY;

        NbtCompound components = playerData.getCompound(COMPONENTS);
        if (!components.contains(COMPONENT, NbtCompound.COMPOUND_TYPE)) return ItemStack.EMPTY;

        NbtList inventory = components.getCompound(COMPONENT)
                .getList(INVENTORY, NbtCompound.COMPOUND_TYPE);

        // A one-slot inventory written as a list. Anything past the first entry is not ours to guess at.
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = ItemStack.fromNbt(inventory.getCompound(i));
            if (!stack.isEmpty()) return stack;
        }

        return ItemStack.EMPTY;
    }
}
