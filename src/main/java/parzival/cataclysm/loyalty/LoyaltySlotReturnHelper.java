package parzival.cataclysm.loyalty;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Objects;
import java.util.UUID;

public final class LoyaltySlotReturnHelper {
    public static final int OFF_HAND_RETURN_SLOT = -2;
    public static final int BACK_SLOT_RETURN_SLOT = -3;

    private static final double RETURN_SEARCH_RANGE = 256.0D;
    private static final double DEATH_PROJECTILE_SEARCH_RANGE = 1024.0D;

    private static final String PLACEHOLDER_KEY = "CataclysmLoyaltyThrown";
    private static final String PROJECTILE_KEY = "CataclysmLoyaltyProjectile";
    private static final String THROW_ID_KEY = "CataclysmLoyaltyThrowId";
    private static final String RETURN_SLOT_KEY = "CataclysmLoyaltyReturnSlot";
    private static final String SYNTHETIC_LOYALTY_KEY = "CataclysmSyntheticLoyalty";
    private static final String RETURNING_KEY = "CataclysmLoyaltyReturning";

    private LoyaltySlotReturnHelper() {
    }

    public static boolean shouldUseSlotReturn(ItemStack stack) {
        return stack != null && !stack.isEmpty() && !isThrownPlaceholder(stack) && hasLoyaltyReturn(stack);
    }

    public static boolean hasLoyaltyReturn(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && (EnchantmentHelper.getLevel(Enchantments.LOYALTY, stack) > 0
                || stack.isIn(CataclysmLoyaltyTags.LOYALTY_RETURNING_ITEMS));
    }

    public static boolean needsSyntheticLoyalty(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && EnchantmentHelper.getLevel(Enchantments.LOYALTY, stack) <= 0
                && stack.isIn(CataclysmLoyaltyTags.LOYALTY_RETURNING_ITEMS);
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
        if (backWeapon.isEmpty() || isThrownPlaceholder(backWeapon)) return false;
        return ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static boolean isHoldingSameBackWeapon(PlayerEntity player, ItemStack stack) {
        if (!isHoldingBackWeapon(player) || stack == null || stack.isEmpty()) return false;
        ItemStack backWeapon = getBackWeapon(player);
        return !backWeapon.isEmpty() && sameItemAndNbt(backWeapon, stack);
    }

    public static void markBackWeaponThrown(PlayerEntity player, ItemStack thrownStack, UUID throwId) {
        if (!hasBackSlot(player) || thrownStack == null || thrownStack.isEmpty()) return;
        ItemStack backWeapon = thrownStack.copy();
        markThrownPlaceholder(backWeapon, throwId, BACK_SLOT_RETURN_SLOT);
        ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
    }

    public static void markThrownPlaceholder(ItemStack stack, UUID throwId, int returnSlot) {
        if (stack == null || stack.isEmpty()) return;
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(PLACEHOLDER_KEY, true);
        nbt.putBoolean(RETURNING_KEY, false);
        nbt.remove(PROJECTILE_KEY);
        nbt.remove(SYNTHETIC_LOYALTY_KEY);
        nbt.putInt(RETURN_SLOT_KEY, returnSlot);
        if (throwId != null) {
            nbt.putUuid(THROW_ID_KEY, throwId);
        }
    }

    public static void markProjectileStack(ItemStack stack, UUID throwId, int returnSlot) {
        if (stack == null || stack.isEmpty()) return;
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(PROJECTILE_KEY, true);
        nbt.remove(PLACEHOLDER_KEY);
        nbt.remove(RETURNING_KEY);
        nbt.remove(SYNTHETIC_LOYALTY_KEY);
        nbt.putInt(RETURN_SLOT_KEY, returnSlot);
        if (throwId != null) {
            nbt.putUuid(THROW_ID_KEY, throwId);
        }
    }

    public static void markSyntheticLoyalty(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        stack.getOrCreateNbt().putBoolean(SYNTHETIC_LOYALTY_KEY, true);
    }

    public static boolean shouldHideStack(ItemStack stack) {
        return isThrownPlaceholder(stack);
    }

    public static boolean shouldRenderEmptyFirstPersonHand(ItemStack stack) {
        return isThrownPlaceholder(stack);
    }

    public static boolean shouldHideBackWeaponRender(ItemStack stack) {
        return isThrownPlaceholder(stack);
    }

    public static boolean isThrownPlaceholder(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(PLACEHOLDER_KEY);
    }

    public static boolean isReturningProjectileStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(PROJECTILE_KEY);
    }

