package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.EnumSet;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.raid.RaiderEntity;

/** While carried by the procession, pets follow their real lead instead of sitting or fleeing. */
public final class CaravanAnimalGoal extends Goal {
    private final AnimalEntity animal;private int pathTicks;
    public CaravanAnimalGoal(AnimalEntity animal){this.animal=animal;setControls(EnumSet.of(Control.MOVE,Control.JUMP));}
    public boolean canStart(){return animal.getHoldingEntity() instanceof RaiderEntity holder&&RaidAftermath.active(holder);}
    public boolean shouldContinue(){return canStart();}
    public boolean shouldRunEveryTick(){return true;}
    public void start(){pathTicks=0;}
    public void tick(){
        if(!(animal.getHoldingEntity() instanceof RaiderEntity holder))return;
        if(animal instanceof TameableEntity tame){tame.setSitting(false);tame.setInSittingPose(false);}
        if(animal.squaredDistanceTo(holder)<4){animal.getNavigation().stop();return;}
        if(--pathTicks<=0){animal.getNavigation().startMovingTo(holder,1.05);pathTicks=10;}
    }
    public void stop(){animal.getNavigation().stop();}
}
