package parzival.cataclysm.scythe;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class ScytheBackSlotHelper {
    public static final int BACK_SLOT_RETURN_SLOT = -3;

    private static final Map<UUID, ItemStack> DISABLED_BACK_WEAPONS = new HashMap<>();

    private ScytheBackSlotHelper() {
    }

    public static boolean hasBackSlot(PlayerEntity player) {
        return player != null && ArsenalComponents.BACK_WEAPON_COMPONENT.isProvidedBy(player);
    }

    public static ItemStack getBackWeapon(PlayerEntity player) {
        if (!hasBackSlot(player)) {
            return ItemStack.EMPTY;
        }

        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).getBackWeapon();
    }

    public static boolean isHoldingBackWeapon(PlayerEntity player) {
        if (!hasBackSlot(player) || isBackWeaponDisabled(player)) {
            return false;
        }

        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static boolean isHoldingSameBackWeapon(PlayerEntity player, ItemStack stack) {
        if (!isHoldingBackWeapon(player)) {
            return false;
        }

        return sameItemAndNbt(getBackWeapon(player), stack);
    }

    public static boolean isBackWeaponDisabled(PlayerEntity player) {
        if (player == null) {
            return false;
        }

        ItemStack disabledStack = DISABLED_BACK_WEAPONS.get(player.getUuid());
        if (disabledStack == null || disabledStack.isEmpty()) {
            return false;
        }

        ItemStack currentBackWeapon = getBackWeapon(player);
        if (!sameItemAndNbt(disabledStack, currentBackWeapon)) {
            DISABLED_BACK_WEAPONS.remove(player.getUuid());
            return false;
        }

        return true;
    }

    public static boolean disableBackWeapon(PlayerEntity player, ItemStack thrownStack) {
        if (!hasBackSlot(player)) {
            return false;
        }

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty()) {
            return false;
        }

        ItemStack disabledStack = thrownStack == null || thrownStack.isEmpty() ? backWeapon : thrownStack;
        if (!sameItemAndNbt(backWeapon, disabledStack)) {
            return false;
        }

        DISABLED_BACK_WEAPONS.put(player.getUuid(), disabledStack.copy());
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setHoldingBackWeapon(false);
        return true;
    }

    public static void clearBackWeaponDisabled(PlayerEntity player) {
        if (player == null) {
            return;
        }

        DISABLED_BACK_WEAPONS.remove(player.getUuid());
    }

    /**
     * Kept for existing call sites. This no longer removes the item from Arsenal's back slot.
     * It only marks the back-slot weapon as thrown/disabled and hides it from the hand.
     */
    public static boolean removeBackWeapon(PlayerEntity player) {
        return disableBackWeapon(player, getBackWeapon(player));
    }

    public static boolean returnToBackSlot(PlayerEntity player, ItemStack stack) {
        if (!hasBackSlot(player) || stack == null || stack.isEmpty()) {
            return false;
        }

        var component = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
        ItemStack backWeapon = component.getBackWeapon();

        if (backWeapon.isEmpty()) {
            component.setBackWeapon(stack.copy());
            component.setHoldingBackWeapon(false);
            clearBackWeaponDisabled(player);
            stack.setCount(0);
            return true;
        }

        if (sameItemAndNbt(backWeapon, stack)) {
            component.setHoldingBackWeapon(false);
            clearBackWeaponDisabled(player);
            stack.setCount(0);
            return true;
        }

        return false;
    }

    public static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        return !first.isEmpty()
                && !second.isEmpty()
                && first.isOf(second.getItem())
                && Objects.equals(first.getNbt(), second.getNbt());
    }
}
