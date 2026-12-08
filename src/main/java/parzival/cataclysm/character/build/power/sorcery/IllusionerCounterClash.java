package parzival.cataclysm.character.build.power.sorcery;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.illagerrts.raid.CaptainSounds;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallTargets;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

/**
 * A raid's Illusioner Captain answers a beam with his own (2026-12-08: "those illagers still rely on the pary to
 * activate a beam clash so that's hound be looked at"). Someone charging a beam at him, he readies his alongside theirs,
 * the bolt swelling in his hand as theirs does in theirs ({@link #readies}); theirs coming out on him, his comes out
 * with it and the two lock in his duel ({@link #answer(Sorcery.Clash, LivingEntity, LivingEntity)}), which he presses
 * home over {@link #HOLD_TICKS} ({@link #advance}). A stun blast starts it only with {@code stunBlastsClash} on, as it
 * did before.
 */
public final class IllusionerCounterClash {
    public static final int HOLD_TICKS=140;
    static final Sorcery.Palette COLOURS=new Sorcery.Palette(0x398DFF,0xCBF8FF);
    private static final WeakHashMap<IllusionerEntity,WeakReference<EnergyBoltEntity>> returning=new WeakHashMap<>();
    /** Captains readying a beam, and the last tick they were told to: a tick without, and he lets it go. */
    private static final WeakHashMap<IllusionerEntity,Integer> readying=new WeakHashMap<>();
    /** A command's practice caster charging a beam at a captain ({@link #play}): since when, and when it came out. */
    private static final WeakHashMap<IllusionerEntity,Practice> practising=new WeakHashMap<>();
    private static final class Practice {
        final HuskEntity actor;final int start;int firedAt=-1;
        Practice(HuskEntity actor,int start){this.actor=actor;this.start=start;}
    }
    private IllusionerCounterClash(){}
    static boolean captain(LivingEntity e){return e instanceof IllusionerEntity c && !StarfallLastStand.active(c) && e.getCommandTags().contains(IllusionerCaptain.TAG);}
    public static boolean channeling(IllusionerEntity captain){
        var state=Sorcery.CASTERS.get(captain.getUuid());return state!=null && state.clash!=null && state.clash.counterCaptain==captain;
    }
    public static void interrupt(IllusionerEntity captain) {
        var pending = returning.remove(captain);
        var counter = pending == null ? null : pending.get();
        if (counter != null) counter.discard();
        var practice = practising.remove(captain);
        if (practice != null) letGo(practice.actor);
        if (readying.remove(captain) != null) letGo(captain);
        var state = Sorcery.CASTERS.get(captain.getUuid());
        if (state != null && state.clash != null && state.clash.counterCaptain == captain)
            Sorcery.endClash(state.clash);
    }
    static boolean eligible(IllusionerEntity c,ServerPlayerEntity p){
        return captain(c) && c.isAlive() && !c.isRemoved() && !p.isRemoved() && !RaidAftermath.active(c) && StarfallTargets.canHit(c,p);
    }
    private static boolean duelling(LivingEntity e){var c=Sorcery.CASTERS.get(e.getUuid());return c!=null && c.clash!=null;}
    /** Whether {@code c} would answer {@code by}: a player he may strike, or the practice caster a command gave him. */
    private static boolean answers(IllusionerEntity c,LivingEntity by){
        if(by instanceof ServerPlayerEntity p)return eligible(c,p);
        var practice=practising.get(c);
        return practice!=null && practice.actor==by && by.isAlive() && captain(c) && c.isAlive() && !RaidAftermath.active(c);
    }

    // -------------------------------------------------------------------------
    // Answering a beam (2026-12-08)
    // -------------------------------------------------------------------------

    /**
     * Someone ({@code by}) charging a beam at {@code aim}, {@code ticks} into a charge {@code full} long: a captain
     * readies his along with it, stopping where he stands and facing them, the bolt in his hand swelling as theirs
     * does, so the two come out together. Told every tick of the charge; a tick without, and he lets it go.
     */
    static void readies(@Nullable LivingEntity aim,LivingEntity by,int ticks,int full){
        if(!(aim instanceof IllusionerEntity c)||duelling(c)||!answers(c,by))return;
        var state=Sorcery.casterOf(c);
        float charge=Math.min(1F,ticks/(float)Math.max(1,full));
        boolean first=!readying.containsKey(c);
        state.holding=true;state.chargeTarget=1F;state.charge=charge;
        readying.put(c,Sorcery.now);
        c.getNavigation().stop();face(c,by);
        if(first)CaptainSounds.readies(c);
        else if(ticks%5==0)CaptainSounds.readying(c,charge);
        Sorcery.syncEcho(c);
    }

