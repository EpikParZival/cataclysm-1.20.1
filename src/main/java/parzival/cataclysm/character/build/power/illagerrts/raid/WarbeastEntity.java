package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.HashSet;
import java.util.EnumSet;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.network.ServerPlayerEntity;
import java.util.UUID;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRoarImpact;

import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStoneCollision;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

/** Vanilla ravager melee, plus a directed pressure wave and two telegraphed charges. */
public final class WarbeastEntity extends RavagerEntity {
    public static final double ROAR_RADIUS=13;
    public static final int ROAR_TICKS=14, LONG_CHARGE_TICKS=100;
    private static final byte BELLOW=89, GRUNT=90;
    private UUID tamerId;
    private long scriptedRoarUntil;
    private int cooldown=30, pattern, windup, charge, pulse, missingRider;
    private boolean longCharge;
    private Vec3d heading=Vec3d.ZERO, pulseCenter;
    private final HashSet<UUID> struck=new HashSet<>();
    private final HashSet<UUID> deafened=new HashSet<>();
    public WarbeastEntity(EntityType<? extends RavagerEntity> type, World world){super(type,world);}
    public void setTamer(PillagerEntity tamer){ tamerId=tamer.getUuid(); }
    public UUID tamerId(){return tamerId;}
    public int chargeTicksLeft(){return charge;}
    public boolean isChargingUp(){return windup>0;}
    @Override public double getMountedHeightOffset(){return super.getMountedHeightOffset()*BeastTamer.SCALE;}
    // The tamer can aim its crossbow while the mount steers and bites independently.
    @Override @Nullable public LivingEntity getControllingPassenger(){return null;}
    @Override protected void initGoals(){
        super.initGoals();
        goalSelector.add(2,new MountedEscort(this));
    }
    /** The passenger aims independently, so its navigation cannot move this mount. */
    public static final class MountedEscort extends Goal{
        private final WarbeastEntity beast;
        private ServerPlayerEntity owner;
        private int retry;
        public MountedEscort(WarbeastEntity beast){this.beast=beast;setControls(EnumSet.of(Control.MOVE));}
        private boolean idle(){
            var rider=beast.rider();
            return rider!=null && RoyalGuards.isGuard(rider) && !RaidAftermath.active(rider)
                && rider.getTarget()==null && beast.getTarget()==null && beast.charge==0 && beast.windup==0;
        }
        @Override public boolean canStart(){
            if(!idle())return false;
            owner=RoyalGuards.owner(beast.rider());
            return owner!=null && beast.squaredDistanceTo(owner)>36;
        }
        @Override public boolean shouldContinue(){
            return idle() && owner!=null && owner.isAlive() && owner.getWorld()==beast.getWorld()
                && beast.squaredDistanceTo(owner)>16;
        }
        @Override public void start(){retry=0;}
        @Override public void tick(){
            if(retry--<=0){retry=8;beast.getNavigation().startMovingTo(owner,1.14);}
        }
        @Override public void stop(){owner=null;beast.getNavigation().stop();}
    }
    @Nullable private PillagerEntity rider(){
        return getFirstPassenger() instanceof PillagerEntity p && BeastTamer.isCaptain(p) ? p : null;
    }
    private RaiderEntity authority(){var rider=rider();return rider==null?this:rider;}
    private boolean eligible(LivingEntity victim){return victim!=this && !hasPassenger(victim) && RaidCaptains.canAttack(authority(),victim);}
    private boolean clear(Vec3d origin,LivingEntity victim){
        return getWorld().raycast(new RaycastContext(origin,victim.getBoundingBox().getCenter(),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,this)).getType()==HitResult.Type.MISS;
    }
    @Override public boolean tryAttack(Entity target){
        return windup==0 && charge==0 && target instanceof LivingEntity living && eligible(living) && super.tryAttack(target);
    }
    @Override public void handleStatus(byte status){
        if(status==BELLOW||status==GRUNT){
            ((RavagerMountControl)(Object)this).cataclysm$animateRoar();
            if(status==BELLOW)BeastTamer.clientRoar.accept(this);
        }else super.handleStatus(status);
    }
    @Override public void writeCustomDataToNbt(NbtCompound nbt){
        super.writeCustomDataToNbt(nbt);
        if(tamerId!=null)nbt.putUuid("Tamer",tamerId);
        nbt.putInt("BeastPattern",pattern); nbt.putInt("BeastRest",cooldown);
    }
    @Override public void readCustomDataFromNbt(NbtCompound nbt){
        super.readCustomDataFromNbt(nbt);
        if(nbt.containsUuid("Tamer"))tamerId=nbt.getUuid("Tamer");
        pattern=nbt.getInt("BeastPattern")&3;
        cooldown=MathHelper.clamp(nbt.getInt("BeastRest"),25,160);
    }
    void stopSpecials(){windup=charge=pulse=0;struck.clear();deafened.clear();}
    public void tickAbilities(ServerWorld world){
        if(stoneStunned()){stopSpecials();return;}
        if(!isAlive() || RaidAftermath.active(this)){stopSpecials();return;}
        PillagerEntity rider=rider();
        if(rider!=null && (!rider.isAlive()||RaidAftermath.active(rider))){stopSpecials();return;}
        if(rider!=null)missingRider=0;
        if(rider==null && tamerId!=null){
            Entity known=world.getEntity(tamerId);
            if(known instanceof PillagerEntity t && t.isAlive() && !t.hasVehicle() && !RaidAftermath.active(t) && squaredDistanceTo(t)<8*8 && missingRider%10==0) t.startRiding(this,true);
            if(rider()==null){
                stopSpecials();setTarget(null);
                if(++missingRider>40)discard();else if(missingRider%8==1){
                    var exit=getPos().add(Vec3d.fromPolar(0,getYaw()).multiply(6));
                    getNavigation().startMovingTo(exit.x,exit.y,exit.z,1.35);
                }
                return;
            }
        }
        if(isAiDisabled()){stopSpecials();return;}
        if(pulse>0)advancePulse(world);
        LivingEntity target=rider==null?getTarget():rider.getTarget();
        if(target==null || !eligible(target)) target=getTarget();
        if(target!=null && !eligible(target)){target=null;setTarget(null);}
        if(target!=null&&getTarget()!=target)setTarget(target);
        if(windup>0){
            getNavigation().stop();
            if(target==null){windup=0;cooldown=40;return;}
            face(target.getPos().subtract(getPos()));
            if(longCharge && windup==9) IllagerBattleSounds.play(this,IllagerBattleSounds.Cue.CHARGE_ANSWER);
            if(--windup==0){
                if(longCharge) IllagerBattleSounds.play(this,IllagerBattleSounds.Cue.CHARGE_RELEASE);
                heading=Vec3d.fromPolar(0,getYaw());
                charge=longCharge?LONG_CHARGE_TICKS:20;
                struck.clear();playSound(SoundEvents.ENTITY_RAVAGER_ATTACK,1.3F,.8F);
            }
            return;
        }
        if(charge>0){advanceCharge(world,target);return;}
        if(cooldown>0){cooldown--;return;}
        if(target==null || squaredDistanceTo(target)>36*36 || !canSee(target))return;
        if(!isOnGround() && !isTouchingWater())return;
        boolean inReach=squaredDistanceTo(target)<(ROAR_RADIUS+1)*(ROAR_RADIUS+1);
        if(pattern==0 && inReach){beginBellow(world);pattern=1;}
        else if(pattern<=1){beginDash(target,true);pattern=2;}
        else if(pattern==2&&inReach){ordinaryRoar(world);pattern=3;}
        else {beginDash(target,false);pattern=0;}
    }