    public static boolean shouldUseRecallArmPose(ItemStack stack) {
        if (!isThrownPlaceholder(stack) || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(RETURNING_KEY);
    }

    public static int getReturnSlot(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return Integer.MIN_VALUE;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(RETURN_SLOT_KEY, NbtElement.NUMBER_TYPE)) return Integer.MIN_VALUE;
        return nbt.getInt(RETURN_SLOT_KEY);
    }

    public static UUID getThrowId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return null;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.containsUuid(THROW_ID_KEY)) return null;
        return nbt.getUuid(THROW_ID_KEY);
    }

    public static boolean requestImmediateReturn(World world, PlayerEntity player, ItemStack placeholderStack) {
        if (world == null || player == null || !isThrownPlaceholder(placeholderStack)) return false;
        UUID throwId = getThrowId(placeholderStack);
        if (throwId == null) return false;

        Box searchBox = player.getBoundingBox().expand(RETURN_SEARCH_RANGE);
        for (TridentEntity trident : world.getEntitiesByClass(TridentEntity.class, searchBox, entity -> true)) {
            if (!(trident instanceof LoyaltyReturnController controller)) continue;
            if (!(trident.getOwner() instanceof PlayerEntity owner) || !owner.getUuid().equals(player.getUuid())) continue;

            ItemStack projectileStack = controller.cataclysm$getLoyaltyProjectileStack();
            if (!isReturningProjectileStack(projectileStack)) continue;
            if (!throwId.equals(getThrowId(projectileStack))) continue;

            controller.cataclysm$forceLoyaltyReturn();
            markMatchingPlaceholderReturning(player, projectileStack, true);
            return true;
        }

        return false;
    }

    public static void markMatchingPlaceholderReturning(PlayerEntity player, ItemStack returningStack, boolean returning) {
        if (player == null || returningStack == null || returningStack.isEmpty()) return;
        UUID returningId = getThrowId(returningStack);
        if (returningId == null) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (isThrownPlaceholder(backWeapon) && returningId.equals(getThrowId(backWeapon))) {
                setReturningMarker(backWeapon, returning);
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (isThrownPlaceholder(offhand) && returningId.equals(getThrowId(offhand))) {
            setReturningMarker(offhand, returning);
            player.setStackInHand(Hand.OFF_HAND, offhand);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (isThrownPlaceholder(slotStack) && returningId.equals(getThrowId(slotStack))) {
                setReturningMarker(slotStack, returning);
                player.getInventory().setStack(slot, slotStack);
            }
        }
    }

    public static boolean returnToOriginalThrownSlot(PlayerEntity player, ItemStack returningStack) {
        if (player == null || returningStack == null || returningStack.isEmpty()) return false;

        int returnSlot = getReturnSlot(returningStack);
        boolean restored = false;

        if (returnSlot == BACK_SLOT_RETURN_SLOT) {
            restored = restoreBackSlot(player, returningStack);
        } else if (returnSlot == OFF_HAND_RETURN_SLOT) {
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
            return true;
        }

        ItemStack fallback = cleanReturnedCopy(returningStack);
        if (!fallback.isEmpty() && player.getInventory().insertStack(fallback)) {
            returningStack.setCount(0);
            return true;
        }

        return false;
    }

    public static void restoreThrownPlaceholdersForDeath(PlayerEntity player) {
        if (player == null) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (isThrownPlaceholder(backWeapon)) {
                finishReturnedStack(backWeapon);
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(backWeapon);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (isThrownPlaceholder(offhand)) {
            finishReturnedStack(offhand);
            player.setStackInHand(Hand.OFF_HAND, offhand);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (isThrownPlaceholder(slotStack)) {
                finishReturnedStack(slotStack);
                player.getInventory().setStack(slot, slotStack);
            }
        }
    }

    public static void discardOwnedProjectilesForDeath(PlayerEntity player) {
        if (player == null || player.getWorld().isClient) return;

        UUID playerId = player.getUuid();
        Box searchBox = player.getBoundingBox().expand(DEATH_PROJECTILE_SEARCH_RANGE);
        for (TridentEntity trident : player.getWorld().getEntitiesByClass(TridentEntity.class, searchBox, entity -> true)) {
            if (!(trident.getOwner() instanceof PlayerEntity owner) || !owner.getUuid().equals(playerId)) continue;
            if (!(trident instanceof LoyaltyReturnController controller)) continue;

            ItemStack projectileStack = controller.cataclysm$getLoyaltyProjectileStack();
            if (!isReturningProjectileStack(projectileStack)) continue;

            trident.discard();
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
        UUID returningId = getThrowId(returningStack);
        if (returningId == null) return;

        if (hasBackSlot(player)) {
            ItemStack backWeapon = getBackWeapon(player);
            if (isThrownPlaceholder(backWeapon) && returningId.equals(getThrowId(backWeapon))) {
                ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).setBackWeapon(ItemStack.EMPTY);
            }
        }

        ItemStack offhand = player.getOffHandStack();
        if (isThrownPlaceholder(offhand) && returningId.equals(getThrowId(offhand))) {
            player.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
        }

        for (int slot = 0; slot < player.getInventory().main.size(); slot++) {
            ItemStack slotStack = player.getInventory().getStack(slot);
            if (isThrownPlaceholder(slotStack) && returningId.equals(getThrowId(slotStack))) {
                player.getInventory().setStack(slot, ItemStack.EMPTY);
            }
        }
    }

    private static boolean matchesThrownSource(ItemStack sourceStack, ItemStack returningStack) {
        if (sourceStack == null || sourceStack.isEmpty() || returningStack == null || returningStack.isEmpty()) return false;

        UUID sourceId = getThrowId(sourceStack);
        UUID returningId = getThrowId(returningStack);
        if (sourceId != null && returningId != null) {
            return sourceId.equals(returningId);
        }

        return sameItemAndNbt(sourceStack, returningStack);
    }

    private static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) return false;
        if (!first.isOf(second.getItem())) return false;
        return Objects.equals(cleanComparableNbt(first), cleanComparableNbt(second));
    }

    private static void setReturningMarker(ItemStack stack, boolean returning) {
        if (!isThrownPlaceholder(stack)) return;
        stack.getOrCreateNbt().putBoolean(RETURNING_KEY, returning);
    }

    private static ItemStack cleanReturnedCopy(ItemStack stack) {
        ItemStack copy = stack.copy();
        finishReturnedStack(copy);
        return copy;
    }

    private static void finishReturnedStack(ItemStack stack) {
        clearReturnMarkers(stack);
    }

    private static void clearReturnMarkers(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;

        boolean syntheticLoyalty = nbt.getBoolean(SYNTHETIC_LOYALTY_KEY);
        nbt.remove(PLACEHOLDER_KEY);
        nbt.remove(PROJECTILE_KEY);
        nbt.remove(THROW_ID_KEY);
        nbt.remove(RETURN_SLOT_KEY);
        nbt.remove(SYNTHETIC_LOYALTY_KEY);
        nbt.remove(RETURNING_KEY);

        if (syntheticLoyalty) {
            removeSyntheticLoyalty(nbt);
        }

        if (nbt.isEmpty()) {
            stack.setNbt(null);
        }
    }

    private static void removeSyntheticLoyalty(NbtCompound nbt) {
        if (!nbt.contains("Enchantments", NbtElement.LIST_TYPE)) return;

        NbtList enchantments = nbt.getList("Enchantments", NbtElement.COMPOUND_TYPE);
        for (int index = enchantments.size() - 1; index >= 0; index--) {
            NbtCompound enchantment = enchantments.getCompound(index);
            if ("minecraft:loyalty".equals(enchantment.getString("id"))) {
                enchantments.remove(index);
            }
        }

        if (enchantments.isEmpty()) {
            nbt.remove("Enchantments");
        }
    }

    private static NbtCompound cleanComparableNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return null;
        NbtCompound original = stack.getNbt();
        if (original == null) return null;

        NbtCompound copy = original.copy();
        boolean syntheticLoyalty = copy.getBoolean(SYNTHETIC_LOYALTY_KEY);
        copy.remove(PLACEHOLDER_KEY);
        copy.remove(PROJECTILE_KEY);
        copy.remove(THROW_ID_KEY);
        copy.remove(RETURN_SLOT_KEY);
        copy.remove(SYNTHETIC_LOYALTY_KEY);
        copy.remove(RETURNING_KEY);

        if (syntheticLoyalty) {
            removeSyntheticLoyalty(copy);
        }

        return copy.isEmpty() ? null : copy;
    }
}
