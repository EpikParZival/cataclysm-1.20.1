package parzival.cataclysm.character.build.power.firedamage;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Makes Axel take far less damage from fire — a positive to his
 * {@link parzival.cataclysm.character.build.power.iceprotection.IceProtection}.
 *
 * <p>Implemented via a mixin into {@code LivingEntity#modifyAppliedDamage},
 * the same place vanilla itself scales damage for Resistance and similar
 * effects, since Fabric's {@code ALLOW_DAMAGE} event can only allow/deny
 * damage — it can't change the amount.</p>    THIS WAS CHANGED TO REDUCE FIRE DAMAGE
 */
public final class FireDamage {

    /**
     * Incoming fire damage is multiplied by this, <b>on top of</b> the global halving in
     * {@link parzival.cataclysm.quirks.FireDamageQuirk}. Axel's effective multiplier is
     * the product of the two:
     *
     * <pre>  0.5 (global)  x  0.1 (here)  =  0.05  — Axel takes 5% of fire damage</pre>
     *
     * <p>Raised from a 4x edge to a 10x edge over everyone else when the global halving
     * landed: with fire already weak for the whole server, Axel's resistance needed to be
     * further ahead to still read as his thing.</p>
     *
     * <p>To pick a target percentage, divide it by the global 0.5 — e.g. 2% total is
     * {@code 0.04F} here.</p>
     */
    private static final float FIRE_DAMAGE_MULTIPLIER = 0.1F;

    private static Predicate<ServerPlayerEntity> vulnerableCheck = p -> false;

    private FireDamage() {}

    public static void register(Predicate<ServerPlayerEntity> vulnerableCheck) {
        FireDamage.vulnerableCheck = vulnerableCheck;
    }

    /** Called from {@code LivingEntityFireDamageMixin}. */
    public static float modify(LivingEntity victim, DamageSource source, float amount) {
        if (victim instanceof ServerPlayerEntity player
                && vulnerableCheck.test(player)
                && source.isIn(DamageTypeTags.IS_FIRE)) {
            return amount * FIRE_DAMAGE_MULTIPLIER;
        }
        return amount;
    }
}
