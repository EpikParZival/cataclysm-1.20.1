package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.EnumSet;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.raid.RaiderEntity;

/** Own the TARGET control even with no victim, so vanilla revenge cannot attack an ally. */
public final class SeekRaidTargetGoal extends Goal {
    private final RaiderEntity mob;
    private int nextScan;

    public SeekRaidTargetGoal(RaiderEntity mob) {
        this.mob = mob;
        setControls(EnumSet.of(Control.TARGET));
    }
    @Override public boolean canStart() { return SeekHornRaid.isCommanded(mob); }
    @Override public boolean shouldContinue() { return canStart(); }
    @Override public boolean shouldRunEveryTick() { return true; }
    @Override public void start() { var range=mob.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_FOLLOW_RANGE);
        if(range!=null&&range.getBaseValue()<96)range.setBaseValue(96);
        nextScan = 0; tick(); }
    @Override public void tick() {
        if (mob.getTarget() != null && !SeekHornRaid.validTarget(mob, mob.getTarget())) mob.setTarget(null);
        if (--nextScan <= 0) {
            mob.setTarget(RoyalGuards.isEscortMember(mob) ? RoyalGuards.findThreat(mob) : SeekHornRaid.findTarget(mob));
            nextScan = 10;
        }
    }
    @Override public void stop() { mob.setTarget(null); }
}
