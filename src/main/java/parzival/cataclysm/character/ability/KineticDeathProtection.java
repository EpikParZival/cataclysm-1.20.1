package parzival.cataclysm.character.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Stops fall damage and kinetic energy (elytra collision) from killing the
 * gods outright: a hit that would drop them below half a heart is clamped so
 * they land at exactly half a heart instead. A second kinetic hit while
 * already at (or below) half a heart is not clamped and can kill.
 *
 * <p>Shared by Kjenta and Parzival — each character registers its own owner
 * predicate and the checks are OR-ed together.</p>
 *
 * <p>Implemented via a mixin into {@code LivingEntity#modifyAppliedDamage}
 * (same hook as the magic damage reductions), since Fabric's
 * {@code ALLOW_DAMAGE} event can only allow/deny damage — it can't change
 * the amount.</p>
 */
public final class KineticDeathProtection {

    /** Half a heart. */
    private static final float MIN_HEALTH = 1.0F;

    private static Predicate<ServerPlayerEntity> protectedCheck = p -> false;

    private KineticDeathProtection() {}

    public static void register(Predicate<ServerPlayerEntity> check) {
        protectedCheck = protectedCheck.or(check);
    }

    /** Called from {@code LivingEntityKineticDeathProtectionMixin}. */
    public static float modify(LivingEntity victim, DamageSource source, float amount) {
        if (victim instanceof ServerPlayerEntity player
                && protectedCheck.test(player)
                && isKinetic(source)) {
            float health = player.getHealth();
            if (health > MIN_HEALTH) {
                return Math.min(amount, health - MIN_HEALTH);
            }
        }
        return amount;
    }

    /** Fall damage (including stalagmites) and elytra kinetic energy. */
    private static boolean isKinetic(DamageSource source) {
        return source.isIn(DamageTypeTags.IS_FALL) || source.isOf(DamageTypes.FLY_INTO_WALL);
    }
}
