package parzival.cataclysm.character.build.domain.overlay.mage;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.damage.MagicDamage;

import java.util.function.Predicate;

/**
 * Grants full immunity to magic damage (harmful potions, evoker fangs, modded
 * magic like Malum's staff bolts — see {@link MagicDamage} for what qualifies).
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
            return !MagicDamage.isMagic(source);
        });
    }
}
