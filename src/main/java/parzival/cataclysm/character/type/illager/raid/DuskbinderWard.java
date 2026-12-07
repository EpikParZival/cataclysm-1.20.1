package parzival.cataclysm.character.type.illager.raid;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.*;
import parzival.cataclysm.character.type.illager.rts.RaidAftermath;

/** A cast stays attached to its captain. Only the loaded effects and their network presence are transient. */
final class DuskbinderWard {
    private DuskbinderWard(){}
    static final int OPEN=0, ENTRY=1, CLOSE=2, PHASE=3, TOTEM_BROKEN=4, CRACK=5, SHATTER=6, CROWN_HIT=7, BEAM_RIPPLE=8, PROJECTILE_RIPPLE=9;
    private static final UUID SPEED=UUID.fromString("6d04e4f6-090e-4b2a-80f3-46639c142103"), ARMOR=UUID.fromString("a8881add-7d15-4339-8929-b7fea5fca9b9"), POWER=UUID.fromString("62201bda-57e9-4cc7-99ef-e8888b2df6fa");
    private static final String RAISED="cataclysm_dusk_ward_raised";
    private record Splash(Vec3d offset,int entrant){}
    private static final class Zone{
        long nextShieldSound,projectileTick=Long.MIN_VALUE; int projectileCount; final EvokerEntity caster; final long opened; float radius; boolean phase; int crack; List<Vec3d> crackOffsets=List.of(); Vec3d previousCenter;
        final Set<UUID> viewers=new HashSet<>();
        final Set<UUID> members=new HashSet<>(), buffed=new HashSet<>();
        final ArrayDeque<Splash> entries=new ArrayDeque<>();
        Zone(EvokerEntity caster,long at,boolean p){this.caster=caster;opened=at;previousCenter=center();setPhase(p);}
        Vec3d center(){return caster.getPos().add(0,Duskbinder.WARD_CENTER_HEIGHT,0);}
        void setPhase(boolean value){phase=value;radius=value?16:14;}
    }
    private static final class Frame{
        final Map<UUID,Zone> zones=new HashMap<>();
        final Map<UUID,Set<UUID>> blessings=new HashMap<>();
    }
    private static final Map<ServerWorld,Frame> worlds=new WeakHashMap<>();
    private static Frame frame(ServerWorld w){return worlds.computeIfAbsent(w,k->new Frame());}
    static void unloadWorld(ServerWorld w){worlds.remove(w);}
    static boolean has(ServerWorld w,EvokerEntity e){var f=worlds.get(w);return f!=null&&f.zones.containsKey(e.getUuid());}
    private static boolean occupant(Entity e){
        return e.isAlive()&&!e.isRemoved()&&!e.isSpectator()&&!(e instanceof MarkerEntity)&&!(e instanceof WardTotemEntity)
                &&!(e instanceof ArmorStandEntity stand && stand.isMarker());
    }
    private static Vec3d point(Entity e){return e.getBoundingBox().getCenter();}
    private static boolean inside(Vec3d center,float radius,Entity e){return point(e).squaredDistanceTo(center)<=radius*radius;}
    private static List<Entity> occupants(ServerWorld w,Zone z){
        Vec3d center=z.center();int r=(int)Math.ceil(z.radius);return w.getOtherEntities(null,Box.of(center,2*r+.01,2*r+.01,2*r+.01),e->occupant(e)&&inside(center,z.radius,e));
    }
    private static boolean ally(EvokerEntity caster,LivingEntity t){
        if(t instanceof ServerPlayerEntity player)return SeekHornRaid.isProtected(player);
        if(t==caster||Duskbinder.isBoundGolem(t)||Duskbinder.isGuardian(t))return true;
        if(!(t instanceof RaiderEntity raider) || RaidAftermath.active(t))return false;
        // A ward helps the local illager faction. An escort from another commander's squad keeps its own allegiance.
        if(RoyalGuards.isGuard(caster)&&RoyalGuards.isGuard(raider)&&!Objects.equals(RoyalGuards.ownerId(caster),RoyalGuards.ownerId(raider)))return false;
        return caster.getScoreboardTeam()==null || t.getScoreboardTeam()==null || caster.isTeammate(t);
    }
    static void open(ServerWorld w,EvokerEntity caster,boolean phase){
        if(Duskbinder.wardShattered(caster)||has(w,caster))return;
        caster.addCommandTag(RAISED);
        Zone z=new Zone(caster,w.getTime(),phase);frame(w).zones.put(caster.getUuid(),z);
        sync(w,caster,z);
    }
    static void tick(ServerWorld w,EvokerEntity caster){
        // Rebuild the transient attachments after a chunk or world reload, even without a combat target.
        if(!has(w,caster)&&caster.getCommandTags().contains(RAISED))open(w,caster,Duskbinder.isPhaseTwo(caster));
        Frame frame=worlds.get(w);if(frame==null)return;Zone z=frame.zones.get(caster.getUuid());if(z==null)return;
        long now=w.getTime();Vec3d center=z.center();
        updateViewers(w,caster,z,(now-z.opened)%20==0 && now!=z.opened);
        if(Duskbinder.wardTotemEnabled(caster))WardTotemEntity.ensure(w,caster,top(z));
        Set<UUID> found=new HashSet<>(), stillBlessed=new HashSet<>();
        for(Entity e:occupants(w,z)){
            UUID id=e.getUuid();found.add(id);
            if(!(e instanceof net.minecraft.entity.projectile.ProjectileEntity) && !z.members.contains(id) && z.entries.size()<512){
                Vec3d nowPos=point(e),v=nowPos.subtract(center);
                // Locate a true sphere crossing when the last position was outside; occupants present at cast use the radial point.
                Vec3d back=nowPos.add(e.prevX-e.getX(),e.prevY-e.getY(),e.prevZ-e.getZ()).subtract(z.previousCenter);
                if(back.lengthSquared()>z.radius*z.radius){
                    Vec3d d=back.subtract(v);double a=d.lengthSquared(),b=v.dotProduct(d);
                    if(a>1E-8){double f=(-b+Math.sqrt(Math.max(0,b*b-a*(v.lengthSquared()-z.radius*z.radius))))/a;v=v.add(d.multiply(MathHelper.clamp(f,0,1)));}
                }
                if(v.lengthSquared()<.0001){double angle=e.getId()*2.399963;v=new Vec3d(Math.cos(angle),.10,Math.sin(angle));}
                z.entries.addLast(new Splash(v.normalize().multiply(z.radius),e.getId()));
            }
            if(e instanceof IronGolemEntity g && !Duskbinder.isBoundGolem(g))Duskbinder.corruptInWard(w,caster,g);
            if(e instanceof LivingEntity foe && !ally(caster,foe))DuskbinderDefenses.slow(caster,foe);
            if(e instanceof LivingEntity living && ally(caster,living)){stillBlessed.add(id);if(z.buffed.add(id))bless(frame,caster,living);regenerate(caster,living);}
        }
        z.members.clear();z.members.addAll(found);
        for(UUID id:List.copyOf(z.buffed))if(!stillBlessed.contains(id)){z.buffed.remove(id);unbless(w,frame,caster.getUuid(),id);}
        for(int i=0;i<12&&!z.entries.isEmpty();i++){var hit=z.entries.removeFirst();send(w,caster,z,ENTRY,center.add(hit.offset),hit.entrant);}
        z.previousCenter=center;
    }
    private static void regenerate(EvokerEntity caster,LivingEntity living){
        var current=living.getStatusEffect(net.minecraft.entity.effect.StatusEffects.REGENERATION);
        // Renew on a 25-tick cadence, preserving the actual vanilla Regeneration II healing tick.
        // Leave longer or stronger potion/beacon effects intact, including after leaving this sphere.
        if(current==null || current.getAmplifier()<1 || current.getAmplifier()==1 && !current.isInfinite() && current.getDuration()<=2)
            living.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                    net.minecraft.entity.effect.StatusEffects.REGENERATION,27,1,true,false,true),caster);
    }
    static void phase(ServerWorld w,EvokerEntity caster){
        if(Duskbinder.wardShattered(caster))return;
        Frame f=frame(w);Zone z=f.zones.get(caster.getUuid());
        if(z==null){open(w,caster,true);z=f.zones.get(caster.getUuid());}
        // Take one snapshot of the old sphere. Walking into the larger phase-II sphere afterwards cannot grant a totem.
        for(Entity e:occupants(w,z))if(e!=caster&&e instanceof LivingEntity living&&!(e instanceof ArmorStandEntity))Duskbinder.giveWardLife(w,caster,living);
        z.setPhase(true);send(w,caster,z,PHASE,z.center(),-1);sync(w,caster,z);
    }
    static Duskbinder.BeamContact describe(ServerWorld w,EvokerEntity caster){
        Frame frame=worlds.get(w);if(frame==null||!caster.isAlive()||caster.isRemoved()||Duskbinder.wardShattered(caster)||RaidAftermath.active(caster))return null;
        Zone z=frame.zones.get(caster.getUuid());return z==null?null:new Duskbinder.BeamContact(caster,z.center(),z.radius,z.opened,z.center());
    }
    static void projectileRipple(ServerWorld w,Duskbinder.BeamContact hit,int projectile){
        var f=worlds.get(w);if(f==null)return;var z=f.zones.get(hit.caster().getUuid());
        if(z==null)return;
        if(z.projectileTick!=w.getTime()){z.projectileTick=w.getTime();z.projectileCount=0;}
        if(z.projectileCount++<16)send(w,z.caster,z,PROJECTILE_RIPPLE,hit.hit(),projectile);
        if(w.getTime()>=z.nextShieldSound){
            z.nextShieldSound=w.getTime()+4;
            var at=hit.hit();
            w.playSound(null,at.x,at.y,at.z,net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,
                    net.minecraft.sound.SoundCategory.HOSTILE,.85f,1.35f);
        }
    }
    /** Only the crowns of currently loaded, active shields are candidates. */
    static DuskbinderDefenses.SurfaceHit crownContact(ServerWorld w,Vec3d from,Vec3d to,double margin){
        var f=worlds.get(w);if(f==null)return null;
        DuskbinderDefenses.SurfaceHit first=null;double nearest=Double.POSITIVE_INFINITY;
        for(var pair:f.zones.entrySet()){
            var crown=WardTotemEntity.current(w,pair.getKey());
            if(crown==null)continue;
            Box box=crown.getBoundingBox().expand(margin);
            if(box.contains(from))continue;
            Vec3d hit=box.raycast(from,to).orElse(null);
            if(hit==null)continue;
            double distance=hit.squaredDistanceTo(from);if(distance>=nearest)continue;
            if(!(w.getEntity(pair.getKey()) instanceof EvokerEntity ev)||!ev.isAlive())continue;
            double dx=hit.x-box.getCenter().x,dy=hit.y-box.getCenter().y,dz=hit.z-box.getCenter().z;
            double x=Math.abs(dx)/box.getXLength(),y=Math.abs(dy)/box.getYLength(),zz=Math.abs(dz)/box.getZLength();
            Vec3d normal=x>=y&&x>=zz?new Vec3d(Math.signum(dx),0,0):y>=zz?new Vec3d(0,Math.signum(dy),0):new Vec3d(0,0,Math.signum(dz));
            first=new DuskbinderDefenses.SurfaceHit(hit,normal,ev,crown,null);nearest=distance;
        }
        return first;
    }
    static boolean anyOpen(ServerWorld w){var f=worlds.get(w);return f!=null&&!f.zones.isEmpty();}
    static Duskbinder.BeamContact contact(ServerWorld w,Vec3d from,Vec3d to){return contact(w,from,to,false);}
    static Duskbinder.BeamContact contact(ServerWorld w,Vec3d from,Vec3d to,boolean incomingOnly){
        Frame f=worlds.get(w);if(f==null)return null;Vec3d d=to.subtract(from);double a=d.lengthSquared(),first=Double.POSITIVE_INFINITY;
        if(a<1e-10)return null;Duskbinder.BeamContact hit=null;
        for(var pair:f.zones.entrySet()){
            Zone z=pair.getValue();
            Vec3d m=from.subtract(z.center());double b=m.dotProduct(d),c=m.lengthSquared()-z.radius*z.radius,disc=b*b-a*c;
            if(disc<0 || incomingOnly && (c < -.000001 || b>=0 || disc<.000001))continue;double root=Math.sqrt(disc),t=(-b-root)/a;if(t<0)t=incomingOnly?0:(-b+root)/a;
            if(t<0||t>1||t>=first||!(w.getEntity(pair.getKey()) instanceof EvokerEntity ev)||describe(w,ev)==null)continue;
            first=t;hit=new Duskbinder.BeamContact(ev,z.center(),z.radius,z.opened,from.add(d.multiply(t)));
        }
        return hit;
    }
    /** An exit must start strictly inside. Each actual crossing is visited once, even in overlapping wards. */
    static void exits(ServerWorld w,Vec3d from,Vec3d to,java.util.function.Consumer<Duskbinder.BeamContact> visitor){
        var f=worlds.get(w);if(f==null)return;
        Vec3d d=to.subtract(from);double a=d.lengthSquared();if(a<1e-10)return;
        for(var z:f.zones.values()){
            Vec3d center=z.center(),m=from.subtract(center);
            double rr=z.radius*z.radius,c=m.lengthSquared()-rr;
            if(c>=0 || to.squaredDistanceTo(center)<rr || describe(w,z.caster)==null)continue;
            double b=m.dotProduct(d),t=(-b+Math.sqrt(Math.max(0,b*b-a*c)))/a;
            visitor.accept(new Duskbinder.BeamContact(z.caster,center,z.radius,z.opened,from.add(d.multiply(MathHelper.clamp(t,0,1)))));
        }
    }
    static int crackStage(ServerWorld w,EvokerEntity ev){
        var f=worlds.get(w);if(f==null)return 0;var z=f.zones.get(ev.getUuid());return z==null?0:z.crack;
    }
    static List<Vec3d> crackPoints(ServerWorld w,EvokerEntity caster){
        var f=worlds.get(w);var z=f==null?null:f.zones.get(caster.getUuid());
        return z==null?List.of():z.crackOffsets.stream().map(z.center()::add).toList();
    }
    static void crack(ServerWorld w,EvokerEntity caster,int level,List<Vec3d> hits){
        var f=worlds.get(w);if(f==null)return;var z=f.zones.get(caster.getUuid());if(z==null)return;
        var center=z.center();
        z.crackOffsets=level==0?List.of():hits.stream().limit(4).map(p->p.subtract(center)).toList();
        var hit=z.crackOffsets.isEmpty()?center:center.add(z.crackOffsets.get(0));
        z.crack=level;send(w,caster,z,CRACK,hit,level);
        if(level>0)DuskbinderSounds.fracture(w,hits,level);
    }
    static void beamRipple(ServerWorld w,EvokerEntity caster,Vec3d hit,int count){
        var f=worlds.get(w);if(f==null)return;var z=f.zones.get(caster.getUuid());
        if(z!=null)send(w,caster,z,BEAM_RIPPLE,hit,MathHelper.clamp(count,0,4));
    }
    static void shatter(ServerWorld w,EvokerEntity caster,List<Vec3d> hits){
        var f=worlds.get(w);var z=f==null?null:f.zones.get(caster.getUuid());
        if(z==null||hits.isEmpty())return;
        z.crackOffsets=hits.stream().limit(4).map(p->p.subtract(z.center())).toList();
        shatter(w,caster,hits.get(0));
    }
    static void shatter(ServerWorld w,EvokerEntity caster,Vec3d hit){
        var f=worlds.get(w);if(f==null)return;var z=f.zones.get(caster.getUuid());if(z==null||Duskbinder.wardShattered(caster))return;
        boolean crowned=Duskbinder.wardTotemEnabled(caster);
        var caught=occupants(w,z).stream().filter(e->e instanceof LivingEntity&&!(e instanceof ArmorStandEntity)).map(e->(LivingEntity)e).toList();
        caster.addCommandTag("cataclysm_dusk_ward_shattered");Duskbinder.breakWardTotem(w,caster);
        send(w,caster,z,SHATTER,hit,3);
        w.playSound(null,hit.x,hit.y,hit.z,net.minecraft.sound.SoundEvents.BLOCK_GLASS_BREAK,net.minecraft.sound.SoundCategory.HOSTILE,2.1f,.70f);
        w.playSound(null,hit.x,hit.y,hit.z,net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK,net.minecraft.sound.SoundCategory.HOSTILE,1.75f,.89f);
        close(w,caster);
        WardOverload.explode(w,caster,z.center(),z.radius,crowned,caught);
    }
    private static Vec3d top(Zone z){return z.center().add(0,z.radius+1.25,0);}
    private static void sync(ServerWorld w,EvokerEntity caster,Zone z){
        updateViewers(w,caster,z,true);
        if(Duskbinder.wardTotemEnabled(caster))WardTotemEntity.ensure(w,caster,top(z));
    }
    private static void updateViewers(ServerWorld w,EvokerEntity caster,Zone z,boolean refresh){
        Vec3d center=z.center();
        z.viewers.removeIf(id->!(w.getEntity(id) instanceof ServerPlayerEntity));
        for(var player:w.getPlayers()){
            if(player.networkHandler==null)continue;
            if(player.squaredDistanceTo(center)>80*80){
                if(z.viewers.remove(player.getUuid()))sendTo(player,caster,z,CLOSE,center,-1);
            }else if(z.viewers.add(player.getUuid())||refresh){
                sendTo(player,caster,z,OPEN,center,-1);
                if(z.crack>0&&!z.crackOffsets.isEmpty())sendTo(player,caster,z,CRACK,center.add(z.crackOffsets.get(0)),z.crack);
                if(!Duskbinder.wardTotemEnabled(caster))sendTo(player,caster,z,TOTEM_BROKEN,top(z),-1);
            }
        }
    }
    static void crownHit(ServerWorld w,EvokerEntity caster,Vec3d at,int stage){
        var f=worlds.get(w);if(f==null)return;var z=f.zones.get(caster.getUuid());
        if(z!=null)send(w,caster,z,CROWN_HIT,at,stage);
    }
    static void onTotemBroken(ServerWorld w,EvokerEntity caster,boolean unloading){
        if(unloading)WardTotemEntity.cleanupDeferred(w,caster);else WardTotemEntity.cleanup(w,caster);
        Frame f=worlds.get(w);if(f==null)return;var z=f.zones.get(caster.getUuid());
        if(z!=null)send(w,caster,z,TOTEM_BROKEN,top(z),-1);
    }
    static void close(ServerWorld w,EvokerEntity caster){
        caster.removeScoreboardTag(RAISED);
        close(w,caster,false);
    }
    private static void close(ServerWorld w,EvokerEntity caster,boolean unloading){
        Frame f=worlds.get(w);if(f==null)return;Zone z=f.zones.remove(caster.getUuid());if(z==null)return;
        if(unloading)WardTotemEntity.cleanupDeferred(w,caster);else WardTotemEntity.cleanup(w,caster);
        for(var id:z.buffed)unbless(w,f,caster.getUuid(),id);send(w,caster,z,CLOSE,z.center(),-1);
        if(f.zones.isEmpty()&&f.blessings.isEmpty())worlds.remove(w);
    }
    static void entityUnloaded(ServerWorld w,Entity e){
        Frame f=worlds.get(w);if(f==null)return;
        if(Duskbinder.isCaptain(e))close(w,(EvokerEntity)e,true);
        for(Zone z:f.zones.values()){z.members.remove(e.getUuid());z.buffed.remove(e.getUuid());}
        if(f.blessings.remove(e.getUuid())!=null&&e instanceof LivingEntity l)removeMods(l);
    }
    static EvokerEntity bowSource(ServerWorld w,PillagerEntity a){
        Frame f=worlds.get(w);if(f==null)return null;var ids=f.blessings.get(a.getUuid());if(ids==null)return null;
        for(UUID id:ids){var z=f.zones.get(id);if(z!=null&&inside(z.center(),z.radius,a)&&w.getEntity(id) instanceof EvokerEntity c && c.isAlive())return c;}
        return null;
    }
    private static void bless(Frame f,EvokerEntity c,LivingEntity l){
        Set<UUID> ids=f.blessings.computeIfAbsent(l.getUuid(),k->new HashSet<>());if(!ids.add(c.getUuid())||ids.size()!=1)return;
        modify(l,EntityAttributes.GENERIC_MOVEMENT_SPEED,SPEED,.20,EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
        modify(l,EntityAttributes.GENERIC_ARMOR,ARMOR,4,EntityAttributeModifier.Operation.ADDITION);
        modify(l,EntityAttributes.GENERIC_ATTACK_DAMAGE,POWER,2,EntityAttributeModifier.Operation.ADDITION);
    }
    private static void unbless(ServerWorld w,Frame f,UUID caster,UUID id){
        Set<UUID> ids=f.blessings.get(id);if(ids==null||!ids.remove(caster)||!ids.isEmpty())return;
        f.blessings.remove(id);if(w.getEntity(id) instanceof LivingEntity l)removeMods(l);
    }
    private static void modify(LivingEntity l,EntityAttribute attr,UUID id,double value,EntityAttributeModifier.Operation op){
        var a=l.getAttributeInstance(attr);if(a!=null&&a.getModifier(id)==null)a.addTemporaryModifier(new EntityAttributeModifier(id,"Duskbinder's ward",value,op));
    }
    private static void removeMods(LivingEntity l){
        var speed=l.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);if(speed!=null)speed.removeModifier(SPEED);
        var armor=l.getAttributeInstance(EntityAttributes.GENERIC_ARMOR);if(armor!=null)armor.removeModifier(ARMOR);
        var power=l.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);if(power!=null)power.removeModifier(POWER);
    }
    private static void send(ServerWorld w,EvokerEntity e,Zone z,int kind,Vec3d point,int entrant){
        for(UUID id:z.viewers)if(w.getEntity(id) instanceof ServerPlayerEntity p&&p.networkHandler!=null)sendTo(p,e,z,kind,point,entrant);
    }
    private static void sendTo(ServerPlayerEntity player,EvokerEntity e,Zone z,int kind,Vec3d point,int entrant){
        Vec3d center=z.center();
        var b=PacketByteBufs.create();b.writeByte(kind);b.writeVarInt(e.getId());b.writeBoolean(z.phase);
        b.writeDouble(center.x);b.writeDouble(center.y);b.writeDouble(center.z);b.writeFloat(z.radius);
        // A short renewable client lease also clears stale visuals on lost tracking. The server ward has no timer.
        b.writeLong(z.opened);b.writeLong(e.getWorld().getTime()+60);b.writeDouble(point.x);b.writeDouble(point.y);b.writeDouble(point.z);b.writeVarInt(entrant);
        if(kind==CRACK){
            b.writeVarInt(entrant==0?0:parzival.cataclysm.character.build.power.sorcery.DuskWardClash.pressureTicks(e,z.opened));
            b.writeByte(z.crackOffsets.size());
            for(var p:z.crackOffsets){b.writeFloat((float)p.x);b.writeFloat((float)p.y);b.writeFloat((float)p.z);}
        }
        // A newly arrived spectator may receive the blast before tracking the caster's model.
        if(kind==SHATTER){
            b.writeFloat(e.bodyYaw);b.writeFloat(e.getHeight());
            b.writeByte(z.crackOffsets.size());
            for(var p:z.crackOffsets){b.writeFloat((float)p.x);b.writeFloat((float)p.y);b.writeFloat((float)p.z);}
        }
        ServerPlayNetworking.send(player,Duskbinder.WARD_FX,b);
    }
}
