package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.util.math.Vec3d;

/** A movement modifier with a separately synchronized ground-pull marker for observers. */
public final class StarfallGravity extends StatusEffect {
    public static final String MODIFIER_ID = "8591864b-da91-4abb-a77c-785231cd264d";
    public static final double HALF_HEIGHT = 12;
    public static final StatusEffect EFFECT = new StarfallGravity().addAttributeModifier(
            EntityAttributes.GENERIC_MOVEMENT_SPEED, MODIFIER_ID, -.30, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);

    private StarfallGravity() { super(StatusEffectCategory.HARMFUL, 0x7264D8); }

    public interface Holder { TrackedData<Boolean> cataclysm$starfallPullKey(); }

    public static boolean pulled(LivingEntity entity) {
        return entity.getDataTracker().get(((Holder)entity).cataclysm$starfallPullKey());
    }

    public static boolean isPullTracker(LivingEntity entity, TrackedData<?> key) {
        return key == ((Holder)entity).cataclysm$starfallPullKey();
    }

    static boolean contains(Vec3d center, double radius, LivingEntity entity) {
        double x = entity.getX() - center.x, z = entity.getZ() - center.z;
        return Math.abs(entity.getY() - center.y) <= HALF_HEIGHT && x*x + z*z <= radius*radius;
    }

    static boolean enemy(IllusionerEntity caster, MobEntity mob) {
        LivingEntity target = mob.getTarget();
        boolean attackingAlly = target != null && (target == caster || target instanceof RaiderEntity
                || target.getGroup() == EntityGroup.ILLAGER || caster.isTeammate(target));
        return (mob instanceof HostileEntity || mob.getType().getSpawnGroup() == SpawnGroup.MONSTER
                || mob instanceof IronGolemEntity || attackingAlly || caster.getAttacker() == mob)
                && !mob.isInvulnerable() && StarfallTargets.canHit(caster, mob);
    }

    static void update(LivingEntity entity, boolean inside) {
        var key = ((Holder)entity).cataclysm$starfallPullKey();
        if (entity.getDataTracker().get(key) != inside) entity.getDataTracker().set(key, inside);
        if (inside) {
            if (!entity.hasStatusEffect(EFFECT))
                entity.addStatusEffect(new StatusEffectInstance(EFFECT, StatusEffectInstance.INFINITE, 0, false, false, true));
        } else if (entity.hasStatusEffect(EFFECT)) {
            entity.removeStatusEffect(EFFECT);
        }
    }
}
