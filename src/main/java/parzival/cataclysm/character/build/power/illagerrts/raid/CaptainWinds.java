package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.Cataclysm;

/** Ground-level outflow from captain finishers. The source may die while its wind is still travelling. */
public final class CaptainWinds {
    public static final Identifier COUNTER_IMPACT_PACKET=Cataclysm.id("captain_counter_impact");
    private static final int PULSE_INTERVAL=5;
    private static final Map<ServerWorld,List<Field>> fields=new IdentityHashMap<>();
    private enum Kind {
        WARD(16,.73), STARFALL(24,.60), COUNTER(12,.68);
        final int travel;final double strength;
        Kind(int travel,double strength){this.travel=travel;this.strength=strength;}
    }
    private record Field(Kind kind, UUID source, Vec3d center, double radius, long start, int duration) {}
    private CaptainWinds() {}

    static void register(){
        ServerTickEvents.END_WORLD_TICK.register(CaptainWinds::tick);
        ServerWorldEvents.UNLOAD.register((server,world)->fields.remove(world));
    }
    private static void start(ServerWorld w,Kind kind,UUID source,Vec3d at,double radius,int duration){
        if(radius<=0 || duration<=0)return;
        fields.computeIfAbsent(w,k->new ArrayList<>()).add(new Field(kind,source,at,radius,w.getTime(),duration));
    }
    static void ward(ServerWorld w,UUID source,Vec3d center,double shieldRadius){
        start(w,Kind.WARD,source,center,shieldRadius*1.6,42);
    }
    public static void starfall(ServerWorld w,UUID source,Vec3d center,double radius,int duration){
        resumeStarfall(w,source,center,radius,duration,0);
    }
    /** The persistent finale owns its clock. A restored beam resumes at its original wave phase. */
    public static void resumeStarfall(ServerWorld w,UUID source,Vec3d center,double radius,int duration,int elapsed){
        pauseStarfall(w,source);
        if(radius<=0 || elapsed<0 || elapsed>=duration)return;
        fields.computeIfAbsent(w,k->new ArrayList<>()).add(new Field(Kind.STARFALL,source,center,radius,w.getTime()-elapsed,duration));
    }
    public static void pauseStarfall(ServerWorld w,UUID source){
        var live=fields.get(w);if(live==null)return;
        live.removeIf(f->f.kind==Kind.STARFALL && f.source.equals(source));
        if(live.isEmpty())fields.remove(w);
    }
    public static void counterImpact(ServerWorld w,UUID source,Vec3d center){
        start(w,Kind.COUNTER,source,center,16,34);
        for(var viewer:w.getPlayers()){
            if(viewer.networkHandler==null || viewer.squaredDistanceTo(center)>72*72)continue;
            var buf=PacketByteBufs.create();buf.writeDouble(center.x);buf.writeDouble(center.y);buf.writeDouble(center.z);
            ServerPlayNetworking.send(viewer,COUNTER_IMPACT_PACKET,buf);
        }
    }

    private static void tick(ServerWorld world){
        var live=fields.get(world);
        if(live==null)return;
        long now=world.getTime();
        live.removeIf(f->now-f.start>=f.duration);
        if(live.isEmpty()){fields.remove(world);return;}
        Map<LivingEntity,Vec3d> pushes=null;
        for(var f:live){
            long age=now-f.start;
            if(age<0 || age%PULSE_INTERVAL!=0)continue;
            if(pushes==null)pushes=new IdentityHashMap<>();
            double range=f.radius*Math.min(1,age/(double)f.kind.travel);
            if(range<=0)continue;
            var box=new Box(f.center.add(-range,-4,-range),f.center.add(range,12,range));
            for(var entity:world.getEntitiesByClass(LivingEntity.class,box,e->affected(e,f.source))){
                Vec3d force=gust(f,age,entity,range);
                if(force!=Vec3d.ZERO)pushes.merge(entity,force,Vec3d::add);
            }
        }
        if(pushes==null)return;
        pushes.forEach((entity,force)->{
            double length=force.horizontalLength();
            if(length<.012)return;
            if(length>1)force=force.multiply(1/length);
            // Preserve jumping, tangential movement and any outward momentum the target already has.
            entity.addVelocity(force.x,0,force.z);
            // Mobs use vanilla's regular movement tracking. Players must receive their own knockback.
            if(entity instanceof ServerPlayerEntity)entity.velocityModified=true;
        });
    }
    private static boolean affected(LivingEntity e,UUID source){
        return e.isAlive() && !e.isRemoved() && !e.isSpectator() && !e.isInvulnerable()
                && !(e instanceof ArmorStandEntity) && !e.hasVehicle() && !e.getUuid().equals(source)
                && !(e instanceof PlayerEntity player && player.isCreative());
    }
    private static Vec3d gust(Field f,long age,LivingEntity entity,double range){
        double dx=entity.getX()-f.center.x,dz=entity.getZ()-f.center.z,distance=Math.hypot(dx,dz);
        if(distance>range)return Vec3d.ZERO;
        double height=entity.getY()-f.center.y;
        double altitude=MathHelper.clamp(Math.min((height+4)/3,(12-height)/5),0,1);
        double resistance=MathHelper.clamp(1-entity.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE),0,1);
        if(altitude*resistance<=0)return Vec3d.ZERO;
        double ratio=distance/f.radius, localAge=age-ratio*f.kind.travel;
        // The laser has a separate, once-only leading shock. Begin the sustained wind behind that front.
        if(f.kind==Kind.STARFALL && localAge<4)return Vec3d.ZERO;
        Vec3d direction=distance>.001?new Vec3d(dx/distance,0,dz/distance):
                Vec3d.fromPolar(0,(float)((entity.getUuid().getLeastSignificantBits()&255)*360/256.0));
        double radial=entity.getVelocity().dotProduct(direction);
        double envelope=MathHelper.clamp((f.duration-age)/Math.min(16.,f.duration*.40),0,1);
        double crest=.84+.16*Math.cos(localAge*.46);
        double kick=f.kind!=Kind.STARFALL && localAge<PULSE_INTERVAL?.21:0;
        double wind=(f.kind.strength*(1-.46*ratio)*crest+kick)*envelope*altitude;
        // Counter incoming momentum; spare actors already travelling faster than this gust.
        double impulse=Math.min(Math.max(0,(.58+wind*.58)-radial),wind*(1+Math.min(.8,Math.max(0,-radial))))*resistance;
        return impulse>.012?direction.multiply(impulse):Vec3d.ZERO;
    }
}
