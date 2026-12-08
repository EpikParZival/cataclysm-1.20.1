package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.goal.PrioritizedGoal;
import net.minecraft.entity.mob.EvokerFangsEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsEngine;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;

/** Releases a single generation of the owner's personal escort, wherever the original members are. */
final class RoyalDismissal {
    static final String TAG="cataclysm_royal_departure";
    private record Walk(Vec3d start,Vec3d direction,int age) {}
    private static final Map<RaiderEntity,Walk> walks=new WeakHashMap<>();
    private RoyalDismissal() {}
    static int order(ServerPlayerEntity owner) {
        if(!RtsEngine.authorized(owner))return 0;
        var here=owner.getServerWorld();var state=RoyalEscortState.get(here);
        var squad=state.current(owner.getUuid());if(squad==null)return 0;
        // Versions before the roster was saved can still identify loaded members by their squad tag.
        for(var world:here.getServer().getWorlds()) for(var mob:RaidCaptains.loaded(world)){
            if(state.escort(mob)!=squad)continue;
            if(mob.isAlive())state.remember(mob);else state.removeMember(mob);
        }
        int count=squad.members().size();
        state.dismiss(owner.getUuid(),squad);
        for(var world:here.getServer().getWorlds()){
            for(var mob:RaidCaptains.loaded(world))
                if(mob.isAlive()&&owner.getUuid().equals(RoyalGuards.ownerId(mob))&&squad.captain().equals(RoyalGuards.squadId(mob)))
                    begin(world,mob,world==here?owner:null);
            // Remove already released shots, fangs and summoned vexes before the next collision tick.
            List<Entity> attacks=new ArrayList<>();
            for(var entity:world.iterateEntities()){
                var source=entity instanceof ProjectileEntity p?p.getOwner():entity instanceof EvokerFangsEntity f?f.getOwner()
                        :entity instanceof VexEntity v?v.getOwner():null;
                if(source instanceof RaiderEntity caster && owner.getUuid().equals(RoyalGuards.ownerId(caster))
                        &&squad.captain().equals(RoyalGuards.squadId(caster)))attacks.add(entity);
            }
            attacks.forEach(Entity::discard);
        }
        return count;
    }
    static void loaded(ServerWorld world,RaiderEntity mob){
        var state=RoyalEscortState.get(world);
        if(mob.getCommandTags().contains(TAG)||state.departing(mob)){
            var commander=world.getPlayerByUuid(RoyalGuards.ownerId(mob));
            begin(world,mob,commander instanceof ServerPlayerEntity player?player:null);
        }else if(mob.isAlive())state.remember(mob);
    }
    static void unloaded(RaiderEntity mob){walks.remove(mob);}
    private static void begin(ServerWorld world,RaiderEntity mob,ServerPlayerEntity commander){
        mob.addCommandTag(TAG);
        if(walks.containsKey(mob))return;
        var away=commander==null?Vec3d.ZERO:mob.getPos().subtract(commander.getPos()).multiply(1,0,1);
        if(away.horizontalLengthSquared()<.25){
            double angle=(mob.getUuid().getLeastSignificantBits()&255)*Math.PI/128;
            away=new Vec3d(Math.cos(angle),0,Math.sin(angle));
        }
        walks.put(mob,new Walk(mob.getPos(),away.normalize(),mob.age));
        var goals=(MobEntityGoalsAccessor)mob;
        goals.cataclysm$goals().getRunningGoals().toList().forEach(PrioritizedGoal::stop);
        goals.cataclysm$targets().getRunningGoals().toList().forEach(PrioritizedGoal::stop);
        goals.cataclysm$goals().clear(goal->true);goals.cataclysm$targets().clear(goal->true);
        mob.setTarget(null);mob.setAttacker(null);mob.setAttacking(false);mob.clearActiveItem();
        if(mob instanceof PillagerEntity p)p.setCharging(false);
        if(mob instanceof WarbeastEntity beast)beast.stopSpecials();
        if(!mob.hasVehicle())mob.getNavigation().stop();
        RaidCaptains.hide(mob);
    }
    static void tick(ServerWorld world,RaiderEntity mob){
        if(!mob.isAlive())return;
        var walk=walks.get(mob);if(walk==null){loaded(world,mob);walk=walks.get(mob);if(walk==null)return;}
        int elapsed=mob.age-walk.age;
        mob.setTarget(null);mob.setAttacker(null);mob.setAttacking(false);
        // The mount steers and completes the departure of both members together.
        if(mob.getVehicle() instanceof RaiderEntity mount && RoyalGuards.isDeparting(mount)
                && java.util.Objects.equals(RoyalGuards.squadId(mob),RoyalGuards.squadId(mount)))return;
        if(elapsed>=180 || elapsed>=50 && mob.getPos().subtract(walk.start).horizontalLengthSquared()>=16*16){
            for(var rider:List.copyOf(mob.getPassengerList()))
                if(rider instanceof RaiderEntity guard && RoyalGuards.isDeparting(guard)
                        && java.util.Objects.equals(RoyalGuards.squadId(guard),RoyalGuards.squadId(mob)))guard.discard();
            mob.discard();return;
        }
        if(!mob.hasVehicle() && elapsed%12==1 && mob.getNavigation().isIdle())
            RaidAftermath.tryRetreatStep(world,mob,walk.direction);
    }
}
