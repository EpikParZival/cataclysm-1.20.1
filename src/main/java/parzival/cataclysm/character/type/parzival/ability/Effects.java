package parzival.cataclysm.character.type.parzival.ability;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Gives Parzival permanent Resistance I and Strength I, both hidden from the
 * HUD (no icon, no particles).
 */
public final class Effects {

    /** Amplifier 0 is vanilla "Resistance I". */
    private static final int RESISTANCE_AMPLIFIER = 0;

    /** Amplifier 0 is vanilla "Strength I". */
    private static final int STRENGTH_AMPLIFIER = 0;

    /** Lifetime given to each application before it would expire on its own. */
    private static final int BUFF_DURATION_TICKS = 20 * 10;

    /** Refreshed once remaining duration drops below this, i.e. roughly every 5 seconds. */
    private static final int BUFF_REFRESH_THRESHOLD_TICKS = 20 * 5;

    private Effects() {}

    public static void applyTo(ServerPlayerEntity player) {
        applyHiddenBuff(player, StatusEffects.RESISTANCE, RESISTANCE_AMPLIFIER);
        applyHiddenBuff(player, StatusEffects.STRENGTH, STRENGTH_AMPLIFIER);
    }

    private static void applyHiddenBuff(ServerPlayerEntity player, StatusEffect effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        boolean needsRefresh = current == null
                || current.getAmplifier() != amplifier
                || current.getDuration() <= BUFF_REFRESH_THRESHOLD_TICKS;

        if (!needsRefresh) return;

        player.addStatusEffect(new StatusEffectInstance(
                effect, BUFF_DURATION_TICKS, amplifier, true, false, false));
    }
}
