package parzival.cataclysm.scythe;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.Objects;

public final class ScytheBackSlotHelper {
    public static final int BACK_SLOT_RETURN_SLOT = -3;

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
        return hasBackSlot(player) && ArsenalComponents.BACK_WEAPON_COMPONENT.get(player).isHoldingBackWeapon();
    }

    public static boolean isHoldingSameBackWeapon(PlayerEntity player, ItemStack stack) {
        if (!isHoldingBackWeapon(player)) return false;
        return sameItemAndNbt(getBackWeapon(player), stack);
    }

    public static boolean removeBackWeapon(PlayerEntity player) {
        if (!hasBackSlot(player)) return false;
        var component = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
        if (component.getBackWeapon().isEmpty()) return false;
        component.setBackWeapon(ItemStack.EMPTY);
        component.setHoldingBackWeapon(false);
        return true;
    }

    public static boolean returnToBackSlot(PlayerEntity player, ItemStack stack) {
        if (!hasBackSlot(player) || stack.isEmpty()) return false;
        var component = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
        if (!component.getBackWeapon().isEmpty()) return false;
        component.setBackWeapon(stack.copy());
        component.setHoldingBackWeapon(false);
        stack.setCount(0);
        return true;
    }

    public static boolean sameItemAndNbt(ItemStack first, ItemStack second) {
        return !first.isEmpty()
                && !second.isEmpty()
                && first.isOf(second.getItem())
                && Objects.equals(first.getNbt(), second.getNbt());
    }
}
