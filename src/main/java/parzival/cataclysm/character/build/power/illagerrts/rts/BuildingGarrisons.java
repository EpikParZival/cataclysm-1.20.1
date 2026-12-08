package parzival.cataclysm.character.build.power.illagerrts.rts;

import net.minecraft.entity.Entity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** A bounded replenishing garrison; only original template blocks keep a building operational. */
public final class BuildingGarrisons {
    private BuildingGarrisons(){}
    public static boolean intact(ServerWorld world,RtsState.Construction b){
        if(b.destroyed)return false;
        for(var block:b.template.blocks){BlockPos pos=b.origin.add(block.pos());
            if(!world.isChunkLoaded(pos))return true;
            var present=world.getBlockEntity(pos) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity crooked?crooked.original():world.getBlockState(pos);
            if(!block.state().isAir()&&present.isOf(block.state().getBlock()))return true;
        }
        return false;
    }
    public static void tick(ServerWorld world,RtsState state,RtsState.Construction b){
        if(!b.complete||b.destroyed)return;
        if(!intact(world,b)){b.destroyed=true;state.markDirty();return;}
        if(world.getTime()<b.nextGarrison)return;
        // Include survivors created before garrison IDs were persisted.
        for(Entity e:world.iterateEntities())if(e instanceof RaiderEntity mob&&RtsActors.role(mob,RtsActors.MILITARY)&&b.id.equals(RtsActors.group(mob))&&mob.isAlive())b.garrison.add(mob.getUuid());
        b.garrison.removeIf(id->world.getEntity(id)!=null&&!world.getEntity(id).isAlive());
        int cap=4+b.kind.ordinal()*2;
        if(b.garrison.size()<cap){int i=b.garrison.size();var mob=RtsActors.spawn(world,b.origin.add((i%3)*2,-1,-3-(i/3)*2),RtsActors.MILITARY,b.id);if(mob!=null){b.garrison.add(mob.getUuid());RtsSounds.emit(world,mob.getPos(),RtsSounds.Cue.MUSTER);}}
        b.nextGarrison=world.getTime()+600;state.markDirty();
    }
}
