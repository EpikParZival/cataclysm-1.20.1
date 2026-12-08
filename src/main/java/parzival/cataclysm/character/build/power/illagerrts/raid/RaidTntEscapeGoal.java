package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.util.math.Vec3d;

/** Also installed on ordinary pillagers: everyone nearby runs from a saboteur's live TNT. */
public final class RaidTntEscapeGoal extends Goal {
    private final RaiderEntity mob;
    private TntEntity danger;
    private int repath;

    public RaidTntEscapeGoal(RaiderEntity mob) {
        this.mob = mob;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }
    @Override public boolean canStart() {
        danger = mob.getWorld().getEntitiesByClass(TntEntity.class, mob.getBoundingBox().expand(12),
                        tnt -> SeekHornRaid.isRaidTnt(tnt) && mob.squaredDistanceTo(tnt) < 144)
                .stream().min(Comparator.comparingDouble(mob::squaredDistanceTo)).orElse(null);
        return danger != null;
    }
    @Override public boolean shouldContinue() {
        return danger != null && danger.isAlive() && mob.squaredDistanceTo(danger) < 144;
    }
    @Override public boolean shouldRunEveryTick() { return true; }
    @Override public void start() { mob.clearActiveItem(); repath = 0; tick(); }
    @Override public void tick() {
        if (--repath > 0 || danger == null) return;
        repath = 10;
        for (int i = 0; i < 12; i++) {
            Vec3d escape = NoPenaltyTargeting.findFrom(mob, 16, 7, danger.getPos());
            if (escape == null || escape.squaredDistanceTo(danger.getPos()) <= Math.max(100, mob.squaredDistanceTo(danger))) continue;
            Path path = mob.getNavigation().findPathTo(escape.x, escape.y, escape.z, 0);
            if (path != null && path.reachesTarget()) {
                mob.getNavigation().startMovingAlong(path, 1.35);
                break;
            }
        }
    }
    @Override public void stop() { danger = null; mob.getNavigation().stop(); }
}
