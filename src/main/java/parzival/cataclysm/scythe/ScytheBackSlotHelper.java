package parzival.cataclysm.scythe;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

import java.util.Objects;
import java.util.UUID;

public final class ScytheBackSlotHelper {
    public static final int BACK_SLOT_RETURN_SLOT = -3;

    private static final String THROWN_DISABLED_KEY = "CataclysmScytheThrown";
    private static final String THROWN_ID_KEY = "CataclysmScytheThrowId";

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
        return isThrownDisabledStack(getBackWeapon(player));
    }

    public static boolean disableBackWeapon(PlayerEntity player, ItemStack thrownStack) {
        if (!hasBackSlot(player)) {
            return false;
        }

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty()) {
            return false;
        }

        UUID throwId = getThrowId(thrownStack);
        if (throwId == null) {
            throwId = UUID.randomUUID();
        }

        markStackThrown(backWeapon, throwId);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        return true;
    }

    public static void clearBackWeaponDisabled(PlayerEntity player) {
        if (!hasBackSlot(player)) {
            return;
        }

        ItemStack backWeapon = getBackWeapon(player);
        if (clearThrownMarker(backWeapon)) {
            ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        }
    }

    /**
     * Kept for older call sites. This does not remove the item from Arsenal's back slot.
     * It only marks the back-slot weapon as thrown/disabled.
     */
    public static boolean removeBackWeapon(PlayerEntity player) {
        return disableBackWeapon(player, getBackWeapon(player));
    }

    public static boolean returnToBackSlot(PlayerEntity player, ItemStack returningStack) {
        if (!hasBackSlot(player) || returningStack == null || returningStack.isEmpty()) {
            return false;
        }

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty()) {
            return false;
        }

        if (!matchesThrownSource(backWeapon, returningStack)) {
            return false;
        }

        clearThrownMarker(backWeapon);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        returningStack.setCount(0);
        return true;
    }

    public static boolean returnToOriginalThrownSlot(PlayerEntity player, ItemStack returningStack, int returnSlot) {
        if (player == null || returningStack == null || returningStack.isEmpty()) {
            return false;
        }

        if (returnSlot == BACK_SLOT_RETURN_SLOT && returnToBackSlot(player, returningStack)) {
            return true;
        }

        if (returnSlot == -2) {
            ItemStack offhand = player.getOffHandStack();
            if (matchesThrownSource(offhand, returningStack)) {
                clearThrownMarker(offhand);
                player.setStackInHand(net.minecraft.util.Hand.OFF_HAND, offhand);
                returningStack.setCount(0);
                return true;
            }
        }

        if (returnSlot >= 0 && returnSlot < player.getInventory().main.size()) {
            ItemStack slottedStack = player.getInventory().getStack(returnSlot);
            if (matchesThrownSource(slottedStack, returningStack)) {
                clearThrownMarker(slottedStack);
                player.getInventory().setStack(returnSlot, slottedStack);
                returningStack.setCount(0);
                return true;
            }
        }

        for (int i = 0; i < player.getInventory().main.size(); i++) {
            ItemStack inventoryStack = player.getInventory().main.get(i);
            if (matchesThrownSource(inventoryStack, returningStack)) {
                clearThrownMarker(inventoryStack);
                player.getInventory().main.set(i, inventoryStack);
                returningStack.setCount(0);
                return true;
            }
        }

        ItemStack backWeapon = getBackWeapon(player);
        if (matchesThrownSource(backWeapon, returningStack)) {
            clearThrownMarker(backWeapon);
            ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
            returningStack.setCount(0);
            return true;
        }

        return false;
    }

    public static boolean shouldHideBackWeaponRender(PlayerEntity player, ItemStack renderedStack) {
        if (player == null || renderedStack == null || renderedStack.isEmpty()) {
            return false;
        }
        return isThrownDisabledStack(renderedStack);
    }

    public static boolean shouldRenderAsEmptyHand(ItemStack stack) {
        return isThrownDisabledStack(stack);
    }

    public static boolean isThrownDisabledStack(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && stack.hasNbt()
                && stack.getNbt() != null
                && stack.getNbt().getBoolean(THROWN_DISABLED_KEY);
    }

    public static UUID markStackThrown(ItemStack stack) {
        UUID throwId = UUID.randomUUID();
        markStackThrown(stack, throwId);
        return throwId;
    }

    public static void markStackThrown(ItemStack stack, UUID throwId) {
        if (stack == null || stack.isEmpty() || throwId == null) {
            return;
        }

        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(THROWN_DISABLED_KEY, true);
        nbt.putUuid(THROWN_ID_KEY, throwId);
    }

    public static boolean clearThrownMarker(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt() || stack.getNbt() == null) {
            return false;
        }

        NbtCompound nbt = stack.getNbt().copy();
        boolean changed = false;

        if (nbt.contains(THROWN_DISABLED_KEY)) {
            nbt.remove(THROWN_DISABLED_KEY);
            changed = true;
        }

        if (nbt.containsUuid(THROWN_ID_KEY)) {
            nbt.remove(THROWN_ID_KEY);
            changed = true;
        }

        if (changed) {
            stack.setNbt(nbt.isEmpty() ? null : nbt);
        }

        return changed;
    }

    public static UUID getThrowId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt() || stack.getNbt() == null) {
            return null;
        }

        NbtCompound nbt = stack.getNbt();
        return nbt.containsUuid(THROWN_ID_KEY) ? nbt.getUuid(THROWN_ID_KEY) : null;
    }

    public static boolean matchesThrownSource(ItemStack sourceStack, ItemStack returningStack) {
        if (sourceStack == null || returningStack == null || sourceStack.isEmpty() || returningStack.isEmpty()) {
            return false;
        }

        UUID sourceId = getThrowId(sourceStack);
        UUID returningId = getThrowId(returningStack);
        if (sourceId != null && returningId != null) {
            return sourceId.equals(returningId);
        }

        return sameItemAndNbt(sourceStack, returningStack);
    }

    public static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) {
            return false;
        }
        return first.isOf(second.getItem()) && Objects.equals(cleanComparableNbt(first), cleanComparableNbt(second));
    }

    private static NbtCompound cleanComparableNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt() || stack.getNbt() == null) {
            return null;
        }

        NbtCompound nbt = stack.getNbt().copy();
        nbt.remove(THROWN_DISABLED_KEY);
        nbt.remove(THROWN_ID_KEY);
        return nbt.isEmpty() ? null : nbt;
    }
}
