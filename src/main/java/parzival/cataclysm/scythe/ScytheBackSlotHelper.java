package parzival.cataclysm.scythe;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;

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
        if (!hasBackSlot(player)) return ItemStack.EMPTY;
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).getBackWeapon();
    }

    public static boolean isHoldingBackWeapon(PlayerEntity player) {
        if (!hasBackSlot(player)) return false;
        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty()) return false;
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static boolean isHoldingSameBackWeapon(PlayerEntity player, ItemStack stack) {
        if (!isHoldingBackWeapon(player) || stack == null || stack.isEmpty()) return false;
        ItemStack backWeapon = getBackWeapon(player);
        return !backWeapon.isEmpty() && sameItemAndNbt(backWeapon, stack);
    }

    public static boolean isBackWeaponDisabled(PlayerEntity player) {
        return isThrownDisabledStack(getBackWeapon(player));
    }

    public static void disableBackWeapon(PlayerEntity player, ItemStack thrownStack) {
        if (!hasBackSlot(player)) return;

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty()) return;

        UUID throwId = getThrowId(thrownStack);
        if (throwId == null) {
            throwId = UUID.randomUUID();
            markStackThrown(thrownStack, throwId);
        }

        markStackThrown(backWeapon, throwId);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
    }

    public static void clearBackWeaponDisabled(PlayerEntity player, ItemStack returningStack) {
        if (!hasBackSlot(player)) return;

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty() || !matchesThrownSource(backWeapon, returningStack)) return;

        clearThrownMarker(backWeapon);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
    }

    public static boolean returnToBackSlot(PlayerEntity player, ItemStack returningStack) {
        if (!hasBackSlot(player)) return false;

        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty() || !matchesThrownSource(backWeapon, returningStack)) return false;

        clearThrownMarker(backWeapon);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        returningStack.setCount(0);
        return true;
    }

    public static boolean returnToOriginalThrownSlot(PlayerEntity player, ItemStack returningStack, int returnSlot) {
        if (player == null || returningStack == null || returningStack.isEmpty()) return false;

        if (returnSlot == BACK_SLOT_RETURN_SLOT && returnToBackSlot(player, returningStack)) {
            return true;
        }

        if (returnSlot == -2) {
            ItemStack offhand = player.getOffHandStack();
            if (matchesThrownSource(offhand, returningStack)) {
                clearThrownMarker(offhand);
                player.setStackInHand(Hand.OFF_HAND, offhand);
                returningStack.setCount(0);
                return true;
            }
        }

        if (returnSlot >= 0 && returnSlot < player.getInventory().main.size()) {
            ItemStack slotStack = player.getInventory().getStack(returnSlot);
            if (matchesThrownSource(slotStack, returningStack)) {
                clearThrownMarker(slotStack);
                player.getInventory().setStack(returnSlot, slotStack);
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

        ItemStack offhand = player.getOffHandStack();
        if (matchesThrownSource(offhand, returningStack)) {
            clearThrownMarker(offhand);
            player.setStackInHand(Hand.OFF_HAND, offhand);
            returningStack.setCount(0);
            return true;
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (matchesThrownSource(slotStack, returningStack)) {
                clearThrownMarker(slotStack);
                player.getInventory().setStack(slot, slotStack);
                returningStack.setCount(0);
                return true;
            }
        }

        return false;
    }

    public static boolean shouldHideBackWeaponRender(PlayerEntity player, ItemStack renderedStack) {
        return isThrownDisabledStack(renderedStack);
    }

    public static boolean shouldRenderAsEmptyHand(ItemStack renderedStack) {
        return isThrownDisabledStack(renderedStack);
    }

    public static boolean isThrownDisabledStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(THROWN_DISABLED_KEY);
    }

    public static void markStackThrown(ItemStack stack) {
        markStackThrown(stack, UUID.randomUUID());
    }

    public static void markStackThrown(ItemStack stack, UUID throwId) {
        if (stack == null || stack.isEmpty()) return;
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(THROWN_DISABLED_KEY, true);
        if (throwId != null) {
            nbt.putUuid(THROWN_ID_KEY, throwId);
        }
    }

    public static void clearThrownMarker(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return;

        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;

        nbt.remove(THROWN_DISABLED_KEY);
        nbt.remove(THROWN_ID_KEY);

        if (nbt.isEmpty()) {
            stack.setNbt(null);
        }
    }

    public static UUID getThrowId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return null;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.containsUuid(THROWN_ID_KEY)) return null;
        return nbt.getUuid(THROWN_ID_KEY);
    }

    public static boolean matchesThrownSource(ItemStack sourceStack, ItemStack returningStack) {
        if (sourceStack == null || sourceStack.isEmpty() || returningStack == null || returningStack.isEmpty()) return false;

        UUID sourceId = getThrowId(sourceStack);
        UUID returningId = getThrowId(returningStack);
        if (sourceId != null && returningId != null) {
            return sourceId.equals(returningId);
        }

        return sameItemAndNbt(sourceStack, returningStack);
    }

    public static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) return false;
        if (!first.isOf(second.getItem())) return false;
        return Objects.equals(cleanComparableNbt(first), cleanComparableNbt(second));
    }

    private static NbtCompound cleanComparableNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return null;

        NbtCompound original = stack.getNbt();
        if (original == null) return null;

        NbtCompound copy = original.copy();
        copy.remove(THROWN_DISABLED_KEY);
        copy.remove(THROWN_ID_KEY);
        return copy.isEmpty() ? null : copy;
    }
}
