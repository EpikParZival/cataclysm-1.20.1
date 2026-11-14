package parzival.cataclysm.character.build.trait.arachnophobia;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CaveSpiderEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.List;

/**
 * Valtr is unnerved by spiders: standing near them saps him with Weakness and
 * Slowness that scale with how many are around.
 *
 * <p>Each nearby spider adds to a proximity weight — a normal spider counts {@code 1},
 * a cave spider {@code 2} — and the weight (capped at {@link #MAX_LEVEL}) is the
 * effect level: weight 1 → Weakness I + Slowness I, weight 2 → level II, weight 3+ →
 * level III. So one cave spider already inflicts level II, and three normal spiders
 * (or a cave spider plus a normal one, etc.) reach the level III cap.</p>
 */
public final class SpiderWeakness {

    /** How close a spider has to be to count, in blocks. */
    private static final double RANGE = 14.0D;
    /** Scanning is a box query; once every this many ticks is plenty and easy on the server. */
    private static final int SCAN_INTERVAL_TICKS = 10;
    private static final int MAX_LEVEL = 3;

    private static final double NORMAL_SPIDER_WEIGHT = 1;
    private static final double CAVE_SPIDER_WEIGHT = 2;

    /** Lifetime per application; comfortably longer than the scan interval so it doesn't flicker. */
    private static final int EFFECT_DURATION_TICKS = 20 * 3;
    /** Reapply once the remaining duration drops below this. */
    private static final int EFFECT_REFRESH_THRESHOLD_TICKS = 20;

    private SpiderWeakness() {
    }

    public static void applyTo(ServerPlayerEntity player) {
        if (player.age % SCAN_INTERVAL_TICKS != 0) {
            return;  // the running effect lasts between scans; no need to look every tick
        }
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }

        int weight = spiderWeightAround(world, player);
        if (weight <= 0) {
            return;  // no spiders near: let any lingering effect expire on its own
        }

        int level = Math.min(MAX_LEVEL, weight);
        int amplifier = level - 1;  // "level I" is amplifier 0

        applyScaledEffect(player, StatusEffects.WEAKNESS, amplifier);
        applyScaledEffect(player, StatusEffects.SLOWNESS, amplifier);
    }

    private static int spiderWeightAround(ServerWorld world, ServerPlayerEntity player) {
        // CaveSpiderEntity extends SpiderEntity, so this one query catches both.
        List<SpiderEntity> spiders = world.getEntitiesByClass(
                SpiderEntity.class,
                player.getBoundingBox().expand(RANGE),
                SpiderEntity::isAlive);

        double weight = 0;
        for (SpiderEntity spider : spiders) {
            weight += (spider instanceof CaveSpiderEntity) ? CAVE_SPIDER_WEIGHT : NORMAL_SPIDER_WEIGHT;
            if (weight >= MAX_LEVEL) {
                break;  // already capped; no point counting further
            }
        }
        return (int) weight;
    }

    /**
     * Applies (or tops up) a spider effect. A stronger active effect — a higher
     * spider level that hasn't yet lapsed, or an external potion — is left alone;
     * vanilla keeps the stronger one and restores the weaker when it ends.
     */
    private static void applyScaledEffect(ServerPlayerEntity player, StatusEffect effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        boolean needsRefresh = current == null
                || current.getAmplifier() != amplifier
                || current.getDuration() <= EFFECT_REFRESH_THRESHOLD_TICKS;

        if (!needsRefresh) return;

        // Visible icon so the player understands why they're weakened, but no
        // particle spam.
        player.addStatusEffect(new StatusEffectInstance(
                effect, EFFECT_DURATION_TICKS, amplifier, false, false, true));
    }
}
