package parzival.cataclysm.character.type.parzival.ability;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.ability.MagicDamage;

import java.util.function.Predicate;

/**
 * Halves magic damage taken by Parzival (see {@link MagicDamage} for what
 * qualifies) rather than blocking it outright (compare to the full-immunity
 * {@code MagicProtection} used by Valtr/Alys).
 *
 * <p>Implemented via a mixin into {@code LivingEntity#modifyAppliedDamage},
 * the same place vanilla itself scales damage for Resistance, since Fabric's
 * {@code ALLOW_DAMAGE} event can only allow/deny damage — it can't change
 * the amount.</p>
 */
public final class MagicDamageReduction {

    private static final float MAGIC_DAMAGE_MULTIPLIER = 0.5F;

    private static Predicate<ServerPlayerEntity> reducedCheck = p -> false;

    private MagicDamageReduction() {}

    public static void register(Predicate<ServerPlayerEntity> reducedCheck) {
        MagicDamageReduction.reducedCheck = reducedCheck;
    }

    /** Called from {@code LivingEntityParzivalMagicDamageReductionMixin}. */
    public static float modify(LivingEntity victim, DamageSource source, float amount) {
        if (victim instanceof ServerPlayerEntity player
                && reducedCheck.test(player)
                && MagicDamage.isMagic(source)) {
            return amount * MAGIC_DAMAGE_MULTIPLIER;
        }
        return amount;
    }
}
