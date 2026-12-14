package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;

public final class RtsEngine {
    private RtsEngine() {}
    public static void register() {
        RtsSounds.register();
        RtsConfig.load(); RtsNetwork.register(); RtsVillageRewards.register(); RtsProtection.register(); RtsActors.register(); RtsCommand.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> RtsDefaults.ensure(server.getOverworld(),RtsState.get(server)));
        ServerTickEvents.END_SERVER_TICK.register(RtsEngine::tick);
    }
    public static String dimension(ServerWorld world) { return world.getRegistryKey().getValue().toString(); }
    public static ServerWorld world(MinecraftServer server,String id) { return server.getWorld(RegistryKey.of(RegistryKeys.WORLD,new Identifier(id))); }
    public static boolean authorized(ServerPlayerEntity player) { return RavagerRiding.isOwnerWithBook(player); }
    public static void message(ServerPlayerEntity player,String text) { player.sendMessage(Text.literal(text),true); RtsNetwork.sync(player); }
    public static void notifyOwner(MinecraftServer server,String text) {
        for (var player : server.getPlayerManager().getPlayerList()) if (authorized(player)) message(player,text);
    }

    public static boolean build(ServerPlayerEntity player,BuildingKind kind,BlockPos origin) {
        if(!authorized(player)) return false;
        ServerWorld world=player.getServerWorld(); RtsState state=RtsState.get(player.getServer());
        RtsTemplate template=state.templates.get(kind);
        if(template==null) { message(player,"Import a schematic first."); return false; }
        if(state.materials<kind.cost) { message(player,"Insufficient materials."); return false; }
        if(state.buildings.size()>=32||state.buildings.stream().filter(b->!b.complete).count()>=4) { message(player,"Construction limit reached."); return false; }
        if(player.squaredDistanceTo(origin.toCenterPos())>64*64||origin.getY()<world.getBottomY()
                ||origin.getY()+template.height>=world.getTopY()
                ||!world.getBlockState(origin.down()).isSideSolidFullSquare(world,origin.down(),Direction.UP)) {
            message(player,"Choose solid ground within 64 blocks."); return false;
        }
        Box box=new Box(origin,origin.add(template.width,template.height,template.length));
        if(state.buildings.stream().anyMatch(b->b.dimension.equals(dimension(world))&&b.box().intersects(box))) {
            message(player,"This location overlaps another building."); return false;
        }
        for(var e:template.blocks) {
            BlockPos p=origin.add(e.pos());
            if(!world.isChunkLoaded(p)||!world.getWorldBorder().contains(p)
                    ||(!world.getBlockState(p).isReplaceable()&&!world.getBlockState(p).equals(e.state()))) {
                message(player,"Building site is obstructed or not loaded."); return false;
            }
        }
        var job=new RtsState.Construction(); job.dimension=dimension(world); job.kind=kind; job.origin=origin; job.template=template;
        state.materials-=kind.cost; state.buildings.add(job); state.markDirty();
        RtsBuilders.recruit(world,state,job);
        RtsSounds.emit(world,origin,RtsSounds.Cue.BUILD_ORDER);
        message(player,"Construction started: "+kind.title+"."); return true;
    }

    public static boolean selectArea(ServerPlayerEntity player,BlockPos first,BlockPos second) {
        return selectArea(player, first, second, false);
    }

    public static boolean selectArea(ServerPlayerEntity player, BlockPos first, BlockPos second, boolean defense) {
        if(!authorized(player)) return false;
        var state=RtsState.get(player.getServer()); var world=player.getServerWorld();
        BlockPos min=new BlockPos(Math.min(first.getX(),second.getX()),Math.min(first.getY(),second.getY()),Math.min(first.getZ(),second.getZ()));
        BlockPos max=new BlockPos(Math.max(first.getX(),second.getX()),Math.max(first.getY(),second.getY()),Math.max(first.getZ(),second.getZ()));
        var area=new RtsState.Settlement(); area.dimension=dimension(world); area.min=min; area.max=max; area.defense=defense;
        if(area.size()<16||max.getX()-min.getX()>127||max.getZ()-min.getZ()>127||max.getY()-min.getY()>16
                ||player.squaredDistanceTo(first.toCenterPos())>128*128||player.squaredDistanceTo(second.toCenterPos())>128*128
                ||!world.getWorldBorder().contains(min)||!world.getWorldBorder().contains(max)) {
            message(player,"Select 16 to 16,384 ground blocks, within 128 blocks, with no more than 16 blocks of height difference."); return false;
        }
        List<RtsState.Settlement> merged=new ArrayList<>();boolean changed;
        do {changed=false;for(var existing:state.areas)if(!merged.contains(existing)&&area.overlaps(existing)){
            area.merge(existing);merged.add(existing);changed=true;
        }}while(changed);
        if (merged.isEmpty() && state.areas.stream().filter(a -> a.defense == defense).count() >= 8) {
            message(player, (defense ? "Defense area" : "Settlement") + " limit reached. Overlap an existing area to expand it.");
            return false;
        }
        if(!merged.isEmpty()){area.id=merged.get(0).id;area.mergedIds.remove(area.id);}
        state.areas.removeAll(merged);state.areas.add(area);state.markDirty();
        RtsSounds.emit(world,player.getPos(),RtsSounds.Cue.CLAIM);
        if (defense) {
            message(player, merged.isEmpty() ? "Defense area created. Sentries will arrive shortly." : "Overlapping defense areas merged.");
        } else {
            message(player, merged.isEmpty() ? "Settlement area created. Citizens and guards will arrive shortly." : "Overlapping areas merged into one settlement.");
        }
        return true;
    }

    public static void removeArea(ServerPlayerEntity player,String id) {
        if(!authorized(player)) return; var state=RtsState.get(player.getServer());
        var area=state.areas.stream().filter(a->a.id.equals(id)).findFirst().orElse(null); if(area==null) return;
        ServerWorld world=world(player.getServer(),area.dimension);
        if(world!=null) {List<Entity> remove=new ArrayList<>();for(Entity e:world.iterateEntities())if(area.matches(RtsActors.group(e)))remove.add(e);remove.forEach(Entity::discard);}
        state.areas.remove(area); state.markDirty(); message(player,area.defense ? "Defense area removed." : "Settlement area removed.");
    }
    public static void cancelBuild(ServerPlayerEntity player,String id) {
        if(!authorized(player)) return; var state=RtsState.get(player.getServer());
        var job=state.buildings.stream().filter(b->b.id.equals(id)&&!b.complete).findFirst().orElse(null); if(job==null)return;
        ServerWorld world=world(player.getServer(),job.dimension);
        if(world!=null) {List<Entity> remove=new ArrayList<>();for(Entity e:world.iterateEntities())if(RtsActors.belongs(e,id)&&RtsActors.role(e,RtsActors.BUILDER))remove.add(e);remove.forEach(Entity::discard);}
        int refund=(int)((long)job.kind.cost*(job.template.blocks.size()-job.cursor)/job.template.blocks.size());
        RtsBuilders.retireScaffolding(state,job);
        state.materials+=refund; state.buildings.remove(job); state.markDirty(); message(player,"Construction cancelled. Refunded "+refund+" materials.");
    }

    private static void tick(MinecraftServer server) {
        var state=RtsState.get(server);
        RtsBuilders.cleanScaffolding(server,state);
        for(var job:new ArrayList<>(state.buildings)) if(!job.complete) {
            ServerWorld world=world(server,job.dimension); if(world!=null) tickConstruction(world,state,job);
        }
        if(server.getTicks()%20!=0)return;
        advancePopulation(state,20);
        advanceMaterials(state,20);
        RtsActors.tickSettlements(server,state); RtsVillageRewards.tick(server,state);
        for(var job:state.buildings) if(job.complete) {
            ServerWorld world=world(server,job.dimension); if(world!=null&&world.isChunkLoaded(job.origin)){BuildingGarrisons.tick(world,state,job);if(!job.destroyed)applyEffects(world,job);}
        }
        RtsNetwork.syncWearers(server);
    }
    /** Only eligible online server ticks accrue income; no offline catch-up. */
    public static void advanceMaterials(RtsState state, long elapsedTicks) {
        var config = RtsConfig.INSTANCE;
        if (elapsedTicks <= 0 || state.population() < config.passiveMaterialsPopulation) return;
        long elapsed = Math.min(elapsedTicks, Long.MAX_VALUE - state.materialsTicks) + state.materialsTicks;
        long gained = Math.min(elapsed / config.passiveMaterialsTicks, (long)Integer.MAX_VALUE - state.materials);
        state.materials += (int)gained;
        state.materialsTicks = (int)(elapsed % config.passiveMaterialsTicks);
        state.markDirty();
    }
    public static void advancePopulation(RtsState state,long elapsedTicks) {
        if(elapsedTicks<=0||state.areas.stream().noneMatch(a -> !a.defense)&&state.buildings.stream().noneMatch(b->b.complete)
                ||state.passivePopulation>=RtsConfig.INSTANCE.maxPassivePopulation)return;
        long elapsed=state.growthTicks+elapsedTicks;
        long gained=Math.min(elapsed/RtsConfig.INSTANCE.populationGrowthTicks,
                RtsConfig.INSTANCE.maxPassivePopulation-state.passivePopulation);
        state.passivePopulation+=(int)gained;
        state.growthTicks=(int)(elapsed%RtsConfig.INSTANCE.populationGrowthTicks);
        state.markDirty();
    }
    public static int buildSpeed(RtsState state,RtsState.Construction job) {
        if(job.kind==BuildingKind.CAMP) return 1;
        int radius=RtsConfig.INSTANCE.effectRadius;
        return state.buildings.stream().anyMatch(c->c.complete&&!c.destroyed&&c.kind==BuildingKind.CAMP&&c.dimension.equals(job.dimension)
                &&c.box().getCenter().squaredDistanceTo(job.box().getCenter())<=radius*radius)?2:1;
    }
    public static void tickConstruction(ServerWorld world,RtsState state,RtsState.Construction job) {
        if(job.complete||!world.isChunkLoaded(job.origin))return;
        if(!job.scaffolding.isEmpty())RtsBuilders.retireScaffolding(state,job);
        if(job.cursor<job.template.blocks.size()&&(job.workersIssued==0||world.getTime()%20==0))RtsBuilders.recruit(world,state,job);
        var builders=world.getEntitiesByClass(RaiderEntity.class,job.box().expand(32),e->RtsActors.belongs(e,job.id)&&RtsActors.role(e,RtsActors.BUILDER)&&e.isAlive());
        Set<UUID> present=new HashSet<>();for(var builder:builders)present.add(builder.getUuid());
        job.assignments.values().removeIf(id->!present.contains(id));
        if(builders.isEmpty()){job.blocked=true;return;}
        if(job.workTicks<job.kind.ticks()){job.workTicks=Math.min(job.kind.ticks(),job.workTicks+buildSpeed(state,job));state.markDirty();}
        if(job.workTicks>=job.kind.ticks()&&job.cursor>=job.template.blocks.size()) {
            job.complete=true;job.assignments.clear();
            RtsSounds.emit(world,job.origin,RtsSounds.Cue.BUILD_COMPLETE);
            RtsBuilders.retireScaffolding(state,job);state.markDirty();
            int count=job.kind==BuildingKind.CAMP?3:job.kind==BuildingKind.OUTPOST?4:6;
            for(int i=0;i<count;i++){var guard=RtsActors.spawn(world,job.origin.add(i*2,-1,-2),RtsActors.MILITARY,job.id);if(guard!=null)job.garrison.add(guard.getUuid());}
            job.nextGarrison=world.getTime()+600;
            notifyOwner(world.getServer(),"Construction complete: "+job.kind.title+".");
        }
    }
    public static void applyEffects(ServerWorld world,RtsState.Construction building) {
        if(building.destroyed)return;
        double r=RtsConfig.INSTANCE.effectRadius; var center=building.box().getCenter();
        for(LivingEntity entity:world.getEntitiesByClass(LivingEntity.class,new Box(center,center).expand(r),e->e.isAlive()
                &&e.squaredDistanceTo(center)<=r*r&&(e instanceof IllagerEntity
                ||e instanceof ServerPlayerEntity p&&SeekHornRaid.isProtected(p)))) {
            if(building.kind==BuildingKind.CAMP) entity.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE,60,0,true,false,true));
            else {
                entity.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH,60,0,true,false,true));
                if(building.kind==BuildingKind.BIG_OUTPOST) entity.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION,60,0,true,false,true));
            }
        }
    }
}
