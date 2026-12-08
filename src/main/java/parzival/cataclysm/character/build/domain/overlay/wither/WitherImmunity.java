package parzival.cataclysm.character.build.domain.overlay.wither;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Strips the Wither status effect from the protected player the instant it lands,
 * so the Wither boss can still fight him but can never actually wither him down.
 */
public final class WitherImmunity {

    private WitherImmunity() {}

    public static void applyTo(ServerPlayerEntity player) {
        if (player.hasStatusEffect(StatusEffects.WITHER)) {
            player.removeStatusEffect(StatusEffects.WITHER);
        }
    }
}
