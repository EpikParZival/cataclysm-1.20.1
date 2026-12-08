package parzival.cataclysm.character.build.domain.overlay.wither;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

/**
 * Keeps permanent Strength II / Resistance II / Regeneration I active on the
 * protected player while he's in the Nether, and lets them lapse the moment he
 * leaves. All three are hidden from the HUD (no icon, no particles).
 */
public final class NetherBuffs {

    /** Amplifier 1 is vanilla "Strength II". */
    private static final int STRENGTH_AMPLIFIER = 1;

    /** Amplifier 1 is vanilla "Resistance II". */
    private static final int RESISTANCE_AMPLIFIER = 1;

    /** Amplifier 1 is vanilla "Regeneration II". */
    private static final int REGENERATION_AMPLIFIER = 1;

    /** Lifetime given to each application before it would expire on its own. */
    private static final int BUFF_DURATION_TICKS = 20 * 10;

    /** Refreshed once remaining duration drops below this, i.e. roughly every 5 seconds. */
    private static final int BUFF_REFRESH_THRESHOLD_TICKS = 20 * 5;

    private NetherBuffs() {}

    /**
     * Called every tick. Each effect is only re-applied once its remaining
     * duration drops below {@link #BUFF_REFRESH_THRESHOLD_TICKS} (roughly every
     * 5 seconds), rather than every tick.
     */
    public static void applyTo(ServerPlayerEntity player) {
        boolean inNether = player.getWorld().getRegistryKey() == World.NETHER;

        if (inNether) {
            applyHiddenBuff(player, StatusEffects.STRENGTH, STRENGTH_AMPLIFIER);
            applyHiddenBuff(player, StatusEffects.RESISTANCE, RESISTANCE_AMPLIFIER);
            applyHiddenBuff(player, StatusEffects.REGENERATION, REGENERATION_AMPLIFIER);
            return;
        }

        removeIfOurAmplifier(player, StatusEffects.STRENGTH, STRENGTH_AMPLIFIER);
        removeIfOurAmplifier(player, StatusEffects.RESISTANCE, RESISTANCE_AMPLIFIER);
        removeIfOurAmplifier(player, StatusEffects.REGENERATION, REGENERATION_AMPLIFIER);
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

    private static void removeIfOurAmplifier(ServerPlayerEntity player, StatusEffect effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (current != null && current.getAmplifier() == amplifier) {
            player.removeStatusEffect(effect);
        }
    }
}