    /**
     * A beam of one's own, {@code beam}, cast by {@code by}, locked on or striking {@code on}: if that is a captain who
     * answers them, his beam comes out to meet it, and the two lock in his duel where they meet, between their hands.
     * True if he did, and the beam is no longer its own.
     */
    static boolean answer(Sorcery.Clash beam,LivingEntity by,@Nullable LivingEntity on){
        if(!(on instanceof IllusionerEntity c)||!captain(c)||duelling(c)||!answers(c,by)||!c.canSee(by))return false;
        boolean practice=!(by instanceof ServerPlayerEntity);
        if(practice)practising.remove(c);
        readying.remove(c);
        var state=Sorcery.casterOf(c);
        state.holding=false;state.charge=0F;state.chargeTarget=0F;
        face(c,by);
        Vec3d point=Sorcery.handOf(c).lerp(Sorcery.handOf(by),.5);
        Sorcery.endClash(beam);
        var clash=Sorcery.startClash(beam.world,List.of(c,by),point,true);
        clash.counterCaptain=c;
        if(practice)clash.counterPractice=by;
        c.getNavigation().stop();c.swingHand(Hand.MAIN_HAND,true);
        CaptainSounds.answers(c,point);
        return true;
    }

    /** Once a server tick: captains no longer told to ready let it go; a command's practice caster charges and fires. */
    static void tick(){
        int now=Sorcery.now;
        for(var it=readying.entrySet().iterator();it.hasNext();){
            var e=it.next();
            if(now-e.getValue()<=1)continue;
            it.remove();
            letGo(e.getKey());
        }
        var config=Sorcery.config();
        for(var it=practising.entrySet().iterator();it.hasNext();){
            var e=it.next();var c=e.getKey();var practice=e.getValue();var actor=practice.actor;
            if(actor.isRemoved()||!actor.isAlive()||c.isRemoved()||!c.isAlive()||!captain(c)||actor.getWorld()!=c.getWorld()){
                it.remove();letGo(actor);continue;
            }
            if(practice.firedAt>=0){
                // Answered, it is out of here; out on nothing for two seconds, given up.
                if(now-practice.firedAt>40){it.remove();if(!duelling(actor))letGo(actor);}
                continue;
            }
            int ticks=now-practice.start;
            var state=Sorcery.casterOf(actor);
            face(actor,c);
            state.holding=true;state.chargeTarget=1F;state.charge=Math.min(1F,ticks/(float)config.beamChargeTicks);
            Sorcery.syncEcho(actor);
            readies(c,actor,ticks,config.beamChargeTicks);
            if(ticks<config.beamChargeTicks)continue;
            state.holding=false;state.charge=0F;state.chargeTarget=0F;
            practice.firedAt=now;
            // Out on him: answered at once; if he cannot, it goes out by itself before long.
            Sorcery.startBeam(actor,state,config,c).endsAt=now+40;
            actor.swingHand(Hand.MAIN_HAND,true);
        }
    }

    /** {@code e}'s bolt let go of, if nothing else is going on with it, and it is forgotten. */
    private static void letGo(LivingEntity e){
        var state=Sorcery.CASTERS.get(e.getUuid());
        if(state==null||state.clash!=null)return;
        state.holding=false;state.charge=0F;state.chargeTarget=0F;
        if(!e.isRemoved())Sorcery.syncEcho(e);
        Sorcery.CASTERS.remove(e.getUuid(),state);
    }

    private static void face(LivingEntity who,LivingEntity at){
        Vec3d dir=at.getEyePos().subtract(who.getEyePos());
        if(dir.lengthSquared()<1e-6)return;
        dir=dir.normalize();
        float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        who.setYaw(yaw);who.setHeadYaw(yaw);who.setBodyYaw(yaw);who.setPitch((float)-Math.toDegrees(Math.asin(dir.y)));
        if(who instanceof net.minecraft.entity.mob.MobEntity mob)mob.getLookControl().lookAt(at,40,40);
    }

    // -------------------------------------------------------------------------
    // A command's practice duel, and the old way in by a stun blast
    // -------------------------------------------------------------------------

    /**
     * A command's duel with no player in it: {@code practice} charges a beam at the captain, he readies his along with
     * it, and both come out together into his duel, as with a player.
     */
    public static boolean play(IllusionerEntity c,HuskEntity practice){
        if(!captain(c)||duelling(c)||duelling(practice)||practising.containsKey(c)||!c.canSee(practice)||practice.squaredDistanceTo(c)<9)return false;
        face(practice,c);
        practising.put(c,new Practice(practice,Sorcery.now));
        CaptainSounds.practiceCharges(practice);
        return true;
    }

