package parzival.cataclysm.loyalty;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * When a player dies while a loyalty weapon is thrown, the placeholder stacks
 * are restored to the real item before death drops are computed, and the
 * in-flight projectiles are discarded so the weapon can't be duplicated.
 */
public final class LoyaltyDeathHandler {
    private LoyaltyDeathHandler() {
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (entity instanceof ServerPlayerEntity player) {
                LoyaltySlotReturnHelper.restoreThrownPlaceholdersForDeath(player);
                LoyaltySlotReturnHelper.discardOwnedProjectilesForDeath(player);
            }
            return true;
        });
    }
}
