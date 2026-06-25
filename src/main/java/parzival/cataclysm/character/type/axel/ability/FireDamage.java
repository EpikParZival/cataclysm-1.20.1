package parzival.cataclysm.character.type.axel.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Makes Axel take a little extra damage from fire — the flip side of his
 * {@link IceProtection}.
 *
 * <p>Implemented via a mixin into {@code LivingEntity#modifyAppliedDamage},
 * the same place vanilla itself scales damage for Resistance and similar
 * effects, since Fabric's {@code ALLOW_DAMAGE} event can only allow/deny
 * damage — it can't change the amount.</p>
 */
public final class FireDamage {

    /** Incoming fire damage is multiplied by this. */
    private static final float FIRE_DAMAGE_MULTIPLIER = 1.25F;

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
