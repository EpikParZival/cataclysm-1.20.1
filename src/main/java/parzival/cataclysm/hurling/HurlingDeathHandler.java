package parzival.cataclysm.hurling;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

/**
 * When a player dies while a scythe is thrown, the placeholder stacks are
 * restored to real scythes before death drops are computed, and the in-flight
 * scythe entities are discarded so the weapon can't be duplicated.
 */
public final class HurlingDeathHandler {
    private static final double DEATH_SCYTHE_SEARCH_RANGE = 1024.0D;

    private HurlingDeathHandler() {
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (entity instanceof ServerPlayerEntity player) {
                HurlingBackSlotHelper.restoreThrownStacksForDeath(player);
                discardOwnedHurledWeapons(player);
            }
            return true;
        });
    }

    private static void discardOwnedHurledWeapons(ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(DEATH_SCYTHE_SEARCH_RANGE);
        for (HurledWeaponEntity scythe : player.getWorld().getEntitiesByClass(HurledWeaponEntity.class, searchBox, entity -> {
            if (!(entity.getOwner() instanceof PlayerEntity owner)) return false;
            return owner.getUuid().equals(player.getUuid()) && HurlingBackSlotHelper.isThrownDisabledStack(entity.getStack());
        })) {
            scythe.discard();
        }
    }
}
