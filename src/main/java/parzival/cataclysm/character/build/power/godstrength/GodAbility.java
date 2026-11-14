package parzival.cataclysm.character.build.power.godstrength;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.damage.MagicDamage;
import parzival.cataclysm.combat.kinetic.Kinetics;

import java.util.function.Predicate;

/**
 * The shared "god" power set: the bundle of passive protections that more than
 * one divine character carries, so it doesn't have to be re-written per character.
 *
 * <p>A god gets, all at once:</p>
 * <ul>
 *   <li>permanent hidden <b>Resistance I + Strength I</b> ({@link #tick});</li>
 *   <li><b>half</b> magic damage taken (see {@link MagicDamage} for what counts —
 *       compare Valtr/Alys's full immunity);</li>
 *   <li><b>kinetic death protection</b>: a fall or elytra-collision hit that would
 *       drop them below half a heart is clamped to leave them at exactly half a
 *       heart, but a second such hit while already there can still kill; slammed into a
 *       wall (kinetic damage), never at all.</li>
 * </ul>
 *
 * <p>Each character registers its owner predicate with {@link #register}; the
 * checks are OR-ed, so one instance serves every god. The two damage modifiers are
 * driven from a single mixin into {@code LivingEntity#modifyAppliedDamage}
 * ({@code LivingEntityGodDamageMixin}) — the same hook vanilla uses to scale damage
 * for Resistance, and the only way to <i>change</i> a damage amount, since Fabric's
 * {@code ALLOW_DAMAGE} event can merely allow or deny.</p>
 */
public final class GodAbility {

    /** Amplifier 0 is vanilla "… I". */
    private static final int EFFECT_AMPLIFIER = 0;
    /** Lifetime of each buff application before it would expire on its own. */
    private static final int BUFF_DURATION_TICKS = 20 * 10;
    /** Refreshed once remaining duration drops below this, i.e. roughly every 5 seconds. */
    private static final int BUFF_REFRESH_THRESHOLD_TICKS = 20 * 5;

    private static final float MAGIC_DAMAGE_MULTIPLIER = 0.5F;

    /** Half a heart. */
    private static final float MIN_HEALTH = 1.0F;

    private static Predicate<ServerPlayerEntity> isGod = p -> false;

    private GodAbility() {
    }

    /** Marks a character's players as gods. Call from the character's {@code register()}. */
    public static void register(Predicate<ServerPlayerEntity> owner) {
        isGod = isGod.or(owner);
    }

    /** Whether this player is playing a god right now. Gods cannot be changed by Kjenta's chaos. */
    public static boolean isGod(ServerPlayerEntity player) {
        return isGod.test(player);
    }

    /** Per-tick upkeep: hidden Resistance I + Strength I. Call from the character's {@code tick()}. */
    public static void tick(ServerPlayerEntity player) {
        applyHiddenBuff(player, StatusEffects.RESISTANCE, EFFECT_AMPLIFIER);
        applyHiddenBuff(player, StatusEffects.STRENGTH, EFFECT_AMPLIFIER);
    }

    /** From {@code LivingEntityGodDamageMixin}: halves magic damage taken by a god. */
    public static float modifyMagicDamage(LivingEntity victim, DamageSource source, float amount) {
        if (victim instanceof ServerPlayerEntity player
                && isGod.test(player)
                && MagicDamage.isMagic(source)) {
            return amount * MAGIC_DAMAGE_MULTIPLIER;
        }
        return amount;
    }

    /**
     * From {@code LivingEntityGodDamageMixin}: clamps a lethal fall/kinetic hit to leave half a heart. Slammed into a
     * wall ({@code cataclysm:kinetic}), never below it at all, however often (2026-10-23: "wall hits shouldn't be
     * able to kill gods").
     */
    public static float modifyKineticDamage(LivingEntity victim, DamageSource source, float amount) {
        if (victim instanceof ServerPlayerEntity player
                && isGod.test(player)) {
            float health = player.getHealth();
            if (source.isOf(Kinetics.DAMAGE)) return Math.max(0.0F, Math.min(amount, health - MIN_HEALTH));
            if (isKinetic(source) && health > MIN_HEALTH) {
                return Math.min(amount, health - MIN_HEALTH);
            }
        }
        return amount;
    }

    /** Fall damage (including stalagmites) and elytra kinetic energy. */
    private static boolean isKinetic(DamageSource source) {
        return source.isIn(DamageTypeTags.IS_FALL) || source.isOf(DamageTypes.FLY_INTO_WALL);
    }

    private static void applyHiddenBuff(ServerPlayerEntity player, StatusEffect effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        boolean needsRefresh = current == null
                || current.getAmplifier() != amplifier
                || current.getDuration() <= BUFF_REFRESH_THRESHOLD_TICKS;

        if (!needsRefresh) return;

        // ambient=true (no particles), showParticles=false, showIcon=false: fully hidden.
        player.addStatusEffect(new StatusEffectInstance(
                effect, BUFF_DURATION_TICKS, amplifier, true, false, false));
    }
}
