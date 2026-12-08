package parzival.cataclysm.character.build.power.sorcery;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.WardFractureTiming;

/**
 * Beams on the Duskbinder's ward: each has its own contact point, and pressure on the shell belongs to one ward
 * opening; {@code REQUIRED} together crack it open. A player's beam reaching the ward starts on it
 * ({@link #start(Sorcery.Clash, LivingEntity, Vec3d, Vec3d)}, 2026-12-08: the captains answer beams, not stun blasts);
 * a stun blast does only with {@code stunBlastsClash} on, as it did before.
 */
public final class DuskWardClash {
    private DuskWardClash(){}
    private static final int REQUIRED=4,SOLO_PREVIEW_TICKS=80;
    private static final Map<EvokerEntity,Session> sessions=new IdentityHashMap<>();

    private static final class Session {
        final EvokerEntity boss;
        final long opening;
        final boolean preview;
        final Map<UUID,Sorcery.Clash> beams=new LinkedHashMap<>();
        int progress,stage;
        Vec3d impact;
        Session(Duskbinder.BeamContact z,boolean preview){
            boss=z.caster();opening=z.opening();this.preview=preview;impact=z.center();
        }
    }
    static final class Channel {
        final LivingEntity attacker;
        final Session session;
        int age;
        Channel(LivingEntity attacker,Session session){this.attacker=attacker;this.session=session;}
    }

    static void clear(){sessions.clear();}
    public static boolean busy(EvokerEntity boss){return sessions.containsKey(boss);}
    /** Number of active channels on this captain, never pooled across worlds or other captains. */
    public static int attackingBeams(EvokerEntity boss){var s=sessions.get(boss);return s==null?0:s.beams.size();}

    /** Authoritative elapsed pressure for late trackers and periodic fracture animation resync. */
    public static int pressureTicks(EvokerEntity boss,long opening){
        var s=sessions.get(boss);
        return s!=null&&s.opening==opening&&s.beams.size()>=REQUIRED?s.progress:0;
    }

    /**
     * A player's beam of their own, {@code beam}, reaching from {@code from} to {@code to} this tick: if it meets a
     * Duskbinder's ward first, it becomes a channel on the ward where it meets it. True if it did.
     */
    static boolean start(Sorcery.Clash beam,LivingEntity member,Vec3d from,Vec3d to){
        if(!(member instanceof ServerPlayerEntity p)||p.isSpectator()||!p.isAlive())return false;
        var w=beam.world;
        var hit=Duskbinder.wardBeamContact(w,from,to);
        if(hit==null||SeekHornRaid.isProtected(p)||p.isTeammate(hit.caster())||from.squaredDistanceTo(hit.hit())>48*48
                ||!clear(w,p,from,hit.hit()))return false;
        var surface=parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderDefenses.firstContact(w,from,to);
        if(surface!=null && surface.crown()!=null && surface.point().squaredDistanceTo(from)<=hit.hit().squaredDistanceTo(from))return false;
        var session=sessions.get(hit.caster());
        if(session!=null&&(session.preview||session.opening!=hit.opening()||session.beams.containsKey(p.getUuid())))return false;
        if(session==null){
            session=new Session(hit,false);
            sessions.put(hit.caster(),session);
        }
        Sorcery.endClash(beam);
        begin(w,p,session,hit.hit());
        return true;
    }

    /** A player's stun blast reaching the ward: a channel on it, only with {@code stunBlastsClash} on. */
    static boolean start(EnergyBoltEntity shot){
        if(!Sorcery.config().stunBlastsClash)return false;
        if(shot.kind()!=EnergyBoltEntity.KIND_STUN||shot.isRemoved()||shot.paired()
                ||!(shot.getOwner() instanceof ServerPlayerEntity p)||!(shot.getWorld() instanceof ServerWorld w)
                ||p.isSpectator()||!p.isAlive()||p.getWorld()!=w)return false;
        Vec3d from=shot.getPos(),to=from.add(shot.getVelocity());
        var hit=Duskbinder.wardBeamContact(w,from,to);
        if(hit==null||SeekHornRaid.isProtected(p)||p.isTeammate(hit.caster())||Sorcery.handOf(p).squaredDistanceTo(hit.hit())>48*48
                ||!clear(w,p,from,hit.hit())||!clear(w,p,Sorcery.handOf(p),hit.hit()))return false;
        var surface=parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderDefenses.firstContact(w,from,to);
        if(surface!=null && surface.crown()!=null && surface.point().squaredDistanceTo(from)<=hit.hit().squaredDistanceTo(from))return false;
        var state=Sorcery.CASTERS.get(p.getUuid());
        if(state==null||!Sorcery.free(p,state))return false;
        var session=sessions.get(hit.caster());
        if(session!=null&&(session.preview||session.opening!=hit.opening()||session.beams.containsKey(p.getUuid())))return false;
        if(session==null){
            session=new Session(hit,false);
            sessions.put(hit.caster(),session);
        }
        begin(w,p,session,hit.hit());shot.discard();
        return true;
    }

