package parzival.cataclysm.power;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import parzival.cataclysm.index.CataclysmComponents;
import parzival.cataclysm.index.CataclysmItems;

public final class PowerAccess {
    private PowerAccess() {
    }

    public static boolean hasPower(PlayerEntity player, String powerId) {
        return CataclysmComponents.POWERS.get(player).hasPower(powerId);
    }

    public static boolean isPillagerKing(PlayerEntity player) {
        return hasPower(player, PowerIds.PILLAGER_KING);
    }

    public static boolean isHoldingRaidHorn(PlayerEntity player) {
        ItemStack mainHand = player.getMainHandStack();
        ItemStack offHand = player.getOffHandStack();

        return mainHand.isOf(CataclysmItems.PILLAGER_RAID_HORN)
                || offHand.isOf(CataclysmItems.PILLAGER_RAID_HORN);
    }

    public static Hand getRaidHornHand(PlayerEntity player) {
        if (player.getMainHandStack().isOf(CataclysmItems.PILLAGER_RAID_HORN)) {
            return Hand.MAIN_HAND;
        }
        if (player.getOffHandStack().isOf(CataclysmItems.PILLAGER_RAID_HORN)) {
            return Hand.OFF_HAND;
        }
        return null;
    }

    public static boolean canUsePillagerKingPowers(PlayerEntity player) {
        return isPillagerKing(player) && isHoldingRaidHorn(player);
    }
}