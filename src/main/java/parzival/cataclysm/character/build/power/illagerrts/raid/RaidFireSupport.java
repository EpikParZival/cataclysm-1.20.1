package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.EnumSet;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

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
        IllagerBattleSounds.play(mob,IllagerBattleSounds.Cue.FIRE_VOLLEY);
        IncendiaryArrows.mark(arrow,mob);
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
        Vec3d delta=target.subtract(projectile.getPos());
        // Vanilla arrows move, then lose 1% velocity and gain 0.05 blocks/tick downwards.
        // Solve for an arc passing through the target rather than aiming high and guessing speed.
        Vec3d best=null;
        double bestScore=Double.POSITIVE_INFINITY;
        double travel=0, drop=0, drag=1;
        for(int tick=1;tick<=65;tick++){
            drop+=0.05*travel;
            travel+=drag;
            drag*=0.99;
            Vec3d launch=delta.add(0,drop,0).multiply(1/travel);
            if(launch.lengthSquared()>3.15*3.15)continue;
            double score=Math.abs(Math.atan2(launch.y,launch.horizontalLength())-Math.toRadians(40));
            if(score<bestScore){best=launch;bestScore=score;}
        }
        if(best==null)best=delta.normalize().add(0,0.65,0).normalize().multiply(3.15);
        best=best.rotateY((float)Math.toRadians(spread));
        projectile.setVelocity(best.x,best.y,best.z,(float)best.length(),0);
    }
    public static final class Volley extends Goal{
        private final RaiderEntity mob;private Vec3d aimAt;private int ticks,aim;private long nextShot;
        public Volley(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        public boolean canStart(){return active(mob)&&!RoyalGuards.isGuard(mob)&&mob.getMainHandStack().isOf(Items.CROSSBOW);}
        public boolean shouldContinue(){return canStart();}
        public boolean shouldRunEveryTick(){return true;}
        public void start(){ticks=aim=0;nextShot=mob.getWorld().getTime()+mob.getRandom().nextInt(35);}
        private Vec3d chooseTarget(ServerWorld world,Vec3d center){
            if(world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)){
                Vec3d building=chooseBuilding(world,center);
                if(building!=null)return building;
            }
            var enemy=mob.getTarget();
            if(enemy!=null&&SeekHornRaid.validTarget(mob,enemy)&&mob.squaredDistanceTo(enemy)<=56*56){
                return new Vec3d(enemy.getX(),enemy.getBodyY(0.6),enemy.getZ());
            }
            var villagers=world.getEntitiesByClass(VillagerEntity.class,new Box(BlockPos.ofFloored(center)).expand(36),
                    v->SeekHornRaid.validTarget(mob,v)&&mob.squaredDistanceTo(v)<=56*56);
            if(villagers.isEmpty())return null;
            var villager=villagers.get(mob.getRandom().nextInt(villagers.size()));
            return new Vec3d(villager.getX(),villager.getBodyY(0.6),villager.getZ());
        }
        private Vec3d chooseBuilding(ServerWorld world,Vec3d center){
            BlockPos origin=BlockPos.ofFloored(center);
            int diameter=65,columns=diameter*diameter;
            int first=mob.getRandom().nextInt(columns);
            // 137 and 4225 are coprime: every column is visited if the first candidates fail.
            for(int i=0;i<columns;i++){
                int column=(first+137*i)%columns;
                int dx=column%diameter-32,dz=column/diameter-32;
                if(dx*dx+dz*dz>32*32)continue;
                BlockPos horizontal=origin.add(dx,0,dz);
                if(!world.isChunkLoaded(horizontal)||mob.squaredDistanceTo(horizontal.toCenterPos())>56*56)continue;
                int height=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,horizontal.getX(),horizontal.getZ());
                for(int y=height-1;y>=Math.max(height-5,world.getBottomY());y--){
                    BlockPos block=new BlockPos(horizontal.getX(),y,horizontal.getZ());
                    BlockPos above=block.up();
                    if(!world.isAir(above)||RaidFireProjectiles.ignitionSite(world,block,Direction.UP)==null)continue;
                    Box upper=null;
                    for(Box part:world.getBlockState(block).getCollisionShape(world,block).getBoundingBoxes()){
                        if(upper==null||part.maxY>upper.maxY)upper=part;
                    }
                    if(upper!=null)return Vec3d.of(block).add(upper.getCenter());
                }
            }
            return null;
        }
        public void tick(){
            ticks++;var world=(ServerWorld)mob.getWorld();var bow=mob.getMainHandStack();if(!(mob instanceof PillagerEntity pillager)||!bow.isOf(Items.CROSSBOW))return;
            Vec3d center=villageCenter(mob);
            double distance=mob.getPos().subtract(center).horizontalLength();var enemy=mob.getTarget();boolean close=enemy!=null&&mob.squaredDistanceTo(enemy)<18*18;
            if(distance<22||distance>44||close){
                if(ticks%10==1){Vec3d anchor=close?enemy.getPos():center;Vec3d destination=firingPosition(mob,anchor);
                    var feet=RtsActors.standingPosition(world,BlockPos.ofFloored(destination).down());if(feet!=null)mob.getNavigation().startMovingTo(feet.getX()+0.5,feet.getY(),feet.getZ()+0.5,1.0);}
            }else mob.getNavigation().stop();
            if(aimAt==null&&world.getTime()>=nextShot){
                aimAt=chooseTarget(world,center);
                if(aimAt==null)nextShot=world.getTime()+20;
            }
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
