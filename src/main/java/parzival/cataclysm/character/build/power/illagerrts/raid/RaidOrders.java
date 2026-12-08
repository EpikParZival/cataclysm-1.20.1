package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.*;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class RaidOrders {
    public static final String DEFENSIVE="cataclysm_defensive_raid";
    private RaidOrders(){}
    public static boolean defensive(RaiderEntity mob){return mob.getCommandTags().contains(DEFENSIVE)||mob.getRaid() instanceof CommandedRaid raid&&raid.cataclysm$isDefensive();}
    public static boolean defensiveTarget(RaiderEntity mob,LivingEntity target){
        if(target instanceof RaiderEntity||RtsActors.isActor(target)||RaidAftermath.active(target))return false;
        if(target instanceof ServerPlayerEntity player){if(player.isCreative()||SeekHornRaid.isProtected(player))return false;if(mob.squaredDistanceTo(player)<=144)return true;}
        if(mob.squaredDistanceTo(target)>48*48)return false;
        if(mob.getAttacker()==target&&mob.age-mob.getLastAttackedTime()<400)return true;
        return mob.getWorld().getEntitiesByClass(RaiderEntity.class,mob.getBoundingBox().expand(24),ally->defensive(ally)&&ally.getAttacker()==target&&ally.age-ally.getLastAttackedTime()<400).size()>0;
    }
    public static int activeCount(MinecraftServer server){int count=0;for(var w:server.getWorlds())for(var raid:((RaidManagerAccessor)w.getRaidManager()).cataclysm$getRaids().values())if(!raid.hasStopped()&&((CommandedRaid)raid).cataclysm$getCommander()!=null)count++;return count;}
    public static void retreat(ServerPlayerEntity player){
        if(!RtsEngine.authorized(player))return;
        int count=0;
        for(var world:player.getServer().getWorlds())for(Raid raid:new ArrayList<>(((RaidManagerAccessor)world.getRaidManager()).cataclysm$getRaids().values())){
            if(raid.hasStopped()||((CommandedRaid)raid).cataclysm$getCommander()==null)continue;
            retreat(world,raid);count++;
        }
        RtsEngine.message(player,count==0?"No active commanded raids.":"Raid stopped. Your troops are retreating.");RtsNetwork.syncWearers(player.getServer());
    }
    public static void retreat(ServerWorld world,Raid raid){
        var state=RtsState.get(world.getServer());
        var c=state.campaigns.stream().filter(v->v.raidId==raid.getRaidId()&&v.dimension.equals(RtsEngine.dimension(world))).findFirst().orElseGet(()->{
            var v=new RtsState.Campaign();v.raidId=raid.getRaidId();v.dimension=RtsEngine.dimension(world);v.center=raid.getCenter();v.radius=32;state.campaigns.add(v);return v;
        });
        if(!c.retreat)parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.emit(world,raid.getCenter(),
                parzival.cataclysm.character.build.power.illagerrts.rts.RtsSounds.Cue.RETREAT);
        c.retreat=true;c.stopped=true;
        RaidAftermath.begin(world,c,raid);
        StoppedRaids.get(world).add(raid.getRaidId());
        ((RaidManagerAccessor)world.getRaidManager()).cataclysm$getRaids().remove(raid.getRaidId());
        world.getRaidManager().markDirty();
        state.markDirty();
    }
    /** Test each formation slot for terrain and occupied space instead of stacking a whole wave. */
    public static BlockPos spread(ServerWorld world,BlockPos ground,int index){
        for(int attempt=0;attempt<96;attempt++){
            double angle=(index+attempt)*2.399963229728653;int radius=3+(index+attempt)%6*3;
            var feet=RtsActors.standingPosition(world,ground.add((int)(Math.cos(angle)*radius),0,(int)(Math.sin(angle)*radius)));
            if(feet==null)continue;
            if(world.isSpaceEmpty(null,new Box(feet.getX()-0.4,feet.getY(),feet.getZ()-0.4,feet.getX()+1.4,feet.getY()+2.5,feet.getZ()+1.4)))return feet.down();
        }
        return ground;
    }
    public static final class Hold extends Goal{
        private final RaiderEntity mob;
        public Hold(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        public boolean canStart(){return defensive(mob)&&SeekHornRaid.isCommanded(mob)&&mob.getTarget()==null;}
        public boolean shouldContinue(){return canStart();}
        public void tick(){mob.getNavigation().stop();mob.setAttacking(false);}
    }
}
