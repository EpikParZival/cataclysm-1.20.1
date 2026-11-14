package parzival.cataclysm.character.build.power.iceprotection;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Grants full immunity to freezing/cold damage (powder snow and similar —
 * vanilla's {@code IS_FREEZING} damage-type tag) and keeps the protected
 * player from visibly icing over in the first place.
 */
public final class IceProtection {

    private static Predicate<ServerPlayerEntity> immuneCheck = p -> false;
    private static boolean registered = false;

    private IceProtection() {}

    public static void register(Predicate<ServerPlayerEntity> immuneCheck) {
        IceProtection.immuneCheck = immuneCheck;

        if (registered) return;
        registered = true;

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (!immuneCheck.test(player)) return true;
            return !source.isIn(DamageTypeTags.IS_FREEZING);
        });
    }

    /** Called every tick: clears any accumulated freeze ticks so the frost overlay never builds up. */
    public static void applyTo(ServerPlayerEntity player) {
        if (player.getFrozenTicks() > 0) {
            player.setFrozenTicks(0);
        }
    }
}