    public static boolean canStage(ServerWorld w,ArmorStandEntity echo,Duskbinder.BeamContact ward){
        return !busy(ward.caster())&&demoPoint(w,echo,ward)!=null;
    }
    private static Vec3d demoPoint(ServerWorld w,ArmorStandEntity echo,Duskbinder.BeamContact ward){
        if(echo.isRemoved()||echo.getWorld()!=w)return null;
        Vec3d hand=Sorcery.handOf(echo);
        Vec3d point=aimed(hand,ward.center().subtract(hand),ward.center(),ward.radius());
        return point!=null&&clear(w,echo,hand,point)?point:null;
    }
    /** Command echoes start together in an isolated session and can never contribute to a player's attempt. */
    public static boolean play(ServerWorld w,List<ArmorStandEntity> echoes,Duskbinder.BeamContact ward,java.util.function.BooleanSupplier ready){
        if(busy(ward.caster())||echoes.isEmpty()||echoes.size()>REQUIRED||echoes.stream().distinct().count()!=echoes.size())return false;
        List<Vec3d> points=new ArrayList<>(echoes.size());
        for(var e:echoes){var point=demoPoint(w,e,ward);if(point==null)return false;points.add(point);}
        // The command may need to break the crown. Do this only after every echo has a valid line of fire.
        if(!ready.getAsBoolean())return false;
        var session=new Session(ward,true);
        sessions.put(ward.caster(),session);
        for(int i=0;i<echoes.size();i++)begin(w,echoes.get(i),session,points.get(i));
        return true;
    }
    private static void begin(ServerWorld w,LivingEntity attacker,Session session,Vec3d point){
        // Only the attacker has a native Sorcery hand beam. The ward supplies the moving endpoint
        // and the Duskbinder renderer draws both of his defensive hands, independent of player count.
        var c=Sorcery.startWardBeam(w,attacker,point);
        c.wardChannel=new Channel(attacker,session);c.point=point;
        session.beams.put(attacker.getUuid(),c);
        Duskbinder.wardBeamRipple(session.boss,point,session.beams.size());
        parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderSounds.beamOnWard(w,point,session.beams.size());
        if(attacker instanceof ArmorStandEntity)Sorcery.sync(attacker,Sorcery.casterOf(attacker));
    }
    private static boolean clear(ServerWorld w,LivingEntity p,Vec3d a,Vec3d b){
        return w.raycast(new RaycastContext(a,b,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p)).getType()==HitResult.Type.MISS;
    }
    private static Vec3d aimed(Vec3d origin,Vec3d look,Vec3d centre,float r){
        Vec3d d=look.normalize(),m=origin.subtract(centre);double b=m.dotProduct(d),disc=b*b-m.lengthSquared()+r*r;
        if(disc<0)return null;double s=Math.sqrt(disc),t=-b-s;if(t<.05)t=-b+s;
        return t>=.05&&t<=48?origin.add(d.multiply(t)):null;
    }
    static boolean step(Sorcery.Clash c){
        Channel a=c.wardChannel;if(a==null)return false;
        var s=a.session;var attacker=a.attacker;var boss=s.boss;var w=c.world;
        var z=Duskbinder.activeWard(boss);var ps=Sorcery.CASTERS.get(attacker.getUuid());
        if(z==null||z.opening()!=s.opening||attacker.isRemoved()||!attacker.isAlive()||attacker.isSpectator()||attacker.getWorld()!=w
                ||boss.getWorld()!=w||ps==null||ps.clash!=c||sessions.get(boss)!=s
                ||attacker instanceof ServerPlayerEntity p&&(Sorcery.stunned(p)||SeekHornRaid.isProtected(p)||p.isTeammate(boss)
                ||parzival.cataclysm.character.build.power.PowerSlots.resolve(p).orElse(null)!=Sorcery.INSTANCE)){
            cancel(c);return true;
        }
        Vec3d hand=Sorcery.handOf(attacker);
        Vec3d dir=s.preview?z.center().subtract(hand):attacker.getRotationVec(1);
        Vec3d point=aimed(hand,dir,z.center(),z.radius());
        if(point==null||!clear(w,attacker,hand,point)){
            cancel(c);return true;
        }
        a.age++;
        if(s.preview&&Sorcery.now%20==0)Sorcery.sync(attacker,ps);
        if(s.preview&&s.beams.size()<REQUIRED&&a.age>=SOLO_PREVIEW_TICKS){
            Sorcery.endClash(c);return true;
        }
        c.point=point;c.velocity=Vec3d.ZERO;c.struggle=.12f+.78f*s.progress/WardFractureTiming.COLLAPSE;
        if(c.strengths.length!=1)c.strengths=new float[]{1};
        if(a.age%20==0)Duskbinder.wardBeamRipple(boss,point,s.beams.size());
        return true;
    }

