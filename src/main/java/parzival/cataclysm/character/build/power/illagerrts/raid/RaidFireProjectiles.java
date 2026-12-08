package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.minecraft.block.*;
import net.minecraft.entity.*;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.*;
import net.minecraft.world.GameRules;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class RaidFireProjectiles {
    public static final String TORCH="cataclysm_thrown_raid_torch",ARROW="cataclysm_raid_fire_arrow";
    private RaidFireProjectiles(){}
    public static boolean tagged(Entity e){return e.getCommandTags().contains(TORCH)||e.getCommandTags().contains(ARROW)
            || e instanceof PersistentProjectileEntity a && IncendiaryArrows.hasFireTrail(a);}
    public static boolean throwTorch(ServerWorld world,RaiderEntity mob,BlockPos building){
        if(RaidOrders.defensive(mob)||!SeekHornRaid.isSpecialist(mob)||!world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)||RtsProtection.contains(world,building))return false;
        var torch=new SnowballEntity(world,mob);torch.setItem(new ItemStack(Items.TORCH));torch.addCommandTag(TORCH);StoppedRaids.bind(torch,RtsVillageRewards.raidId(mob));
        Vec3d aim=building.toCenterPos().subtract(torch.getPos());double horizontal=aim.horizontalLength();
        torch.setVelocity(aim.x,aim.y+horizontal*0.04,aim.z,1.4F,0);
        if(!world.spawnEntity(torch))return false;
        IllagerBattleSounds.play(mob,IllagerBattleSounds.Cue.TORCH_CAST);
        mob.swingHand(net.minecraft.util.Hand.MAIN_HAND);mob.playSound(SoundEvents.ENTITY_SNOWBALL_THROW,1,0.65F);return true;
    }
    public static void tick(Entity e){
        if(!tagged(e)||!(e.getWorld() instanceof ServerWorld world))return;
        boolean torch=e.getCommandTags().contains(TORCH);
        if(e.age>240){e.discard();return;}
        // The arrow trail is rendered from tracked flight positions on each client.
        if(!torch)return;
        if(e.age%2==0){
            Vec3d back=e.getVelocity().multiply(-0.4);Vec3d p=e.getPos().add(back);
            world.spawnParticles(ParticleTypes.SMOKE,p.x,p.y+0.1,p.z,torch?4:2,0.035,0.05,0.035,0.015);
            world.spawnParticles(torch?ParticleTypes.FLAME:ParticleTypes.SMALL_FLAME,e.getX(),e.getY(),e.getZ(),torch?5:1,torch?0.14:0.025,torch?0.18:0.025,0.025,0.01);
        }
    }
    public static void hit(ProjectileEntity projectile,HitResult hit){
        if(!tagged(projectile)||!(projectile.getWorld() instanceof ServerWorld world))return;
        boolean arrow=projectile instanceof PersistentProjectileEntity;
        if(!(projectile.getOwner() instanceof RaiderEntity owner) || RaidOrders.defensive(owner) || RaidAftermath.active(owner)
                || StoppedRaids.get(world).shouldRemove(projectile)) {
            if(arrow && hit instanceof BlockHitResult)projectile.extinguish();
            return;
        }
        if(arrow && !projectile.isOnFire())return;
        if(hit instanceof BlockHitResult block){
            BlockPos building=block.getBlockPos();
            if(arrow && !canIgniteImpact(world,building)){
                // Vanilla block callbacks run next. Extinguish this hit so a protected
                // TNT block or campfire cannot bypass mobGriefing/settlement ownership.
                projectile.extinguish();return;
            }
            BlockPos site=arrow ? arrowIgnitionSite(world,building,block.getSide()) : ignitionSite(world,building,block.getSide());
            if(site!=null)ignite(world,projectile,building,site);
        }
        else if(hit instanceof EntityHitResult entity&&projectile.getCommandTags().contains(TORCH)&&entity.getEntity() instanceof LivingEntity victim&&!RtsProtection.protects(victim)){
            if(SeekHornRaid.validTarget(owner,victim))victim.setOnFireFor(6);
        }
    }
    static BlockPos ignitionSite(ServerWorld world,BlockPos building,Direction impactSide){
        if(!canIgniteBuilding(world,building))return null;
        return adjacentFireSpace(world,building,impactSide);
    }
    private static BlockPos arrowIgnitionSite(ServerWorld world,BlockPos block,Direction face) {
        if(!canIgniteImpact(world,block))return null;
        return adjacentFireSpace(world,block,face);
    }
    private static BlockPos adjacentFireSpace(ServerWorld world,BlockPos building,Direction impactSide) {
        BlockPos preferred=building.offset(impactSide);
        if(canPlaceFire(world,preferred))return preferred;
        for(Direction side:Direction.values()){
            BlockPos adjacent=building.offset(side);
            if(side!=impactSide&&canPlaceFire(world,adjacent))return adjacent;
        }
        return null;
    }
    private static boolean canIgniteImpact(ServerWorld w,BlockPos pos){
        if(!w.isChunkLoaded(pos) || !w.getWorldBorder().contains(pos) || !w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)
                || RtsProtection.contains(w,pos))return false;
        BlockState state=w.getBlockState(pos);
        return state.getFluidState().isEmpty() && !state.getCollisionShape(w,pos).isEmpty();
    }
    private static boolean canIgniteBuilding(ServerWorld world,BlockPos building){
        BlockState state=world.getBlockState(building);
        return world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)
                &&RaidSabotageGoal.isBuilding(state,false)
                &&(!state.contains(Properties.WATERLOGGED)||!state.get(Properties.WATERLOGGED))
                &&!RtsProtection.contains(world,building);
    }
    private static boolean canPlaceFire(ServerWorld world,BlockPos site){
        return world.isChunkLoaded(site)&&world.getWorldBorder().contains(site)
                &&world.isAir(site)&&world.getFluidState(site).isEmpty()
                &&!RtsProtection.contains(world,site)&&AbstractFireBlock.getState(world,site).canPlaceAt(world,site);
    }
    public static boolean ignite(ServerWorld world,Entity source,BlockPos building,BlockPos site){
        boolean arrow=source instanceof PersistentProjectileEntity a && IncendiaryArrows.hasFireTrail(a);
        if(building.getManhattanDistance(site)!=1 || !(arrow?canIgniteImpact(world,building):canIgniteBuilding(world,building)) || !canPlaceFire(world,site)) return false;
        BlockState fire=AbstractFireBlock.getState(world,site);
        if(!world.setBlockState(site,fire,Block.NOTIFY_ALL))return false;
        RtsVillageRewards.noteFire(world,site,RtsVillageRewards.raidId(source));
        if(tagged(source)) IllagerBattleSounds.at(source,site.toCenterPos(),IllagerBattleSounds.Cue.KINDLE);
        world.spawnParticles(ParticleTypes.FLAME,site.getX()+0.5,site.getY()+0.3,site.getZ()+0.5,18,0.25,0.2,0.25,0.04);return true;
    }
}
