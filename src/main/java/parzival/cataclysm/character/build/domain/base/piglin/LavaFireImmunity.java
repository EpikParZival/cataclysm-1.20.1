package parzival.cataclysm.character.build.domain.base.piglin;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Grants full immunity to fire and lava damage and keeps the protected player
 * from visibly catching fire in the first place.
 *
 * <p>{@code DamageTypeTags.IS_FIRE} covers both standing-in-fire/on-fire damage
 * and lava damage, so a single tag check handles everything.</p>
 */
public final class LavaFireImmunity {

    private static Predicate<ServerPlayerEntity> immuneCheck = p -> false;
    private static boolean registered = false;

    private LavaFireImmunity() {}

    public static void register(Predicate<ServerPlayerEntity> immuneCheck) {
        LavaFireImmunity.immuneCheck = immuneCheck;

        if (registered) return;
        registered = true;

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (!immuneCheck.test(player)) return true;
            return !source.isIn(DamageTypeTags.IS_FIRE);
        });
    }

    /** Called every tick: extinguishes the player immediately so fire never lingers visually. */
    public static void applyTo(ServerPlayerEntity player) {
        if (player.isOnFire() || player.getFireTicks() > 0) {
            player.setFireTicks(0);
            player.extinguish();
        }
    }
}
