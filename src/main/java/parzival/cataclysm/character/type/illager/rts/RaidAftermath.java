package parzival.cataclysm.character.type.illager.rts;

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
import net.minecraft.world.Heightmap;
import parzival.cataclysm.character.type.illager.raid.SeekHornRaid;

/** A persisted, non-hostile victory procession belonging only to commanded raids. */
public final class RaidAftermath {
    public static final String TAG="cataclysm_victory_procession";
    private static final String SHOOTER="cataclysm_victory_fireworks";
    public static final int CELEBRATION=200, TIMEOUT=2400;
    private RaidAftermath(){}
    public static boolean active(Entity entity){return entity.getCommandTags().contains(TAG);}
    public static RtsState.Campaign campaign(Entity entity){
        if(!(entity.getWorld() instanceof ServerWorld world))return null;
        return RtsState.get(world.getServer()).campaigns.stream().filter(c->c.processionStarted&&c.dimension.equals(RtsEngine.dimension(world))&&c.procession.contains(entity.getUuid())).findFirst().orElse(null);
    }
    public static void register(){
        ServerEntityEvents.ENTITY_LOAD.register((entity,world)->{
            if(active(entity)){var c=campaign(entity);if(c==null||c.aftermathTicks>=TIMEOUT)entity.discard();}
            if(entity instanceof AnimalEntity animal)for(var c:RtsState.get(world.getServer()).campaigns)
                if(c.aftermathTicks>=TIMEOUT&&c.livestock.contains(animal.getUuid())&&!(animal.getHoldingEntity() instanceof net.minecraft.entity.player.PlayerEntity))animal.discard();
        });
    }
    public static void begin(ServerWorld world,RtsState.Campaign c,Raid raid){
        if(c.processionStarted)return;
        c.processionStarted=true;c.aftermathTicks=0;
        int shooters=0;
        for(var mob:new ArrayList<>(raid.getAllRaiders())){
            if(!mob.isAlive())continue;
            raid.removeFromWave(mob,false);
            mob.addCommandTag(TAG);mob.removeScoreboardTag(SeekHornRaid.RAIDER_TAG);
            mob.removeScoreboardTag(SeekHornRaid.BOMBER_TAG);mob.removeScoreboardTag(SeekHornRaid.FIRESTARTER_TAG);
            mob.setTarget(null);mob.setAttacking(false);mob.setAbleToJoinRaid(false);mob.setPersistent();
            c.procession.add(mob.getUuid());
            if(mob instanceof PillagerEntity&&mob.getMainHandStack().isOf(Items.CROSSBOW)&&shooters++%3==0)mob.addCommandTag(SHOOTER);
        }
        raid.invalidate();world.getRaidManager().markDirty();
        var leftovers=new ArrayList<Entity>();
        for(Entity e:world.iterateEntities())if(e instanceof VexEntity vex&&vex.getOwner()!=null&&c.procession.contains(vex.getOwner().getUuid())
                ||e instanceof TntEntity&&SeekHornRaid.isRaidTnt(e)&&RtsVillageRewards.raidId(e)==c.raidId)leftovers.add(e);
        leftovers.forEach(Entity::discard);
        for(int dx:new int[]{0,-2,2}){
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
    public static void tick(MinecraftServer server,RtsState.Campaign c){
        if(!c.processionStarted||c.aftermathTicks>=TIMEOUT)return;
        ServerWorld world=RtsEngine.world(server,c.dimension);if(world==null)return;
        c.aftermathTicks+=20;
        for(UUID id:c.procession)if(world.getEntity(id) instanceof RaiderEntity mob){
            if(c.aftermathTicks>=TIMEOUT||c.aftermathTicks>=CELEBRATION+100&&mob.getPos().subtract(c.center.toCenterPos()).horizontalLengthSquared()>Math.pow(c.radius+24,2))leave(world,c,mob);
        }
        if(c.aftermathTicks>=TIMEOUT)for(UUID id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity a
                &&(!a.isLeashed()||a.getHoldingEntity()!=null&&c.procession.contains(a.getHoldingEntity().getUuid()))){a.detachLeash(true,false);a.discard();}
        RtsState.get(server).markDirty();
    }
    private static void leave(ServerWorld world,RtsState.Campaign c,RaiderEntity mob){
        for(UUID id:c.livestock)if(world.getEntity(id) instanceof AnimalEntity animal&&animal.getHoldingEntity()==mob){animal.detachLeash(true,false);animal.discard();}
        mob.discard();
    }
    public static boolean livestock(AnimalEntity animal){
        return animal.isAlive()&&!animal.isBaby()&&!animal.isLeashed()
                &&!(animal instanceof TameableEntity tame&&tame.isTamed())
                &&!(animal instanceof AbstractHorseEntity horse&&horse.isTame());
    }
    public static final class Procession extends Goal {
        private final RaiderEntity mob;private int aimTicks,nextShot;private int ticks;private AnimalEntity animal;private boolean searched;private RtsState.Campaign c;
        public Procession(RaiderEntity mob){this.mob=mob;setControls(EnumSet.of(Control.MOVE,Control.LOOK,Control.JUMP));}
        @Override public boolean canStart(){c=campaign(mob);return active(mob)&&c!=null;}
        @Override public boolean shouldContinue(){return canStart();}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){ticks=0;mob.setTarget(null);mob.getNavigation().stop();}
        @Override public void tick(){
            mob.setTarget(null);mob.setAttacking(false);ticks++;
            if(c.aftermathTicks<CELEBRATION){mob.getNavigation().stop();if(mob instanceof PillagerEntity pillager&&mob.getCommandTags().contains(SHOOTER))celebrate(pillager);return;}
            finishCharging();
            boolean alreadyLeads=c.livestock.stream().anyMatch(id->((ServerWorld)mob.getWorld()).getEntity(id) instanceof AnimalEntity a&&a.getHoldingEntity()==mob);
            if(!searched&&!alreadyLeads&&!mob.getCommandTags().contains(SHOOTER)){
                searched=true;
                animal=mob.getWorld().getEntitiesByClass(AnimalEntity.class,mob.getBoundingBox().expand(24),RaidAftermath::livestock).stream()
                        .filter(a->!c.livestock.contains(a.getUuid())).min(Comparator.comparingDouble(mob::squaredDistanceTo)).orElse(null);
            }
            if(animal!=null&&livestock(animal)&&ticks<600){
                mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.LEAD));mob.getLookControl().lookAt(animal,30,30);
                if(mob.squaredDistanceTo(animal)<6.25){animal.attachLeash(mob,true);animal.setPersistent();c.livestock.add(animal.getUuid());RtsState.get(mob.getServer()).markDirty();animal=null;}
                else if(ticks%20==0)mob.getNavigation().startMovingTo(animal,0.8);
                return;
            }
            animal=null;
            if(ticks%20!=0)return;
            double angle=(mob.getUuid().getLeastSignificantBits()&255)*Math.PI/128;
            int distance=c.radius+40;
            Vec3d exit=c.center.toCenterPos().add(Math.cos(angle)*distance,0,Math.sin(angle)*distance);
            Vec3d step=exit.subtract(mob.getPos()).multiply(1,0,1);
            if(step.lengthSquared()>256)step=step.normalize().multiply(16);
            BlockPos target=BlockPos.ofFloored(mob.getPos().add(step));
            ServerWorld world=(ServerWorld)mob.getWorld();
            if(!world.isChunkLoaded(target))return;
            target=world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,target);
            mob.getNavigation().startMovingTo(target.getX()+0.5,target.getY(),target.getZ()+0.5,alreadyLeads?0.75:0.9);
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
        @Override public void stop(){finishCharging();mob.getNavigation().stop();}
    }
}
