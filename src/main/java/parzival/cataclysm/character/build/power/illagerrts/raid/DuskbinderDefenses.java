package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.EnumSet;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.WardProjectileAccessor;

public final class DuskbinderDefenses {
    private DuskbinderDefenses() {}

    static void registerEvents(CaptainEventCommand.Group group) {
        group.event("projectile_block",(s,c)->demonstrate(s,(EvokerEntity)c,false));
        group.event("slow_intruder",(s,c)->demonstrate(s,(EvokerEntity)c,true));
    }

    private static boolean demonstrate(ServerCommandSource s,EvokerEntity e,boolean walker) {
        var world=s.getWorld();
        if(!Duskbinder.commandWard(world,e))return fail(s,"This Duskbinder cannot open its ward. Summon a fresh captain.");
        var ward=Duskbinder.activeWard(e);
        if(ward==null)return fail(s,"The ward is no longer active.");
        float firstYaw=(float)Math.toDegrees(Math.atan2(ward.center().x-s.getPosition().x,s.getPosition().z-ward.center().z));
        for(float turn:new float[]{0,45,-45,90,-90,135,-135,180}) {
            float yaw=firstYaw+turn;
            Vec3d normal=Vec3d.fromPolar(0,yaw);
            if(!walker) {
                Vec3d start=ward.center().add(normal.multiply(ward.radius()+9)).add(0,2,0);
                Vec3d aim=ward.center().add(0,1.8,0);
                if(!world.isChunkLoaded(BlockPos.ofFloored(start)) || !world.getWorldBorder().contains(BlockPos.ofFloored(start))
                        || world.raycast(new RaycastContext(start,aim,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,e)).getType()!=HitResult.Type.MISS)continue;
                var arrow=new ArrowEntity(world,start.x,start.y,start.z);
                arrow.setVelocity(aim.subtract(start).normalize().multiply(1.05));arrow.setNoGravity(true);
                // Countdown cleanup keeps the freely spawned arrow from becoming a collectible prop.
                arrow.pickupType=PersistentProjectileEntity.PickupPermission.DISALLOWED;
                CaptainEventCommand.temporary(arrow,s,e);
                if(!world.spawnEntity(arrow))continue;
                world.playSound(null,start.x,start.y,start.z,SoundEvents.ENTITY_ARROW_SHOOT,SoundCategory.HOSTILE,1.4f,.9f);
                return true;
            }
            var outside=CaptainEventCommand.placeNear(world,ward.center(),yaw,ward.radius()+3.5);
            var inside=CaptainEventCommand.placeNear(world,ward.center(),yaw,ward.radius()-5);
            if(outside==null||inside==null)continue;
            var intruder=EntityType.HUSK.create(world);if(intruder==null)break;
            intruder.setPosition(Vec3d.ofBottomCenter(outside));
            intruder.setOnGround(true); // The candidate comes from a verified standing position.
            if(!world.isSpaceEmpty(intruder) || intruder.getBoundingBox().getCenter().squaredDistanceTo(ward.center())<=ward.radius()*ward.radius()
                    || Vec3d.ofCenter(inside).squaredDistanceTo(ward.center())>=ward.radius()*ward.radius())continue;
            var path=intruder.getNavigation().findPathTo(inside,0);
            if(path==null||!path.reachesTarget())continue;
            CaptainEventCommand.temporary(intruder,s,e);
            ((MobEntityGoalsAccessor)intruder).cataclysm$goals().clear(goal->true);
            ((MobEntityGoalsAccessor)intruder).cataclysm$targets().clear(goal->true);
            intruder.setCustomName(Text.literal("Practice Intruder"));
            intruder.setCustomNameVisible(true);
            intruder.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(160);
            intruder.setHealth(160);
            intruder.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
            ((MobEntityGoalsAccessor)intruder).cataclysm$goals().add(0,new EnterWard(intruder,e));
            if(!world.spawnEntity(intruder))continue;
            intruder.getNavigation().startMovingAlong(path,1.15);
            return true;
        }
        return fail(s,walker?"Leave walkable ground on both sides of the ward for the intruder.":"Leave a clear firing lane outside the ward.");
    }
    /** A demonstration walker follows the live shell when its caster moves or the first route gets interrupted. */
    private static final class EnterWard extends Goal {
        private final HuskEntity walker;
        private final EvokerEntity caster;
        private Vec3d plannedCenter;
        private int retry;
        EnterWard(HuskEntity walker,EvokerEntity caster){
            this.walker=walker;this.caster=caster;setControls(EnumSet.of(Control.MOVE));
        }
        @Override public boolean canStart(){return caster.isAlive() && !caster.isRemoved() && Duskbinder.activeWard(caster)!=null;}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void tick(){
            var shell=Duskbinder.activeWard(caster);if(shell==null)return;
            var here=walker.getBoundingBox().getCenter();var center=shell.center();
            if(here.squaredDistanceTo(center)<Math.pow(shell.radius()-1,2)){walker.getNavigation().stop();return;}
            if(--retry>0)return;
            retry=8;
            if(plannedCenter==null){plannedCenter=center;if(!walker.getNavigation().isIdle())return;}
            if(!walker.getNavigation().isIdle() && center.squaredDistanceTo(plannedCenter)<1)return;
            plannedCenter=center;
            float bearing=(float)Math.toDegrees(Math.atan2(center.x-here.x,here.z-center.z));
            var world=(ServerWorld)walker.getWorld();
            for(float offset:new float[]{0,30,-30,65,-65}){
                var goal=CaptainEventCommand.placeNear(world,center,bearing+offset,Math.max(1,shell.radius()-5));
                if(goal==null || Vec3d.ofCenter(goal).squaredDistanceTo(center)>=Math.pow(shell.radius()-1,2))continue;
                var path=walker.getNavigation().findPathTo(goal,0);
                if(path!=null&&path.reachesTarget()&&walker.getNavigation().startMovingAlong(path,1.15))return;
            }
        }
        @Override public void stop(){walker.getNavigation().stop();}
    }
    private static boolean fail(ServerCommandSource s,String message){s.sendError(Text.literal(message));return false;}

