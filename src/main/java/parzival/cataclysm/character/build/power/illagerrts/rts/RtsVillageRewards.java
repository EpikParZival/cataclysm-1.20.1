package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.raid.StoppedRaids;

public final class RtsVillageRewards {
    private static final Map<UUID,Integer> burning=new HashMap<>();
    private static final Map<String,Integer> quiet=new HashMap<>();
    private static final ThreadLocal<RtsState.Campaign> spreading=new ThreadLocal<>();
    private RtsVillageRewards(){}
    public static boolean villageTarget(Entity e){return e instanceof VillagerEntity||e instanceof IronGolemEntity;}
    public static int raidId(Entity e){
        if(e instanceof RaiderEntity r&&r.getRaid()!=null)return r.getRaid().getRaidId();
        if(e instanceof VexEntity v&&v.getOwner()!=null)return raidId(v.getOwner());
        if(e!=null)for(String tag:e.getCommandTags())if(tag.startsWith("cataclysm_raid_id_"))try{return Integer.parseInt(tag.substring(18));}catch(NumberFormatException ignored){}
        return -1;
    }
    public static void register(){
        RaidAftermath.register();
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount)->{
            if(entity.getWorld() instanceof ServerWorld world&&villageTarget(entity)&&source.isIn(DamageTypeTags.IS_FIRE)){
                if(!entity.isOnFire()||world.getBlockState(entity.getBlockPos()).isOf(Blocks.FIRE)){
                    burning.remove(entity.getUuid());
                    for(var c:RtsState.get(world.getServer()).campaigns)if(!c.stopped&&c.dimension.equals(RtsEngine.dimension(world))){
                        for(BlockPos p:BlockPos.iterate(entity.getBlockPos().add(-1,0,-1),entity.getBlockPos().add(1,1,1)))if(c.fire.contains(p.asLong())&&world.getBlockState(p).isOf(Blocks.FIRE))burning.put(entity.getUuid(),c.raidId);
                    }
                }
            }return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(RtsVillageRewards::death);
    }
    public static void start(ServerWorld world,Raid raid){
        int radius=RtsConfig.INSTANCE.villageRadius;var state=RtsState.get(world.getServer());
        var villagers=world.getEntitiesByClass(VillagerEntity.class,new Box(raid.getCenter()).expand(radius,48,radius),v->v.isAlive()&&world.isNearOccupiedPointOfInterest(v.getBlockPos()));
        if(villagers.isEmpty())return;
        int x=(int)villagers.stream().mapToDouble(Entity::getX).average().orElse(raid.getCenter().getX());
        int z=(int)villagers.stream().mapToDouble(Entity::getZ).average().orElse(raid.getCenter().getZ());
        BlockPos center=new BlockPos(x,raid.getCenter().getY(),z);
        if(state.campaigns.stream().anyMatch(c->c.rewarded&&c.dimension.equals(RtsEngine.dimension(world))&&c.center.isWithinDistance(center,radius*2)))return;
        var c=new RtsState.Campaign();c.raidId=raid.getRaidId();c.dimension=RtsEngine.dimension(world);c.center=center;c.radius=radius;
        for(var e:world.getEntitiesByClass(LivingEntity.class,c.box(),v->villageTarget(v)&&v.isAlive()))c.victims.add(e.getUuid());
        state.campaigns.add(c);state.markDirty();
    }
    public static void death(LivingEntity victim,DamageSource damage){
        if(!(victim.getWorld() instanceof ServerWorld world)||!villageTarget(victim))return;
        var state=RtsState.get(world.getServer());int id=raidId(damage.getAttacker());if(id<0)id=raidId(damage.getSource());
        if(id<0&&damage.isIn(DamageTypeTags.IS_FIRE))id=burning.getOrDefault(victim.getUuid(),-1);
        Raid raid=id<0?null:world.getRaidManager().getRaid(id);
        boolean own=raid!=null
                &&((parzival.cataclysm.character.build.power.illagerrts.raid.CommandedRaid)raid).cataclysm$getCommander()!=null;
        if(victim instanceof VillagerEntity&&(own||damage.getAttacker() instanceof net.minecraft.server.network.ServerPlayerEntity player&&RtsEngine.authorized(player)
                ||damage.getAttacker()!=null&&RtsActors.isActor(damage.getAttacker())))state.villagerKills++;
        for(var c:state.campaigns)if(!c.stopped&&!c.rewarded&&c.dimension.equals(RtsEngine.dimension(world))
                &&(c.victims.contains(victim.getUuid())||c.box().contains(victim.getPos()))){
            c.victims.add(victim.getUuid());c.killed.add(victim.getUuid());c.failed=false;
            quiet.remove(c.dimension+":"+c.raidId);
        }
        burning.remove(victim.getUuid());state.markDirty();
    }
    public static void tick(MinecraftServer server,RtsState state){
        for(var c:state.campaigns){
            if(c.processionStarted){RaidAftermath.tick(server,c);continue;}
            if(c.rewarded)continue;
            if(c.stopped)continue;ServerWorld world=RtsEngine.world(server,c.dimension);if(world==null)continue;
            Raid raid=world.getRaidManager().getRaid(c.raidId);if(raid==null||raid.hasStopped()){c.stopped=true;state.markDirty();continue;}
            boolean loaded=true;
            for(int x=(c.center.getX()-c.radius)>>4;x<=(c.center.getX()+c.radius)>>4;x++)for(int z=(c.center.getZ()-c.radius)>>4;z<=(c.center.getZ()+c.radius)>>4;z++)if(!world.isChunkLoaded(x,z))loaded=false;
            if(!loaded)continue;
            var live=world.getEntitiesByClass(LivingEntity.class,c.box(),e->villageTarget(e)&&e.isAlive());
            for(var e:live){if(c.victims.add(e.getUuid()))state.markDirty();if(!e.isOnFire())burning.remove(e.getUuid());}
            String key=c.dimension+":"+c.raidId;
            if(!live.isEmpty()||c.victims.isEmpty()){quiet.remove(key);continue;}
            int ticks=quiet.merge(key,20,Integer::sum);if(ticks<100)continue;
            c.rewarded=true;c.failed=false;RtsSounds.emit(world,c.center,RtsSounds.Cue.VICTORY);RaidAftermath.begin(world,c,raid);c.fire.clear();state.materials+=150;state.markDirty();quiet.remove(key);
            for (var owner : server.getPlayerManager().getPlayerList()) if(RtsEngine.authorized(owner)){owner.networkHandler.sendPacket(new TitleFadeS2CPacket(10,70,20));owner.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("VICTORY")));
                owner.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("Village defeated  |  +150 materials")));RtsNetwork.sync(owner);}
        }
    }
    public static void cancel(ServerWorld world,int raidId){var state=RtsState.get(world.getServer());for(var c:state.campaigns)if(c.raidId==raidId&&c.dimension.equals(RtsEngine.dimension(world)))c.stopped=true;state.markDirty();}
    public static void noteFire(ServerWorld world,BlockPos pos,int raidId){
        RtsProtection.noteFire(world,pos);
        if(raidId<0)return;var state=RtsState.get(world.getServer());for(var c:state.campaigns)if(c.raidId==raidId&&!c.stopped&&!c.rewarded&&c.dimension.equals(RtsEngine.dimension(world))&&c.fire.size()<16384){c.fire.add(pos.asLong());state.markDirty();}
    }
    public static void beginSpread(ServerWorld world,BlockPos pos){
        spreading.remove();for(var c:RtsState.get(world.getServer()).campaigns)if(!c.stopped&&c.dimension.equals(RtsEngine.dimension(world))&&c.fire.contains(pos.asLong())){spreading.set(c);break;}
    }
    public static void endSpread(){spreading.remove();}
    public static void spreadTo(ServerWorld world,BlockPos pos){var c=spreading.get();if(c!=null&&c.dimension.equals(RtsEngine.dimension(world)))noteFire(world,pos,c.raidId);}
}