    public void beginBellow(ServerWorld world){
        if(RaidAftermath.active(this)||stoneStunned())return;
        getNavigation().stop(); pulseCenter=getBoundingBox().getCenter();
        pulse=ROAR_TICKS;deafened.clear();cooldown=85;
        scriptedRoarUntil=world.getTime()+22;((RavagerMountControl)(Object)this).cataclysm$animateRoar();
        RavagerRoarImpact.start(this,ROAR_RADIUS,true);
        RavagerRally.apply(this,authority(),ROAR_RADIUS);
        world.sendEntityStatus(this,BELLOW);IllagerBattleSounds.startBellow(this);
        emitGameEvent(GameEvent.ENTITY_ROAR);
    }
    private void advancePulse(ServerWorld world){
        int elapsed=ROAR_TICKS-pulse+1;
        IllagerBattleSounds.bellowEcho(this,pulseCenter,elapsed);
        double r=ROAR_RADIUS*(ROAR_TICKS-pulse+1)/(double)ROAR_TICKS;
        for(var victim : world.getEntitiesByClass(LivingEntity.class, Box.of(pulseCenter,r*2,r*2,r*2),
                v->!deafened.contains(v.getUuid())&&eligible(v)&&!RavagerRally.ally(this,authority(),v)&&v.getBoundingBox().squaredMagnitude(pulseCenter)<=r*r&&clear(pulseCenter,v))){
            deafened.add(victim.getUuid());hit(victim,6,1.05,.34);
            RavagerStun.apply(victim,28,authority());
        }
        if(--pulse==0)deafened.clear();
    }
    public void ordinaryRoar(ServerWorld world){
        if(RaidAftermath.active(this)||stoneStunned())return;
        scriptedRoarUntil=world.getTime()+22;((RavagerMountControl)(Object)this).cataclysm$animateRoar();world.sendEntityStatus(this,GRUNT);
        playSound(SoundEvents.ENTITY_RAVAGER_ROAR,1.2F,.95F);
        world.spawnParticles(ParticleTypes.POOF,getX(),getBodyY(.58),getZ(),14,.8,.42,.8,.03);
        applyOrdinaryRoar(world);
        cooldown=48;
    }
    public void shieldRoar(ServerWorld world){if(world.getTime()>scriptedRoarUntil && !RaidAftermath.active(this))applyOrdinaryRoar(world);}
    private void applyOrdinaryRoar(ServerWorld world){
        RavagerRoarImpact.start(this,5,false);
        RavagerRally.apply(this,authority(),5);
        Vec3d origin=getBoundingBox().getCenter();
        for(var victim:world.getEntitiesByClass(LivingEntity.class,getBoundingBox().expand(4),v->eligible(v)&&!RavagerRally.ally(this,authority(),v)&&clear(origin,v))){hit(victim,4,.72,.24);RavagerStun.apply(victim,28,authority());}
    }
    private void hit(LivingEntity victim,float damage,double strength,double up){
        victim.damage(getDamageSources().mobAttack(this),damage);
        Vec3d direction=victim.getPos().subtract(getPos()).multiply(1,0,1).normalize();
        victim.addVelocity(direction.x*strength,Math.max(0,up-victim.getVelocity().y),direction.z*strength);
        victim.velocityModified=true;
    }
    private boolean stoneStunned(){return ((RavagerMountControl)(Object)this).cataclysm$stoneStunned();}
    public void beginDash(LivingEntity target,boolean enhanced){
        if(stoneStunned()||!eligible(target))return;
        longCharge=enhanced;windup=enhanced?17:9;
        if(enhanced) IllagerBattleSounds.play(this,IllagerBattleSounds.Cue.CHARGE_STEP);
        face(target.getPos().subtract(getPos()));
        playSound(SoundEvents.ENTITY_RAVAGER_STEP,1.25F,.65F);playSound(SoundEvents.ENTITY_RAVAGER_AMBIENT,1.15F,.8F);
    }
    private void face(Vec3d forward){
        if(forward.horizontalLengthSquared()<.0001)return;
        float yaw=(float)(MathHelper.atan2(forward.z,forward.x)*180/Math.PI)-90;
        setYaw(yaw);setBodyYaw(yaw);setHeadYaw(yaw);
    }
    private void advanceCharge(ServerWorld world,@Nullable LivingEntity target){
        if(target==null){charge=0;cooldown=35;return;}
        getNavigation().stop();
        Vec3d direct=target.getPos().subtract(getPos()).multiply(1,0,1);
        if(direct.horizontalLengthSquared()>.5){
            float next=(float)(MathHelper.atan2(direct.z,direct.x)*180/Math.PI)-90;
            float old=(float)(MathHelper.atan2(heading.z,heading.x)*180/Math.PI)-90;
            heading=Vec3d.fromPolar(0,old+MathHelper.clamp(MathHelper.wrapDegrees(next-old),-12,12));
        }
        face(heading);Vec3d step=heading.multiply(longCharge?.68:.52);
        if(!world.isChunkLoaded(BlockPos.ofFloored(getPos().add(step)))){charge=0;cooldown=55;return;}
        var before=getBoundingBox();Vec3d position=getPos();
        RavagerStoneCollision.clearWoodInStep(this,step);
        move(MovementType.SELF,step);
        if(RavagerStoneCollision.clipped(this,step,getPos().subtract(position))){stopSpecials();cooldown=60;return;}
        // Vanilla collision resolution handles steps and never tunnels through stone.
        if(position.squaredDistanceTo(getPos())<.025){charge=0;cooldown=55;playSound(SoundEvents.ENTITY_RAVAGER_STEP,1.5F,.64F);return;}
        for(var victim:world.getEntitiesByClass(LivingEntity.class,before.union(getBoundingBox()).expand(.18,.08,.18),
                v->!struck.contains(v.getUuid())&&eligible(v)&&clear(getBoundingBox().getCenter(),v))){
            struck.add(victim.getUuid());hit(victim,longCharge?7:4,.42,longCharge?1.02:.60);
        }
        if(charge%5==0){playSound(SoundEvents.ENTITY_RAVAGER_STEP,.8F,.83F);world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK,getSteppingBlockState()),getX(),getY()+.09,getZ(),5,.68,.06,.68,.095);}
        if(--charge==0){cooldown=65;struck.clear();}
    }
}
