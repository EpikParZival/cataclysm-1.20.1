package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Own movement even while idle. The only navigation destination is the saved post. */
public final class RtsSentry extends Goal {
    private static final int NOTICE = 12;
    private static final int RETURN_FIRE = 24;
    private final RaiderEntity guard;
    private int cooldown;

    public RtsSentry(RaiderEntity guard) {
        this.guard = guard;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    static void reinforce(ServerWorld world, RtsState state, RtsState.Settlement area) {
        int cap = Math.min(8, 2 + (int)(area.size() / 128));
        if (world.getTime() < area.nextSpawn || area.posts.size() >= cap) return;
        for (int attempt = 0; attempt < 12; attempt++) {
            BlockPos feet = RtsActors.standingPosition(world, area.randomGround(world.random));
            if (feet == null || !area.contains(feet.toCenterPos())
                    || area.posts.values().stream().anyMatch(post -> post.getSquaredDistance(feet) < 4)) continue;
            RaiderEntity mob = area.posts.size() % 3 == 1
                    ? EntityType.ILLUSIONER.create(world) : EntityType.PILLAGER.create(world);
            if (mob == null) return;
            mob.setPosition(Vec3d.ofBottomCenter(feet));
            if (!world.isSpaceEmpty(mob)) continue;
            mob.addCommandTag(RtsActors.TAG);
            mob.addCommandTag(RtsActors.SENTRY);
            mob.addCommandTag(RtsActors.GROUP + area.id);
            mob.setPersistent();
            mob.setCanPickUpLoot(false);
            mob.setAbleToJoinRaid(false);
            RtsActors.restoreWeapon(mob);
            area.posts.put(mob.getUuid(), feet);
            if (!world.spawnEntity(mob)) area.posts.remove(mob.getUuid());
            else {
                area.nextSpawn = world.getTime() + 100;
                state.markDirty();
            }
            return;
        }
    }

    static boolean inRange(RaiderEntity guard, LivingEntity target) {
        if (!RtsActors.validThreat(target) || guard.isTeammate(target)) return false;
        boolean retaliating = guard.getAttacker() == target && guard.age - guard.getLastAttackedTime() < 200;
        int range = retaliating ? RETURN_FIRE : NOTICE;
        return guard.squaredDistanceTo(target) <= range * range && guard.canSee(target);
    }

    static LivingEntity findTarget(RaiderEntity guard) {
        var attacker = guard.getAttacker();
        if (attacker != null && inRange(guard, attacker) && guard.canTarget(attacker)) return attacker;
        return guard.getWorld().getEntitiesByClass(LivingEntity.class, guard.getBoundingBox().expand(NOTICE),
                        target -> inRange(guard, target) && guard.canTarget(target))
                .stream().min(Comparator.comparingDouble(guard::squaredDistanceTo)).orElse(null);
    }

    @Override public boolean canStart() { return RtsActors.role(guard, RtsActors.SENTRY); }
    @Override public boolean shouldRunEveryTick() { return true; }
    @Override public void start() { guard.getNavigation().stop(); }

    @Override public void tick() {
        var target = guard.getTarget();
        if (cooldown > 0) cooldown--;
        if (target == null || !inRange(guard, target)) {
            stopAiming();
            if (guard.age % 20 == 0) {
                var area = RtsActors.area(guard);
                var post = area == null ? null : area.posts.get(guard.getUuid());
                if (post != null && guard.squaredDistanceTo(Vec3d.ofBottomCenter(post)) > 1) {
                    guard.getNavigation().startMovingTo(post.getX()+0.5, post.getY(), post.getZ()+0.5, 1);
                }
            }
            return;
        }
        guard.getNavigation().stop();
        guard.getLookControl().lookAt(target, 30, 30);
        if (cooldown > 0) return;
        guard.setAttacking(true);
        var weapon = guard.getMainHandStack();
        if (guard instanceof PillagerEntity pillager) {
            if (CrossbowItem.isCharged(weapon)) {
                pillager.attack(target, 1);
                CrossbowItem.setCharged(weapon, false);
                cooldown = 25;
            } else if (!guard.isUsingItem()) {
                guard.setCurrentHand(Hand.MAIN_HAND);
                pillager.setCharging(true);
            } else if (guard.getItemUseTime() >= CrossbowItem.getPullTime(weapon)) {
                guard.stopUsingItem();
                pillager.setCharging(false);
            }
        } else if (guard instanceof IllusionerEntity archer) {
            if (!archer.isUsingItem()) archer.setCurrentHand(Hand.MAIN_HAND);
            else if (archer.getItemUseTime() >= 20) {
                archer.clearActiveItem();
                archer.attack(target, 1);
                cooldown = 30;
            }
        }
    }

    private void stopAiming() {
        if (guard.isUsingItem()) guard.clearActiveItem();
        guard.setAttacking(false);
        if (guard instanceof PillagerEntity pillager) pillager.setCharging(false);
    }

    @Override public void stop() {
        guard.getNavigation().stop();
        stopAiming();
    }
}
