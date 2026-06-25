package parzival.cataclysm.character.type.valtr.ability;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Grants full immunity to magic damage — vanilla's {@code minecraft:magic} and
 * {@code minecraft:indirect_magic} damage types (harmful potions, evoker fangs,
 * and similar magic-sourced hits). There's no {@code IS_MAGIC} damage-type tag
 * in vanilla, so both types are checked explicitly.
 */
public final class MagicProtection {

    private static Predicate<ServerPlayerEntity> immuneCheck = p -> false;
    private static boolean registered = false;

    private MagicProtection() {}

    public static void register(Predicate<ServerPlayerEntity> immuneCheck) {
        MagicProtection.immuneCheck = immuneCheck;

        if (registered) return;
        registered = true;

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (!immuneCheck.test(player)) return true;
            return !source.isOf(DamageTypes.MAGIC) && !source.isOf(DamageTypes.INDIRECT_MAGIC);
        });
    }
}