    /** How long a command's practice duel takes to begin: the practice caster's charge. */
    public static int practiceChargeTicks(){return Sorcery.config().beamChargeTicks;}

    /** A player's stun blast aimed at the captain: answered with his own, only with {@code stunBlastsClash} on. */
    static void answer(EnergyBoltEntity shot,ServerPlayerEntity p,IllusionerEntity c){
        if(!Sorcery.config().stunBlastsClash)return;
        if(!eligible(c,p)||duelling(c)||duelling(p)||!c.canSee(p))return;
        respond(shot,p,c,false);
    }
    private static boolean respond(EnergyBoltEntity shot,LivingEntity p,IllusionerEntity c,boolean practice){
        var ref=returning.get(c);var pending=ref==null?null:ref.get();
        if(pending!=null&&!pending.isRemoved()&&pending.captainCounterTarget!=null&&!pending.captainCounterTarget.isRemoved())return false;
        Vec3d from=c.getEyePos().add(0,-.15,0), delta=shot.getPos().subtract(from);
        if(delta.lengthSquared()<1e-6)return false;
        Vec3d dir=delta.normalize();
        float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        c.setYaw(yaw);c.setHeadYaw(yaw);c.setPitch((float)-Math.toDegrees(Math.asin(dir.y)));c.getLookControl().lookAt(p);
        var config=Sorcery.config();
        var counter=EnergyBoltEntity.fire(c,EnergyBoltEntity.KIND_STUN,0,0,COLOURS,config.stunDamage,0,0,
                config.stunSpeed,config.stunLifeTicks,0);
        // Keep the new blast between the caster and the incoming blast, even at point blank.
        counter.setPosition(from.add(dir.multiply(Math.min(.55,delta.length()*.25))));
        Vec3d toCounter=counter.getPos().subtract(shot.getPos());
        counter.aimStraight(toCounter.multiply(-1),config.stunSpeed);
        shot.aimStraight(toCounter,Math.max(.3,shot.getVelocity().length()));
        counter.commandedCaptainCounter=practice;counter.captainCounterTarget=shot;returning.put(c,new WeakReference<>(counter));
        c.swingHand(Hand.MAIN_HAND,true);
        CaptainSounds.readies(c);
        return true;
    }
    static boolean meet(EnergyBoltEntity a,EnergyBoltEntity b,ServerWorld world,Vec3d point){
        var counter=a.captainCounterTarget==b?a:b.captainCounterTarget==a?b:null;
        if(counter==null||!(counter.getOwner() instanceof IllusionerEntity c)
                ||!(counter.captainCounterTarget.getOwner() instanceof LivingEntity p))return false;
        returning.remove(c);a.discard();b.discard();
        boolean practice=counter.commandedCaptainCounter && p instanceof HuskEntity;
        if((practice ? p.isAlive() && captain(c) && c.isAlive() && !RaidAftermath.active(c) :
                p instanceof ServerPlayerEntity player && eligible(c,player)) && !duelling(c)&&!duelling(p)){
            var clash=Sorcery.startClash(world,List.of(c,p),point,true);
            clash.counterCaptain=c;
            if(practice)clash.counterPractice=p;
            c.getNavigation().stop();c.getLookControl().lookAt(p);
            CaptainSounds.answers(c,point);
        }
        return true;
    }

    /** The player can answer rings, but the captain pushes the meeting point into their beam over seven seconds. */
    static boolean advance(Sorcery.Clash clash,LivingEntity p){
        var c=clash.counterCaptain;c.getNavigation().stop();c.getLookControl().lookAt(p,40,40);
        int age=Sorcery.now-clash.startedAt;double t=Math.min(1,age/(double)HOLD_TICKS);
        Vec3d start=Sorcery.handOf(c),end=Sorcery.handOf(p),axis=end.subtract(start);
        double f=.5+.4*t*t;
        // Player strikes nudge the seam back for a moment without reversing the outcome.
        Vec3d nudge=clash.velocity.multiply(.62);
        if(nudge.lengthSquared()>.16)nudge=nudge.normalize().multiply(.4);
        clash.point=start.add(axis.multiply(f)).add(nudge);clash.velocity=nudge;
        if(clash.strengths.length!=2)clash.strengths=new float[2];
        clash.strengths[0]=1;clash.strengths[1]=(float)(.92-.55*t);
        clash.struggle=(float)(.36+.56*t);
        CaptainSounds.duel(c,clash.world,clash.point,age,HOLD_TICKS);
        return age>=HOLD_TICKS;
    }
}
