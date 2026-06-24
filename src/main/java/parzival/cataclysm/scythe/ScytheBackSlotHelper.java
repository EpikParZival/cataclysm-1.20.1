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
    private static final String RETURN_POSE_TICKS_KEY = "CataclysmScytheReturnPoseTicks";
    private static final String RECALLING_KEY = "CataclysmScytheRecalling";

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
        if (backWeapon.isEmpty() || isThrownDisabledStack(backWeapon)) return false;
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static boolean isHoldingDisabledBackWeapon(PlayerEntity player) {
        if (!hasBackSlot(player)) return false;
        ItemStack backWeapon = getBackWeapon(player);
        return !backWeapon.isEmpty()
                && isThrownDisabledStack(backWeapon)
                && ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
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

    public static boolean returnToBackSlot(PlayerEntity player, ItemStack returningStack) {
        if (!hasBackSlot(player)) return false;
        ItemStack backWeapon = getBackWeapon(player);
        if (backWeapon.isEmpty() || !matchesThrownSource(backWeapon, returningStack)) return false;

        finishReturnedStack(backWeapon);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        returningStack.setCount(0);
        return true;
    }

    public static boolean returnToOriginalThrownSlot(PlayerEntity player, ItemStack returningStack, int returnSlot) {
        if (player == null || returningStack == null || returningStack.isEmpty()) return false;

        boolean restored = false;
        if (returnSlot == BACK_SLOT_RETURN_SLOT) {
            restored = restoreBackSlot(player, returningStack);
        } else if (returnSlot == -2) {
            restored = restoreOffhand(player, returningStack);
        } else if (returnSlot >= 0 && returnSlot < player.getInventory().main.size()) {
            restored = restoreMainSlot(player, returningStack, returnSlot);
        }

        if (!restored) restored = restoreBackSlot(player, returningStack);
        if (!restored) restored = restoreOffhand(player, returningStack);
        if (!restored) restored = restoreAnyMainSlot(player, returningStack);

        if (restored) {
            removeDuplicateThrownCopies(player, returningStack);
            returningStack.setCount(0);
        }

        return restored;
    }

    public static void restoreThrownStacksForDeath(PlayerEntity player) {
        if (player == null) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (isThrownDisabledStack(backWeapon)) {
                finishReturnedStack(backWeapon);
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (isThrownDisabledStack(offhand)) {
            finishReturnedStack(offhand);
            player.setStackInHand(Hand.OFF_HAND, offhand);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (isThrownDisabledStack(slotStack)) {
                finishReturnedStack(slotStack);
                player.getInventory().setStack(slot, slotStack);
            }
        }
    }

    private static boolean restoreBackSlot(PlayerEntity player, ItemStack returningStack) {
        if (!hasBackSlot(player)) return false;
        ItemStack backWeapon = getBackWeapon(player);
        if (!matchesThrownSource(backWeapon, returningStack)) return false;
        finishReturnedStack(backWeapon);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
        return true;
    }

    private static boolean restoreOffhand(PlayerEntity player, ItemStack returningStack) {
        ItemStack offhand = player.getOffHandStack();
        if (!matchesThrownSource(offhand, returningStack)) return false;
        finishReturnedStack(offhand);
        player.setStackInHand(Hand.OFF_HAND, offhand);
        return true;
    }

    private static boolean restoreMainSlot(PlayerEntity player, ItemStack returningStack, int slot) {
        ItemStack slotStack = player.getInventory().getStack(slot);
        if (!matchesThrownSource(slotStack, returningStack)) return false;
        finishReturnedStack(slotStack);
        player.getInventory().setStack(slot, slotStack);
        return true;
    }

    private static boolean restoreAnyMainSlot(PlayerEntity player, ItemStack returningStack) {
        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            if (restoreMainSlot(player, returningStack, slot)) {
                return true;
            }
        }
        return false;
    }

    private static void removeDuplicateThrownCopies(PlayerEntity player, ItemStack returningStack) {
        if (player == null || returningStack == null || returningStack.isEmpty()) return;
        UUID returningId = getThrowId(returningStack);
        if (returningId == null) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (isThrownDisabledStack(backWeapon) && returningId.equals(getThrowId(backWeapon))) {
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(ItemStack.EMPTY);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (isThrownDisabledStack(offhand) && returningId.equals(getThrowId(offhand))) {
            player.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (isThrownDisabledStack(slotStack) && returningId.equals(getThrowId(slotStack))) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
            }
        }
    }

    public static boolean shouldHideBackWeaponRender(ItemStack renderedStack) {
        return isThrownDisabledStack(renderedStack);
    }

    public static boolean shouldRenderAsEmptyHand(ItemStack renderedStack) {
        return isThrownDisabledStack(renderedStack);
    }

    public static boolean shouldUseRecallArmPose(ItemStack stack) {
        return isThrownRecallingStack(stack);
    }

    public static boolean isThrownRecallingStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(RECALLING_KEY);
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
        nbt.remove(RECALLING_KEY);
        nbt.remove(RETURN_POSE_TICKS_KEY);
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
        nbt.remove(RECALLING_KEY);
        nbt.remove(RETURN_POSE_TICKS_KEY);

        if (nbt.isEmpty()) {
            stack.setNbt(null);
        }
    }

    public static void finishReturnedStack(ItemStack stack) {
        clearThrownMarker(stack);
    }

    public static void markMatchingSourceRecalling(PlayerEntity player, ItemStack thrownStack) {
        if (player == null || thrownStack == null || thrownStack.isEmpty()) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (matchesThrownSource(backWeapon, thrownStack)) {
                markRecalling(backWeapon);
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (matchesThrownSource(offhand, thrownStack)) {
            markRecalling(offhand);
            player.setStackInHand(Hand.OFF_HAND, offhand);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (matchesThrownSource(slotStack, thrownStack)) {
                markRecalling(slotStack);
                player.getInventory().setStack(slot, slotStack);
            }
        }
    }

    private static void markRecalling(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!isThrownDisabledStack(stack)) return;
        stack.getOrCreateNbt().putBoolean(RECALLING_KEY, true);
    }

    public static boolean shouldKeepReturnArmPose(ItemStack stack) {
        return false;
    }

    public static void tickReturnArmPose(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;
        nbt.remove(RETURN_POSE_TICKS_KEY);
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
        copy.remove(RETURN_POSE_TICKS_KEY);
        copy.remove(RECALLING_KEY);
        return copy.isEmpty() ? null : copy;
    }
}
