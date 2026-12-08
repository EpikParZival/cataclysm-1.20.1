package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.RoyalGuards;

/** A persisted, non-hostile victory procession belonging only to commanded raids. */
public final class RaidAftermath {
    public static final String TAG="cataclysm_victory_procession";
    private static final double RETREAT_RUN = 1.2;
    private static final String SHOOTER="cataclysm_victory_fireworks";
    public static final int CELEBRATION=200, TIMEOUT=4800;
    private RaidAftermath(){}
    public static boolean active(Entity entity){return entity.getCommandTags().contains(TAG)||RoyalGuards.isDeparting(entity);}
    public static RtsState.Campaign campaign(Entity entity){
        if(!(entity.getWorld() instanceof ServerWorld world))return null;
        return RtsState.get(world.getServer()).campaigns.stream().filter(c->c.processionStarted&&c.dimension.equals(RtsEngine.dimension(world))&&c.procession.contains(entity.getUuid())).findFirst().orElse(null);
    }
    public static boolean canResumeRetreat(ServerWorld world,Entity entity){
        if(!(entity instanceof RaiderEntity))return false;
        String dimension=RtsEngine.dimension(world);
        return RtsState.get(world.getServer()).campaigns.stream().anyMatch(c->c.retreat&&c.processionStarted
                &&c.aftermathTicks<TIMEOUT&&c.dimension.equals(dimension)
                &&parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids.belongsTo(entity,c.raidId));
    }
    public static void register(){
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
            if(entity.getWorld() instanceof ServerWorld world){var state=RtsState.get(world.getServer());for(var c:state.campaigns){
                if(c.procession.remove(entity.getUuid())){c.animalClaims.entrySet().removeIf(e->e.getValue().equals(entity.getUuid()));state.markDirty();}
                if(c.animalClaims.remove(entity.getUuid())!=null){c.livestock.remove(entity.getUuid());state.markDirty();}
            }}
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(RoyalGuards.isDeparting(entity))return;
            if(entity instanceof RaiderEntity mob&&!active(mob)){
                for(var c:RtsState.get(world.getServer()).campaigns)if(c.processionStarted&&c.dimension.equals(RtsEngine.dimension(world))&&parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids.belongsTo(mob,c.raidId)){
                    if(c.aftermathTicks>=TIMEOUT)mob.discard();
                    else {enlist(c,mob);RtsState.get(world.getServer()).markDirty();}
                    break;
                }
            }
            if(active(entity)){var c=campaign(entity);if(c==null||c.aftermathTicks>=TIMEOUT)entity.discard();}
            if(entity instanceof AnimalEntity animal)for(var c:RtsState.get(world.getServer()).campaigns)
                if(c.aftermathTicks>=TIMEOUT&&c.livestock.contains(animal.getUuid())&&!(animal.getHoldingEntity() instanceof net.minecraft.entity.player.PlayerEntity))animal.discard();
        });
    }
    public static void begin(ServerWorld world,RtsState.Campaign c,Raid raid){
        if(c.processionStarted)return;
        c.processionStarted=true;c.aftermathTicks=0;
        c.stage=c.retreat?3:0;c.stageTicks=0;c.exit=c.center.add(c.radius+48,0,0);
        int shooters=0;
        Set<RaiderEntity> members=new HashSet<>(raid.getAllRaiders());
        for(Entity e:world.iterateEntities())if(e instanceof RaiderEntity mob&&parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids.belongsTo(mob,c.raidId))members.add(mob);
        for(var mob:members){
            if(!mob.isAlive())continue;
            raid.removeFromWave(mob,false);
            parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids.bind(mob,c.raidId);
            enlist(c,mob);
            if(!c.retreat&&mob instanceof PillagerEntity&&mob.getMainHandStack().isOf(Items.CROSSBOW)&&shooters++%3==0)mob.addCommandTag(SHOOTER);
        }
        raid.invalidate();world.getRaidManager().markDirty();
        var leftovers=new ArrayList<Entity>();
        for(Entity e:world.iterateEntities())if(e instanceof VexEntity vex&&vex.getOwner()!=null&&c.procession.contains(vex.getOwner().getUuid())
                ||e instanceof net.minecraft.entity.projectile.ProjectileEntity projectile&&projectile.getOwner()!=null&&c.procession.contains(projectile.getOwner().getUuid())
                ||e instanceof TntEntity tnt&&tnt.getOwner()!=null&&c.procession.contains(tnt.getOwner().getUuid())
                ||(e instanceof VexEntity||e instanceof TntEntity||e instanceof net.minecraft.entity.projectile.ProjectileEntity)
                &&parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids.belongsTo(e,c.raidId))leftovers.add(e);
        leftovers.forEach(Entity::discard);
        if(!c.retreat)for(int dx:new int[]{0,-2,2}){
            BlockPos feet=RtsActors.standingPosition(world,c.center.add(dx,-1,0));
            if(feet==null||!world.getBlockState(feet).isAir()||RtsProtection.contains(world,feet))continue;
            world.setBlockState(feet,Blocks.WHITE_BANNER.getDefaultState());
            if(world.getBlockEntity(feet) instanceof BannerBlockEntity banner){banner.readFrom(Raid.getOminousBanner());banner.markDirty();world.updateListeners(feet,world.getBlockState(feet),world.getBlockState(feet),3);}
        }
        RtsState.get(world.getServer()).markDirty();
    }
    public static boolean isCelebrationAmmo(ItemStack stack){return stack.isOf(Items.FIREWORK_ROCKET)&&stack.hasNbt()&&stack.getNbt().getBoolean("CataclysmCelebrationRocket");}
    public static ItemStack firework(){
        ItemStack rocket=new ItemStack(Items.FIREWORK_ROCKET);rocket.getOrCreateNbt().putBoolean("CataclysmCelebrationRocket",true);
        NbtCompound fireworks=rocket.getOrCreateSubNbt("Fireworks");fireworks.putByte("Flight",(byte)1);
        NbtCompound explosion=new NbtCompound();explosion.putByte("Type",(byte)0);explosion.putBoolean("Trail",true);
        explosion.putIntArray("Colors",new int[]{0x39424C,0x802C35,0xB6C8CA});
        NbtList effects=new NbtList();effects.add(explosion);fireworks.put("Explosions",effects);return rocket;
    }
    public static void enlist(RtsState.Campaign c,RaiderEntity mob){
        mob.addCommandTag(TAG);mob.removeScoreboardTag(SeekHornRaid.RAIDER_TAG);
        mob.removeScoreboardTag(SeekHornRaid.BOMBER_TAG);mob.removeScoreboardTag(SeekHornRaid.FIRESTARTER_TAG);
        mob.removeScoreboardTag(parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.TAG);
        mob.removeScoreboardTag(parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.DEFENSIVE);
        mob.setRaid(null);mob.setTarget(null);mob.setAttacking(false);mob.clearActiveItem();
        if(mob instanceof PillagerEntity pillager)pillager.setCharging(false);mob.setAbleToJoinRaid(false);mob.setPersistent();
        c.procession.add(mob.getUuid());
    }
    public static void tick(MinecraftServer server,RtsState.Campaign c){
        if(!c.processionStarted||c.aftermathTicks>=TIMEOUT)return;
        ServerWorld world=RtsEngine.world(server,c.dimension);if(world==null)return;
        c.aftermathTicks+=20;c.stageTicks+=20;
        if(c.exit==null)c.exit=c.center.add(c.radius+48,0,0);
        var mobs=new ArrayList<RaiderEntity>();for(UUID id:c.procession)if(world.getEntity(id) instanceof RaiderEntity m&&m.isAlive())mobs.add(m);
        if(c.stage==0&&c.aftermathTicks>=CELEBRATION){c.stage=1;c.stageTicks=0;}
        if(c.stage==1&&!mobs.isEmpty()){
            for(var animal:world.getEntitiesByClass(AnimalEntity.class,c.box(),RaidAftermath::livestock)){
                var holder=c.animalClaims.get(animal.getUuid());
                if(holder==null||mobs.stream().noneMatch(m->m.getUuid().equals(holder))){
                    var carrier=mobs.stream().min(Comparator.comparingDouble(m->m.squaredDistanceTo(animal)+100*c.animalClaims.values().stream().filter(m.getUuid()::equals).count())).orElseThrow();
                    c.animalClaims.put(animal.getUuid(),carrier.getUuid());
                }
            }
            boolean collected=true;
            for(var id:c.animalClaims.keySet()){
                var e=world.getEntity(id);
                if(e instanceof AnimalEntity animal&&animal.isAlive()&&!(animal.getHoldingEntity() instanceof net.minecraft.entity.player.PlayerEntity)){
                    if(!(animal.getHoldingEntity() instanceof RaiderEntity m&&c.procession.contains(m.getUuid())))collected=false;
                }else if(e==null)collected=false;
            }
            if(collected){c.stage=2;c.stageTicks=0;}
        }
        if(!c.retreat&&c.stage>=2&&c.stage<3)for(var id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity a&&livestock(a)){c.stage=1;c.stageTicks=0;break;}
        if(c.stage==2&&!mobs.isEmpty()){
            boolean gathered=mobs.size()==c.procession.size()&&mobs.stream().allMatch(m->m.getPos().subtract(c.center.toCenterPos()).horizontalLengthSquared()<=144);
            for(var id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity a&&!(a.getHoldingEntity() instanceof net.minecraft.entity.player.PlayerEntity)&&a.getPos().subtract(c.center.toCenterPos()).horizontalLengthSquared()>324)gathered=false;
            if(gathered){c.stage=3;c.stageTicks=0;}
        }
        boolean outside=!c.retreat&&c.stage==3&&c.stageTicks>=100&&!mobs.isEmpty()&&mobs.size()==c.procession.size()
                &&mobs.stream().allMatch(m->m.getPos().subtract(c.center.toCenterPos()).horizontalLengthSquared()>Math.pow(c.radius+24,2));
        if(outside)for(var id:c.livestock){
            var entity=world.getEntity(id);
            if(entity instanceof AnimalEntity a&&!(a.getHoldingEntity() instanceof net.minecraft.entity.player.PlayerEntity)){
                if(!(a.getHoldingEntity() instanceof RaiderEntity carrier&&c.procession.contains(carrier.getUuid()))||a.getPos().subtract(c.center.toCenterPos()).horizontalLengthSquared()<=Math.pow(c.radius+20,2))outside=false;
            }else if(entity==null)outside=false;
        }
        if(outside||(c.retreat&&c.procession.isEmpty())||c.aftermathTicks>=TIMEOUT){for(var mob:mobs)leave(world,c,mob);c.aftermathTicks=TIMEOUT;}
        RtsState.get(server).markDirty();
    }
    private static void leave(ServerWorld world,RtsState.Campaign c,RaiderEntity mob){
        for(UUID id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity animal&&animal.getHoldingEntity()==mob){animal.detachLeash(true,false);animal.discard();}
        mob.discard();
    }
    public static boolean livestock(AnimalEntity animal){
        return animal.isAlive()&&!animal.isLeashed()&&!animal.hasPassengers();
    }
    public static void tryRetreatStep(ServerWorld world,RaiderEntity mob,Vec3d outward){
        Vec3d direction=outward.normalize();
        for(int angle:new int[]{0,35,-35,70,-70,105,-105,150,-150}){
            Vec3d heading=direction.rotateY((float)Math.toRadians(angle));
            for(int distance:new int[]{12,6}){
                var ground=BlockPos.ofFloored(mob.getPos().add(heading.multiply(distance))).down();
                var feet=RtsActors.standingPosition(world,ground);
                if(feet==null)continue;
                var path=mob.getNavigation().findPathTo(feet,0);
                if(path!=null&&path.reachesTarget()&&mob.getNavigation().startMovingAlong(path,RETREAT_RUN)){
                    mob.setSprinting(true);
                    return;
                }
            }
        }
    }
    public static final class Procession extends Goal {
        private final RaiderEntity mob;private int aimTicks,nextShot;private int ticks;private AnimalEntity animal;private boolean searched;private RtsState.Campaign c;
        private Vec3d retreatStart;
        public Procession(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK,Control.JUMP));}
        @Override public boolean canStart(){if(!mob.getCommandTags().contains(TAG))return false;c=campaign(mob);return c!=null;}
        @Override public boolean shouldContinue(){return canStart();}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){ticks=0;mob.setTarget(null);mob.getNavigation().stop();retreatStart=mob.getPos();}
        @Override public void tick(){
            mob.setTarget(null);mob.setAttacking(false);ticks++;
            if(c.retreat){runAway((ServerWorld)mob.getWorld());return;}
            if(c.stage==0){mob.getNavigation().stop();if(mob instanceof PillagerEntity pillager&&mob.getCommandTags().contains(SHOOTER))celebrate(pillager);return;}
            finishCharging();
            var world=(ServerWorld)mob.getWorld();
            if(c.stage>=1){
                animal=c.animalClaims.entrySet().stream().filter(e->e.getValue().equals(mob.getUuid()))
                        .map(e->world.getEntity(e.getKey())).filter(e->e instanceof AnimalEntity a&&livestock(a))
                        .map(e->(AnimalEntity)e).min(Comparator.comparingDouble(mob::squaredDistanceTo)).orElse(null);
                if(animal!=null){
                    mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.LEAD));mob.getLookControl().lookAt(animal,30,30);
                    if(mob.squaredDistanceTo(animal)<6.25){
                        if(animal instanceof TameableEntity tame){tame.setSitting(false);tame.setInSittingPose(false);}
                        animal.attachLeash(mob,true);animal.setPersistent();c.livestock.add(animal.getUuid());RtsState.get(mob.getServer()).markDirty();
                    }else if(ticks%20==0)mob.getNavigation().startMovingTo(animal,0.8);
                    return;
                }
            }
            if(ticks%20!=0)return;
            for(var id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity following&&following.getHoldingEntity()==mob&&mob.squaredDistanceTo(following)>36){mob.getNavigation().stop();return;}
            double angle=(mob.getUuid().getLeastSignificantBits()&255)*Math.PI/128;
            Vec3d destination;
            if(c.stage<3)destination=c.center.toCenterPos().add(Math.cos(angle)*5,0,Math.sin(angle)*5);
            else {
                destination=(c.exit==null?c.center.add(c.radius+48,0,0):c.exit).toCenterPos().add(0,0,Math.sin(angle)*5);
                // Ahead-of-column troops wait for stragglers, preserving a shared departure.
                double rear=mob.getX();for(var id:c.procession)if(world.getEntity(id) instanceof RaiderEntity other&&other.isAlive())rear=Math.min(rear,other.getX());
                if(mob.getX()-rear>14){mob.getNavigation().stop();return;}
            }
            Vec3d step=destination.subtract(mob.getPos()).multiply(1,0,1);if(step.lengthSquared()>144)step=step.normalize().multiply(12);
            BlockPos target=RtsActors.standingPosition(world,BlockPos.ofFloored(mob.getPos().add(step)).down());
            if(target!=null)mob.getNavigation().startMovingTo(target.getX()+0.5,target.getY(),target.getZ()+0.5,0.65);
        }
        private void runAway(ServerWorld world){
            Vec3d outward=mob.getPos().subtract(c.center.toCenterPos()).multiply(1,0,1);
            double distanceRun=mob.getPos().subtract(retreatStart).horizontalLengthSquared();
            if(ticks>=60&&distanceRun>=14*14&&(outward.horizontalLengthSquared()>=Math.pow(c.radius+8,2)||distanceRun>=32*32)){
                c.procession.remove(mob.getUuid());
                RtsState.get(world.getServer()).markDirty();
                mob.discard();
                return;
            }
            if(ticks%12!=1||!mob.getNavigation().isIdle())return;
            if(outward.horizontalLengthSquared()<4){
                double angle=(mob.getUuid().getLeastSignificantBits()&255)*Math.PI/128;
                outward=new Vec3d(Math.cos(angle),0,Math.sin(angle));
            }
            tryRetreatStep(world,mob,outward);
        }
        private void celebrate(PillagerEntity pillager){
            ItemStack crossbow=mob.getMainHandStack();
            if(!crossbow.isOf(Items.CROSSBOW))return;
            mob.getLookControl().lookAt(mob.getX(),mob.getEyeY()+20,mob.getZ());mob.setPitch(-85);
            if(CrossbowItem.isCharged(crossbow)){
                if(!CrossbowItem.hasProjectile(crossbow,Items.FIREWORK_ROCKET)){
                    CrossbowItem.setCharged(crossbow,false);crossbow.getOrCreateNbt().remove("ChargedProjectiles");return;
                }
                if(++aimTicks>=10){
                    CrossbowItem.shootAll(mob.getWorld(),mob,Hand.MAIN_HAND,crossbow,1.6F,0);
                    CrossbowItem.setCharged(crossbow,false);pillager.postShoot();mob.swingHand(Hand.MAIN_HAND);
                    aimTicks=0;nextShot=ticks+20;
                }
                return;
            }
            if(mob.isUsingItem()){
                if(mob.getItemUseTime()>=CrossbowItem.getPullTime(crossbow)){
                    // Vanilla onStoppedUsing consumes the off-hand rocket and writes ChargedProjectiles.
                    mob.stopUsingItem();pillager.setCharging(false);aimTicks=0;
                }
                return;
            }
            if(ticks<nextShot||c.aftermathTicks+CrossbowItem.getPullTime(crossbow)+10>=CELEBRATION)return;
            if(!mob.getOffHandStack().isEmpty()&&!isCelebrationAmmo(mob.getOffHandStack()))return;
            mob.equipStack(EquipmentSlot.OFFHAND,firework());mob.setEquipmentDropChance(EquipmentSlot.OFFHAND,0);
            mob.setCurrentHand(Hand.MAIN_HAND);pillager.setCharging(true);
        }
        private void finishCharging(){
            if(!(mob instanceof PillagerEntity pillager)||!mob.getCommandTags().contains(SHOOTER))return;
            mob.clearActiveItem();pillager.setCharging(false);
            if(isCelebrationAmmo(mob.getOffHandStack()))mob.equipStack(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            ItemStack crossbow=mob.getMainHandStack();
            if(crossbow.isOf(Items.CROSSBOW)&&CrossbowItem.hasProjectile(crossbow,Items.FIREWORK_ROCKET)){
                CrossbowItem.setCharged(crossbow,false);crossbow.getOrCreateNbt().remove("ChargedProjectiles");
            }
        }
        @Override public void stop(){finishCharging();if(c!=null&&c.retreat)mob.setSprinting(false);mob.getNavigation().stop();}
    }
}
