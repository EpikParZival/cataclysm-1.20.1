package parzival.cataclysm.character.type.illager.raid;

import net.minecraft.block.*;
import net.minecraft.entity.*;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.*;
import net.minecraft.world.GameRules;
import parzival.cataclysm.character.type.illager.rts.*;

public final class RaidFireProjectiles {
    public static final String TORCH="cataclysm_thrown_raid_torch",ARROW="cataclysm_raid_fire_arrow";
    private RaidFireProjectiles(){}
    public static boolean tagged(Entity e){return e.getCommandTags().contains(TORCH)||e.getCommandTags().contains(ARROW);}
    public static boolean throwTorch(ServerWorld world,RaiderEntity mob,BlockPos building){
        if(RaidOrders.defensive(mob)||!SeekHornRaid.isSpecialist(mob)||!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)||RtsProtection.contains(world,building))return false;
        var torch=new SnowballEntity(world,mob);torch.setItem(new ItemStack(Items.TORCH));torch.addCommandTag(TORCH);StoppedRaids.bind(torch,RtsVillageRewards.raidId(mob));
        Vec3d aim=building.toCenterPos().subtract(torch.getPos());double horizontal=aim.horizontalLength();
        torch.setVelocity(aim.x,aim.y+horizontal*0.04,aim.z,1.4F,0);
        if(!world.spawnEntity(torch))return false;
        mob.swingHand(net.minecraft.util.Hand.MAIN_HAND);mob.playSound(SoundEvents.ENTITY_SNOWBALL_THROW,1,0.65F);return true;
    }
    public static void tick(Entity e){
        if(!tagged(e)||!(e.getWorld() instanceof ServerWorld world))return;
        boolean torch=e.getCommandTags().contains(TORCH);
        if(e.age>240){e.discard();return;}
        if(e.age%2==0){
            Vec3d back=e.getVelocity().multiply(-0.4);Vec3d p=e.getPos().add(back);
            world.spawnParticles(ParticleTypes.SMOKE,p.x,p.y+0.1,p.z,torch?4:2,0.035,0.05,0.035,0.015);
            world.spawnParticles(torch?ParticleTypes.FLAME:ParticleTypes.SMALL_FLAME,e.getX(),e.getY(),e.getZ(),torch?5:1,torch?0.14:0.025,torch?0.18:0.025,0.025,0.01);
        }
    }
    public static void hit(ProjectileEntity projectile,HitResult hit){
        if(!tagged(projectile)||!(projectile.getWorld() instanceof ServerWorld world))return;
        if(projectile.getOwner() instanceof RaiderEntity owner&&(RaidOrders.defensive(owner)||RaidAftermath.active(owner)))return;
        if(hit instanceof BlockHitResult block){ignite(world,projectile,block.getBlockPos(),block.getBlockPos().offset(block.getSide()));}
        else if(hit instanceof EntityHitResult entity&&projectile.getCommandTags().contains(TORCH)&&entity.getEntity() instanceof LivingEntity victim&&!RtsProtection.protects(victim)){
            if(projectile.getOwner() instanceof RaiderEntity owner&&SeekHornRaid.validTarget(owner,victim))victim.setOnFireFor(6);
        }
    }
    public static boolean ignite(ServerWorld world,Entity source,BlockPos building,BlockPos site){
        if(!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)||!RaidSabotageGoal.isBuilding(world.getBlockState(building),false)
                ||RtsProtection.contains(world,building)||RtsProtection.contains(world,site)||!world.getWorldBorder().contains(site)
                ||!world.isAir(site)||!world.getFluidState(site).isEmpty())return false;
        BlockState fire=AbstractFireBlock.getState(world,site);if(!fire.canPlaceAt(world,site))return false;
        if(!world.setBlockState(site,fire,Block.NOTIFY_ALL))return false;
        RtsVillageRewards.noteFire(world,site,RtsVillageRewards.raidId(source));
        world.spawnParticles(ParticleTypes.FLAME,site.getX()+0.5,site.getY()+0.3,site.getZ()+0.5,18,0.25,0.2,0.25,0.04);return true;
    }
}