    /** Once per server tick, after all individual channels lost to movement, resources and aim have been removed. */
    static void tickSessions(){
        for(Session s:List.copyOf(sessions.values())){
            if(s.beams.size()<REQUIRED)continue;
            var z=Duskbinder.activeWard(s.boss);
            if(z==null||z.opening()!=s.opening)continue;
            s.progress++;
            var first=s.beams.values().iterator().next();
            s.impact=first.point;
            if(s.progress>=WardFractureTiming.COLLAPSE){
                Duskbinder.shatterWard(s.boss,s.beams.values().stream().map(c->c.point).toList());
                for(var c:List.copyOf(s.beams.values()))Sorcery.endClash(c);
            }else{
                int stage=WardFractureTiming.stageAt(s.progress);
                if(stage!=s.stage){s.stage=stage;Duskbinder.wardCracks(s.boss,stage,s.beams.values().stream().map(c->c.point).toList());}
                pulse(first.world,s,z.center());
            }
        }
    }
    private static void pulse(ServerWorld w,Session s,Vec3d center){
        // Widely spaced resonance gives way to quicker heartbeats and a climbing glass note before rupture.
        parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderSounds.overloadNote(w,center,s.progress);
        switch(s.progress){
            case 61,125,155,192,209,221,231,236 -> {
                float pressure=s.progress/(float)WardFractureTiming.COLLAPSE;
                w.playSound(null,s.impact.x,s.impact.y,s.impact.z,SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE,
                        SoundCategory.HOSTILE,.5f+pressure*.65f,.57f+pressure*.78f);
                if(s.progress>=WardFractureTiming.THIRD_CRACK)
                    w.playSound(null,center.x,center.y,center.z,SoundEvents.ENTITY_WARDEN_HEARTBEAT,
                            SoundCategory.HOSTILE,1.35f,.7f+pressure*.5f);
            }
        }
    }

    static void cancel(Sorcery.Clash c){
        var a=c.wardChannel;
        if(a!=null){Sorcery.event(a.attacker,Sorcery.EVENT_CLASH_BROKEN,c.point);Sorcery.endClash(c);}
    }
    static void closed(Sorcery.Clash c){
        var a=c.wardChannel;if(a==null)return;
        c.wardChannel=null;
        var s=a.session;s.beams.remove(a.attacker.getUuid(),c);
        if(sessions.get(s.boss)==s){
            var z=Duskbinder.activeWard(s.boss);
            if(s.beams.size()<REQUIRED&&s.progress>0){
                if(z!=null&&z.opening()==s.opening){
                    if(s.stage>0)Duskbinder.wardCrack(s.boss,0,s.impact);
                }
                s.progress=0;s.stage=0;
            }
            if(s.beams.isEmpty()){
                sessions.remove(s.boss,s);
                if(z!=null&&z.opening()==s.opening)Duskbinder.wardBeamRipple(s.boss,c.point,0);
            }
        }
        if(a.attacker instanceof ArmorStandEntity echo){
            var cast=Sorcery.CASTERS.get(echo.getUuid());
            if(cast!=null&&cast.clash==null)Sorcery.CASTERS.remove(echo.getUuid(),cast);
            if(!echo.isRemoved())echo.discard();
        }
    }
}
