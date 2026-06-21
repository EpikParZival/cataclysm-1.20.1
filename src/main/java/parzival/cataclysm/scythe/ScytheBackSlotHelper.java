package parzival.cataclysm.scythe;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class ScytheBackSlotHelper {
    public static final int BACK_SLOT_RETURN_SLOT = -3;

    private static final String DISABLED_BACK_SLOT_KEY = "CataclysmBackSlotThrown";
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
        if (!hasBackSlot(player)) {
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

        ItemStack currentBackWeapon = getBackWeapon(player);
        if (hasDisabledBackSlotMarker(currentBackWeapon)) {
            return true;
        }

        ItemStack disabledStack = DISABLED_BACK_WEAPONS.get(player.getUuid());
        if (disabledStack == null || disabledStack.isEmpty()) {
            return false;
        }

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

        var component = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
        ItemStack backWeapon = component.getBackWeapon();
        if (backWeapon.isEmpty()) {
            return false;
        }

        ItemStack disabledStack = thrownStack == null || thrownStack.isEmpty() ? backWeapon : thrownStack;
        if (!sameItemAndNbt(backWeapon, disabledStack)) {
            return false;
        }

        ItemStack markedBackWeapon = backWeapon.copy();
        markedBackWeapon.getOrCreateNbt().putBoolean(DISABLED_BACK_SLOT_KEY, true);
        component.setBackWeapon(markedBackWeapon);

        DISABLED_BACK_WEAPONS.put(player.getUuid(), withoutDisabledBackSlotMarker(markedBackWeapon));
        return true;
    }

    public static void clearBackWeaponDisabled(PlayerEntity player) {
        if (player == null) {
            return;
        }

        DISABLED_BACK_WEAPONS.remove(player.getUuid());

        if (hasBackSlot(player)) {
            var component = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
            ItemStack backWeapon = component.getBackWeapon();
            if (hasDisabledBackSlotMarker(backWeapon)) {
                component.setBackWeapon(withoutDisabledBackSlotMarker(backWeapon));
            }
        }
    }

    /**
     * Kept for existing call sites. This does not remove the item from Arsenal's back slot.
     * It only marks the back-slot weapon as thrown/disabled.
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
            ItemStack returnedStack = withoutDisabledBackSlotMarker(stack);
            component.setBackWeapon(returnedStack);
            clearBackWeaponDisabled(player);
            stack.setCount(0);
            return true;
        }

        if (sameItemAndNbt(backWeapon, stack)) {
            component.setBackWeapon(withoutDisabledBackSlotMarker(backWeapon));
            clearBackWeaponDisabled(player);
            stack.setCount(0);
            return true;
        }

        return false;
    }

    public static boolean shouldHideBackWeaponRender(PlayerEntity player, ItemStack renderedStack) {
        if (player == null || renderedStack == null || renderedStack.isEmpty()) {
            return false;
        }
        if (!isBackWeaponDisabled(player)) {
            return false;
        }
        return sameItemAndNbt(getBackWeapon(player), renderedStack);
    }

    public static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) {
            return false;
        }
        return first.isOf(second.getItem()) && Objects.equals(cleanComparableNbt(first), cleanComparableNbt(second));
    }

    private static boolean hasDisabledBackSlotMarker(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && stack.hasNbt()
                && stack.getNbt() != null
                && stack.getNbt().getBoolean(DISABLED_BACK_SLOT_KEY);
    }

    private static ItemStack withoutDisabledBackSlotMarker(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack copy = stack.copy();
        NbtCompound nbt = copy.getNbt();
        if (nbt != null && nbt.contains(DISABLED_BACK_SLOT_KEY)) {
            nbt = nbt.copy();
            nbt.remove(DISABLED_BACK_SLOT_KEY);
            copy.setNbt(nbt.isEmpty() ? null : nbt);
        }
        return copy;
    }

    private static NbtCompound cleanComparableNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt() || stack.getNbt() == null) {
            return null;
        }

        NbtCompound nbt = stack.getNbt().copy();
        nbt.remove(DISABLED_BACK_SLOT_KEY);
        return nbt.isEmpty() ? null : nbt;
    }
}
