package parzival.cataclysm.quirks;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;

import java.util.function.Predicate;

/**
 * Halves all fire damage, for everyone.
 *
 * <p>Covers everything tagged {@code minecraft:is_fire} — burning, lava, magma
 * blocks, campfires, Fire Aspect, blaze fireballs — rather than a hardcoded list,
 * so modded fire sources that tag themselves correctly are included for free.</p>
 *
 * <p>Applied from {@code LivingEntityFireDamageMixin} at vanilla's own
 * {@code modifyAppliedDamage} hook, the same place Resistance and protection
 * enchantments scale damage. It has to be a mixin: Fabric's {@code ALLOW_DAMAGE}
 * event can only allow or deny a hit, never change the number.</p>
 *
 * <p>This stacks multiplicatively with Axel's
 * {@link parzival.cataclysm.character.build.power.firedamage.FireDamage} — Axel ends up
 * on 0.5 × 0.25 = 0.125. Multiplication commutes, so the order the two are applied
 * in doesn't matter.</p>
 *
 * <p>No registration needed; it's a pure function called from the mixin.</p>
 */
public final class FireDamageQuirk {

    /** Incoming fire damage is multiplied by this. 0.5 = half. */
    private static final float FIRE_DAMAGE_MULTIPLIER = 0.4F;

    /**
     * Who gets the reduction. Currently everything — players and mobs alike, so
     * fire is uniformly weaker rather than just survivable for players.
     * Narrow to {@code victim -> victim instanceof ServerPlayerEntity} for
     * players only.
     */
    private static final Predicate<LivingEntity> APPLIES_TO = victim -> true;

    private FireDamageQuirk() {}

    /** Called from {@code LivingEntityFireDamageMixin}. */
    public static float modify(LivingEntity victim, DamageSource source, float amount) {
        if (!source.isIn(DamageTypeTags.IS_FIRE)) return amount;
        if (!APPLIES_TO.test(victim)) return amount;
        return amount * FIRE_DAMAGE_MULTIPLIER;
    }
}
