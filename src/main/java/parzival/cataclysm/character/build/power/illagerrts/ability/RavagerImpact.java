package parzival.cataclysm.character.build.power.illagerrts.ability;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.GameRules;
import parzival.cataclysm.combat.kinetic.*;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;

public final class RavagerImpact {
    private record Launched(LivingEntity target,ServerPlayerEntity rider,Vec3d direction,long until){}
    private static final Map<UUID,Launched> launched=new HashMap<>();
    private static final Map<UUID,Long> pinned=new HashMap<>();
    private RavagerImpact(){}
    public static void register(){
        RavagerRoarImpact.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{launched.clear();pinned.clear();});
        ServerTickEvents.END_SERVER_TICK.register(server->{
            var iterator=launched.values().iterator();while(iterator.hasNext()){
                var entry=iterator.next();var target=entry.target;
                if(!target.isAlive()||target.isRemoved()||target.getWorld()!=entry.rider.getWorld()||target.getWorld().getTime()>entry.until){iterator.remove();continue;}
                if(pinAtWall(target,entry.rider,entry.direction))iterator.remove();
            }
            pinned.entrySet().removeIf(e->e.getValue()<server.getOverworld().getTime());
        });
    }
    public static void ground(RavagerEntity mount){
        if(!(mount.getWorld() instanceof ServerWorld world)||mount.age%4!=0||!Kinetics.config().terrain||!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING))return;
        BlockPos center=mount.getBlockPos().down();
        for(var pos:BlockPos.iterate(center.add(-1,0,-1),center.add(1,0,1)))if(!RtsProtection.contains(world,pos)&&CrookedBlock.crookable(world,pos)){
            double depth=pos.equals(center)?0.15:0.05+world.random.nextDouble()*0.04;
            CrookedBlock.crook(world,pos,new Vec3d(0,-depth,0),4,world.getTime()+Kinetics.config().dentTicks);
        }
    }
    public static void wall(RavagerEntity mount,BlockPos pos,Vec3d direction){
        if(!(mount.getWorld() instanceof ServerWorld world)||!Kinetics.config().terrain||!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)||RtsProtection.contains(world,pos))return;
        for(var at:BlockPos.iterate(pos.add(0,-1,0),pos.add(0,1,0)))if(!RtsProtection.contains(world,at))CrookedBlock.crook(world,at,direction.multiply(0.18),5,world.getTime()+Kinetics.config().dentTicks);
    }
    public static boolean canHit(RavagerEntity mount,LivingEntity target){
        if(target instanceof ServerPlayerEntity other){
            if(other.isCreative()||SeekHornRaid.isProtected(other))return false;
            if(RavagerRiding.getRider(mount) instanceof ServerPlayerEntity rider)return rider.getServer().isPvpEnabled()&&rider.shouldDamagePlayer(other);
        }
        return true;
    }
    public static boolean push(RavagerEntity mount,LivingEntity target,Vec3d direction){
        if(!(RavagerRiding.getRider(mount) instanceof ServerPlayerEntity rider)||!canHit(mount,target))return false;
        if(target.hasStatusEffect(parzival.cataclysm.character.build.power.sorcery.SorceryEffects.HELD))return true;
        if(pinAtWall(target,rider,Vec3d.fromPolar(0,mount.getYaw()))||pinAtWall(target,rider,direction))return true;
        launched.put(target.getUuid(),new Launched(target,rider,direction.normalize(),target.getWorld().getTime()+12));
        Kinetics.launched(target,rider,false);return false;
    }
    public static boolean pinAtWall(LivingEntity target,ServerPlayerEntity rider,Vec3d direction){
        if(!(target.getWorld() instanceof ServerWorld world)||!target.isAlive()||target.isSpectator())return false;
        if(target instanceof ServerPlayerEntity player&&(player.isCreative()||SeekHornRaid.isProtected(player)||!rider.getServer().isPvpEnabled()||!rider.shouldDamagePlayer(player)))return false;
        if(pinned.getOrDefault(target.getUuid(),0L)>world.getTime())return false;
        Vec3d horizontal=direction.multiply(1,0,1).normalize();if(horizontal.lengthSquared()<0.5)return false;
        Vec3d from=target.getBoundingBox().getCenter();
        var hit=world.raycast(new RaycastContext(from,from.add(horizontal.multiply(target.getWidth()/2+0.75)),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,target));
        if(hit.getType()!=HitResult.Type.BLOCK||hit.getSide().getAxis()==Direction.Axis.Y)return false;
        double distance=Math.max(0,hit.getPos().subtract(from).horizontalLength()-target.getWidth()/2-0.08);
        target.move(MovementType.SELF,horizontal.multiply(distance));target.setVelocity(Vec3d.ZERO);target.velocityModified=true;
        if(target instanceof ServerPlayerEntity player)player.networkHandler.requestTeleport(target.getX(),target.getY(),target.getZ(),target.getYaw(),target.getPitch());
        if(world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)&&!RtsProtection.contains(world,hit.getBlockPos())){
            for(int y=-1;y<=1;y++){BlockPos p=hit.getBlockPos().up(y);if(!RtsProtection.contains(world,p))CrookedBlock.crook(world,p,horizontal.multiply(0.22),6,world.getTime()+Kinetics.config().dentTicks);}
        }
        Sorcery.holdFromImpact(target,rider,40);pinned.put(target.getUuid(),world.getTime()+40);return true;
    }
}
