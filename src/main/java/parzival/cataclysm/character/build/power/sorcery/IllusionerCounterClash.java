package parzival.cataclysm.character.build.power.sorcery;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.type.illager.raid.IllusionerCaptain;
import parzival.cataclysm.character.type.illager.raid.StarfallTargets;
import parzival.cataclysm.character.type.illager.raid.StarfallLastStand;
import parzival.cataclysm.character.type.illager.rts.RaidAftermath;

/** A captain answers a real incoming stun blast. Only the matching pair of projectiles can start his duel. */
public final class IllusionerCounterClash {
    public static final int HOLD_TICKS=140;
    static final Sorcery.Palette COLOURS=new Sorcery.Palette(0x398DFF,0xCBF8FF);
    private static final WeakHashMap<IllusionerEntity,WeakReference<EnergyBoltEntity>> returning=new WeakHashMap<>();
    private IllusionerCounterClash(){}
    static boolean captain(LivingEntity e){return e instanceof IllusionerEntity c && !StarfallLastStand.active(c) && e.getCommandTags().contains(IllusionerCaptain.TAG);}
    public static boolean channeling(IllusionerEntity captain){
        var state=Sorcery.CASTERS.get(captain.getUuid());return state!=null && state.clash!=null && state.clash.counterCaptain==captain;
    }
    public static void interrupt(IllusionerEntity captain) {
        var pending = returning.remove(captain);
        var counter = pending == null ? null : pending.get();
        if (counter != null) counter.discard();
        var state = Sorcery.CASTERS.get(captain.getUuid());
        if (state != null && state.clash != null && state.clash.counterCaptain == captain)
            Sorcery.endClash(state.clash);
    }
    static boolean eligible(IllusionerEntity c,ServerPlayerEntity p){
        return captain(c) && c.isAlive() && !c.isRemoved() && !p.isRemoved() && !RaidAftermath.active(c) && StarfallTargets.canHit(c,p);
    }
    private static boolean duelling(LivingEntity e){var c=Sorcery.CASTERS.get(e.getUuid());return c!=null && c.clash!=null;}

    static void answer(EnergyBoltEntity shot,ServerPlayerEntity p,IllusionerEntity c){
        if(!eligible(c,p)||duelling(c)||duelling(p)||!c.canSee(p))return;
        respond(shot,p,c,false);
    }

    /** Two real stun bolts fired by the captain and a disposable practice caster. Neither uses a player's loadout. */
    public static boolean play(IllusionerEntity c,net.minecraft.entity.mob.HuskEntity practice){
        if(!captain(c)||duelling(c)||!c.canSee(practice)||practice.squaredDistanceTo(c)<9)return false;
        var cfg=Sorcery.config();
        var dir=c.getEyePos().subtract(practice.getEyePos()).normalize();
        practice.setYaw((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));
        practice.setHeadYaw(practice.getYaw());
        practice.setPitch((float)-Math.toDegrees(Math.asin(dir.y)));
        var shot=EnergyBoltEntity.fire(practice,EnergyBoltEntity.KIND_STUN,0,0,Sorcery.paletteOf(practice),
                0,0,0,cfg.stunSpeed,cfg.stunLifeTicks,0);
        if(!respond(shot,practice,c,true)){shot.discard();return false;}
        practice.swingHand(Hand.MAIN_HAND,true);
        return true;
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
        Sorcery.play(c,SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR,1.1F,1.35F);
        Sorcery.play(c,SoundEvents.ENTITY_SHULKER_SHOOT,1F,1.5F);
        return true;
    }
    static boolean meet(EnergyBoltEntity a,EnergyBoltEntity b,ServerWorld world,Vec3d point){
        var counter=a.captainCounterTarget==b?a:b.captainCounterTarget==a?b:null;
        if(counter==null||!(counter.getOwner() instanceof IllusionerEntity c)
                ||!(counter.captainCounterTarget.getOwner() instanceof LivingEntity p))return false;
        returning.remove(c);a.discard();b.discard();
        boolean practice=counter.commandedCaptainCounter && p instanceof net.minecraft.entity.mob.HuskEntity;
        if((practice ? p.isAlive() && captain(c) && c.isAlive() && !RaidAftermath.active(c) :
                p instanceof ServerPlayerEntity player && eligible(c,player)) && !duelling(c)&&!duelling(p)){
            var clash=Sorcery.startClash(world,List.of(c,p),point,true);
            clash.counterCaptain=c;
            if(practice)clash.counterPractice=p;
            c.getNavigation().stop();c.getLookControl().lookAt(p);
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
        if(age>0 && age%16==0)Sorcery.play(c,SoundEvents.BLOCK_CONDUIT_AMBIENT,.8F,1.25F+(float)t*.45F);
        // The last two seconds climb in pitch and close the interval before the beam drives home.
        if(age>=100 && age<HOLD_TICKS && (age>=128 ? (age-128)%4==0 : (age-100)%8==0)){
            float swell=(age-100)/40F;
            clash.world.playSound(null,clash.point.x,clash.point.y,clash.point.z,SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                    net.minecraft.sound.SoundCategory.HOSTILE,.75F+swell*.5F, .85F+swell*1.1F);
        }
        if(age==108)Sorcery.play(c,SoundEvents.ENTITY_WARDEN_SONIC_CHARGE,.7F,1.3F);
        return age>=HOLD_TICKS;
    }
}
