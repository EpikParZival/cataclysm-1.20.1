package parzival.cataclysm.character.type.illager.raid;

import java.util.EnumSet;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.type.illager.rts.*;

/** A small rear fire-support unit, firing actual charged crossbows at targets or buildings. */
public final class RaidFireSupport {
    public static final String TAG="cataclysm_fire_crossbow";
    private RaidFireSupport(){}
    public static boolean active(Entity entity){return entity instanceof RaiderEntity mob&&SeekHornRaid.isCommanded(mob)&&mob.getCommandTags().contains(TAG)&&!RaidOrders.defensive(mob);}
    public static void spawn(Raid raid,ServerWorld world){
        if(raid.getGroupsSpawned()!=1||((CommandedRaid)raid).cataclysm$isDefensive())return;
        var owner=world.getServer().getPlayerManager().getPlayer(((CommandedRaid)raid).cataclysm$getCommander());
        if(owner==null||owner.getWorld()!=world)return;
        Vec3d forward=owner.getRotationVec(1).multiply(1,0,1).normalize();if(forward.lengthSquared()<0.1)forward=new Vec3d(0,0,1);
        Vec3d side=new Vec3d(forward.z,0,-forward.x);
        for(int i=-1;i<=1;i++){
            var ground=BlockPos.ofFloored(owner.getPos().subtract(forward.multiply(7)).add(side.multiply(i*3))).down();
            var feet=RtsActors.standingPosition(world,ground);if(feet==null)continue;
            var mob=EntityType.PILLAGER.create(world);mob.addCommandTag(TAG);raid.addRaider(1,mob,feet.down(),false);
            mob.refreshPositionAndAngles(feet.getX()+0.5,feet.getY(),feet.getZ()+0.5,owner.getYaw(),0);
            mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));mob.setCanPickUpLoot(false);
        }
    }
    public static void projectile(PillagerEntity mob,ProjectileEntity projectile){
        if(!active(mob)||!(projectile instanceof PersistentProjectileEntity arrow))return;
        arrow.addCommandTag(RaidFireProjectiles.ARROW);arrow.setOnFireFor(100);
        arrow.pickupType=PersistentProjectileEntity.PickupPermission.DISALLOWED;
        StoppedRaids.bind(arrow,RtsVillageRewards.raidId(mob));
    }
    public static Vec3d villageCenter(RaiderEntity mob){
        int id=RtsVillageRewards.raidId(mob);
        if(mob.getWorld() instanceof ServerWorld world)for(var c:RtsState.get(world.getServer()).campaigns)if(c.raidId==id&&c.dimension.equals(RtsEngine.dimension(world)))return c.center.toCenterPos();
        return mob.getRaid()!=null?mob.getRaid().getCenter().toCenterPos():mob.getPos();
    }
    public static Vec3d firingPosition(RaiderEntity mob,Vec3d center){
        Vec3d away=mob.getPos().subtract(center).multiply(1,0,1).normalize();if(away.lengthSquared()<0.1)away=new Vec3d(0,0,-1);
        return center.add(away.multiply(28));
    }
    public static void shootVolley(PillagerEntity mob,ProjectileEntity projectile,Vec3d target,float spread){
        Vec3d delta=target.subtract(projectile.getPos());double range=Math.max(1,delta.horizontalLength());
        // A real ballistic arc at roughly 40 degrees; staggered crossbow loading creates a rolling volley.
        double elevation=Math.toRadians(40),cos=Math.cos(elevation),sin=Math.sin(elevation);
        double speed=Math.sqrt(0.05*range*range/Math.max(0.2,2*cos*cos*(range*Math.tan(elevation)-delta.y)));
        speed=Math.max(0.7,Math.min(3.15,speed));Vec3d horizontal=new Vec3d(delta.x/range,0,delta.z/range).rotateY((float)Math.toRadians(spread));
        projectile.setVelocity(horizontal.x*cos,sin,horizontal.z*cos,(float)speed,1.2F);
    }
    public static final class Volley extends Goal{
        private final RaiderEntity mob;private Vec3d aimAt;private int ticks,aim;private long nextShot;
        public Volley(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        public boolean canStart(){return active(mob)&&mob.getMainHandStack().isOf(Items.CROSSBOW);}
        public boolean shouldContinue(){return canStart();}
        public boolean shouldRunEveryTick(){return true;}
        public void start(){ticks=aim=0;nextShot=mob.getWorld().getTime()+mob.getRandom().nextInt(35);}
        private Vec3d chooseTarget(ServerWorld world,Vec3d center){
            var target=mob.getTarget();
            if(target!=null&&SeekHornRaid.validTarget(mob,target)&&mob.squaredDistanceTo(target)<=64*64&&mob.getRandom().nextBoolean())return new Vec3d(target.getX(),target.getBodyY(0.6),target.getZ());
            var candidates=world.getEntitiesByClass(net.minecraft.entity.passive.VillagerEntity.class,new Box(BlockPos.ofFloored(center)).expand(36),v->SeekHornRaid.validTarget(mob,v));
            if(!candidates.isEmpty()&&mob.getRandom().nextInt(3)==0){var v=candidates.get(mob.getRandom().nextInt(candidates.size()));return new Vec3d(v.getX(),v.getBodyY(0.6),v.getZ());}
            BlockPos origin=BlockPos.ofFloored(center);
            for(int i=0;i<240;i++){
                var p=origin.add(world.random.nextInt(49)-24,world.random.nextInt(14),world.random.nextInt(49)-24);
                if(mob.squaredDistanceTo(p.toCenterPos())>64*64||RtsProtection.contains(world,p)||!RaidSabotageGoal.isBuilding(world.getBlockState(p),false))continue;
                if(world.getBlockState(p.up()).isAir())return p.up().toCenterPos().add(0,-0.55,0);
                if(world.getBlockState(p.north()).isAir()||world.getBlockState(p.south()).isAir()||world.getBlockState(p.east()).isAir()||world.getBlockState(p.west()).isAir())return p.toCenterPos();
            }
            return target!=null&&SeekHornRaid.validTarget(mob,target)?new Vec3d(target.getX(),target.getBodyY(0.6),target.getZ()):null;
        }
        public void tick(){
            ticks++;var world=(ServerWorld)mob.getWorld();var bow=mob.getMainHandStack();if(!(mob instanceof PillagerEntity pillager)||!bow.isOf(Items.CROSSBOW))return;
            Vec3d center=villageCenter(mob);
            double distance=mob.getPos().subtract(center).horizontalLength();var enemy=mob.getTarget();boolean close=enemy!=null&&mob.squaredDistanceTo(enemy)<18*18;
            if(distance<22||distance>44||close){
                if(ticks%10==1){Vec3d anchor=close?enemy.getPos():center;Vec3d destination=firingPosition(mob,anchor);
                    var feet=RtsActors.standingPosition(world,BlockPos.ofFloored(destination).down());if(feet!=null)mob.getNavigation().startMovingTo(feet.getX()+0.5,feet.getY(),feet.getZ()+0.5,1.0);}
            }else mob.getNavigation().stop();
            if(aimAt==null&&world.getTime()>=nextShot)aimAt=chooseTarget(world,center);
            if(aimAt==null)return;
            mob.getLookControl().lookAt(aimAt);mob.setPitch(-40);
            if(CrossbowItem.isCharged(bow)){
                if(++aim>=10){
                    var n=bow.getOrCreateSubNbt("RaidVolleyAim");n.putDouble("X",aimAt.x);n.putDouble("Y",aimAt.y);n.putDouble("Z",aimAt.z);
                    CrossbowItem.shootAll(world,mob,Hand.MAIN_HAND,bow,3.15F,2);bow.getOrCreateNbt().remove("RaidVolleyAim");
                    CrossbowItem.setCharged(bow,false);pillager.postShoot();mob.swingHand(Hand.MAIN_HAND);aimAt=null;aim=0;nextShot=world.getTime()+35+mob.getRandom().nextInt(35);
                }
            }else if(mob.isUsingItem()){
                if(mob.getItemUseTime()>=CrossbowItem.getPullTime(bow)){mob.stopUsingItem();pillager.setCharging(false);}
            }else {mob.setCurrentHand(Hand.MAIN_HAND);pillager.setCharging(true);}
        }
        public void stop(){mob.clearActiveItem();if(mob instanceof PillagerEntity p)p.setCharging(false);mob.getNavigation().stop();aimAt=null;}
    }
}
