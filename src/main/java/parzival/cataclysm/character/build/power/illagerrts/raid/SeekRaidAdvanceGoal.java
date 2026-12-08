package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.EnumSet;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.entity.mob.EvokerEntity;

/** Bring distant raiders (including stationary spellcasters) into actual combat range. */
public final class SeekRaidAdvanceGoal extends Goal {
    private final RaiderEntity mob;
    private int repath;
    public SeekRaidAdvanceGoal(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE));}
    public boolean canStart(){
        var target=mob.getTarget();
        if(!SeekHornRaid.isCommanded(mob)||target==null||!SeekHornRaid.validTarget(mob,target))return false;
        // Let native weapon/spell goals take over nearby; do not interrupt a crossbow load.
        if(mob.isUsingItem()||mob instanceof net.minecraft.entity.mob.SpellcastingIllagerEntity caster&&caster.isSpellcasting())return false;
        double range=mob instanceof EvokerEntity?12:24;
        return mob.squaredDistanceTo(target)>range*range;
    }
    public boolean shouldContinue(){return canStart();}
    public void start(){repath=0;}
    public void tick(){
        var target=mob.getTarget();if(target==null)return;
        if(--repath<=0){mob.getNavigation().startMovingTo(target,1.05);repath=20;}
    }
    public void stop(){mob.getNavigation().stop();}
}