    static void slow(EvokerEntity caster,LivingEntity enemy) {
        if(!RaidCaptains.canAttack(caster,enemy))return;
        // Six levels reduce walking speed by 90%. The brief refresh also handles crossing two overlapping wards.
        var existing=enemy.getStatusEffect(StatusEffects.SLOWNESS);
        if(existing==null || existing.getAmplifier()<5 || existing.getDuration()<=3)
            enemy.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,7,5,false,false,true),caster);
    }

    /** Nearest exposed crown or incoming shield face on a line segment, before ordinary world occlusion. */
    public record SurfaceHit(Vec3d point,Vec3d normal,EvokerEntity caster,WardTotemEntity crown,Duskbinder.BeamContact ward) {}
    public static SurfaceHit firstContact(ServerWorld w,Vec3d from,Vec3d to){
        return firstContact(w,from,to,0);
    }
    private static SurfaceHit firstContact(ServerWorld w,Vec3d from,Vec3d to,double crownMargin){
        if(!DuskbinderWard.anyOpen(w)||from.squaredDistanceTo(to)<1e-10)return null;
        var ward=DuskbinderWard.contact(w,from,to,true);
        var crown=DuskbinderWard.crownContact(w,from,to,crownMargin);
        if(crown!=null&&(ward==null||from.squaredDistanceTo(crown.point())<=from.squaredDistanceTo(ward.hit())))return crown;
        return ward==null?null:new SurfaceHit(ward.hit(),ward.hit().subtract(ward.center()).normalize(),ward.caster(),null,ward);
    }
    public static void recordImpact(ServerWorld w,SurfaceHit hit,LivingEntity attacker,java.util.UUID shotId){
        if(hit.crown()!=null){
            var box=hit.crown().getBoundingBox();var p=hit.point();
            var surface=new Vec3d(net.minecraft.util.math.MathHelper.clamp(p.x,box.minX,box.maxX),
                net.minecraft.util.math.MathHelper.clamp(p.y,box.minY,box.maxY),net.minecraft.util.math.MathHelper.clamp(p.z,box.minZ,box.maxZ));
            hit.crown().projectileStrike(w,hit.caster(),attacker,shotId,surface);
        } else DuskbinderWard.projectileRipple(w,hit.ward(),shotId==null?0:shotId.hashCode());
    }

    public static boolean tracksCrossings(ProjectileEntity bolt){
        return bolt.getWorld() instanceof ServerWorld w && DuskbinderWard.anyOpen(w) && !bolt.hasVehicle()
            && !parzival.cataclysm.compat.BrimstoneWardCompat.isBrimstone(bolt);
    }

    /** Inspect distance actually travelled, after vanilla collision and drag. A stopped shot inside never gets boosted. */
    public static void crossedOutwards(ProjectileEntity bolt,Vec3d from){
        if(!(bolt.getWorld() instanceof ServerWorld w)||bolt.isRemoved())return;
        DuskbinderWard.exits(w,from,bolt.getPos(),hit->{
            DuskbinderWard.projectileRipple(w,hit,bolt.getId());
            if(!(bolt instanceof ArrowEntity || bolt instanceof net.minecraft.entity.projectile.SpectralArrowEntity))return;
            Vec3d motion=bolt.getVelocity();
            if(motion.dotProduct(hit.hit().subtract(hit.center()))<=0)return;
            bolt.setVelocity(motion.multiply(1.35));bolt.velocityModified=true;
            var packet=new net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket(bolt);
            for(var p:net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(bolt))p.networkHandler.sendPacket(packet);
        });
    }

    public static boolean blockIncoming(ProjectileEntity bolt) {
        if(!(bolt.getWorld() instanceof ServerWorld w)||bolt.isRemoved()||bolt.hasVehicle()||!DuskbinderWard.anyOpen(w))return false;
        // Enchancement's Brimstone is an anchored ray. Its own tick resolves both ray segments.
        if(parzival.cataclysm.compat.BrimstoneWardCompat.isBrimstone(bolt))return false;
        Vec3d from=bolt.getPos(),velocity=bolt.getVelocity();
        var hit=firstContact(w,from,from.add(velocity),.30);
        if(hit==null)return false;
        var at=hit.point();
        if(w.raycast(new RaycastContext(from,at,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,bolt))
                .getType()!=HitResult.Type.MISS)return false;
        if(ProjectileUtil.raycast(bolt,from,at,bolt.getBoundingBox().stretch(at.subtract(from)).expand(1),
                e->e!=hit.crown()&&(hit.ward()==null||e.getBoundingBox().getCenter().squaredDistanceTo(hit.ward().center())>hit.ward().radius()*hit.ward().radius())
                    &&((WardProjectileAccessor)bolt).cataclysm$canHit(e),from.squaredDistanceTo(at)+.0001)!=null)return false;

        recordImpact(w,hit,bolt.getOwner() instanceof LivingEntity living?living:null,bolt.getUuid());
        Vec3d n=hit.normal();
        Vec3d outgoing=velocity.subtract(n.multiply(2*velocity.dotProduct(n))).multiply(.8);
        // Keep the real projectile, its contents, pickup permissions, enchantments and original owner.
        var outside=at.add(n.multiply(.08));bolt.setPosition(outside.x,outside.y,outside.z);
        if(bolt instanceof parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity magic)
            magic.aimStraight(outgoing,outgoing.length());
        else{
            bolt.setVelocity(outgoing);
            ProjectileUtil.setRotationFromVelocity(bolt,1);
        }
        if(bolt instanceof net.minecraft.entity.projectile.ExplosiveProjectileEntity fire){
            Vec3d power=new Vec3d(fire.powerX,fire.powerY,fire.powerZ);
            double acceleration=power.length();var away=outgoing.normalize().multiply(acceleration);
            fire.powerX=away.x;fire.powerY=away.y;fire.powerZ=away.z;
        }
        bolt.velocityModified=true;
        var teleport=new net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket(bolt);
        var motion=new net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket(bolt);
        for(var p:net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(bolt)){
            p.networkHandler.sendPacket(teleport);p.networkHandler.sendPacket(motion);
        }
        return true;
    }
}
