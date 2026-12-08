package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.HashSet;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;

/** Protect structures and the exact settlement footprint, including merged regions. */
public final class RtsProtection {
    private static final ThreadLocal<ServerWorld> spreading = new ThreadLocal<>();
    private RtsProtection() {}

    public static boolean contains(ServerWorld world,BlockPos pos) {
        var state=RtsState.get(world.getServer());String dimension=RtsEngine.dimension(world);
        for(var building:state.buildings)if(building.dimension.equals(dimension)&&building.box().contains(pos.toCenterPos()))return true;
        for(var area:state.areas)if(area.dimension.equals(dimension))for(var region:area.footprint())
            if(pos.getX()>=region.min().getX()&&pos.getX()<=region.max().getX()
                    &&pos.getZ()>=region.min().getZ()&&pos.getZ()<=region.max().getZ())return true;
        return false;
    }
    public static boolean isRaidSource(Entity source) {
        if(source==null)return false;
        if(SeekHornRaid.isRaidTnt(source)||SeekHornRaid.isCommanded(source)||SeekHornRaid.isSpecialist(source))return true;
        if(source instanceof RaiderEntity mob)return mob.getRaid()!=null;
        if(source instanceof TntEntity tnt)return isRaidSource(tnt.getOwner());
        if(source instanceof ProjectileEntity projectile)return isRaidSource(projectile.getOwner());
        if(source instanceof VexEntity vex)return isRaidSource(vex.getOwner());
        return false;
    }
    public static boolean protects(Entity entity) {
        return entity!=null&&entity.getWorld() instanceof ServerWorld world&&contains(world,entity.getBlockPos());
    }
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target,source,amount)->
                !((isRaidSource(source.getSource())||isRaidSource(source.getAttacker()))&&protects(target)));
    }
    public static void noteFire(ServerWorld world,BlockPos pos) {
        var state=RtsState.get(world.getServer());
        if(state.raidFires.computeIfAbsent(RtsEngine.dimension(world),k->new HashSet<>()).add(pos.asLong()))state.markDirty();
    }
    public static void beginFireTick(ServerWorld world,BlockPos pos) {
        spreading.remove();
        var state=RtsState.get(world.getServer());String dimension=RtsEngine.dimension(world);
        var fires=state.raidFires.get(dimension);
        if(fires!=null&&fires.contains(pos.asLong())||state.campaigns.stream().anyMatch(c->c.dimension.equals(dimension)&&c.fire.contains(pos.asLong())))spreading.set(world);
    }
    public static void endFireTick(){spreading.remove();}
    public static boolean raidFireTick(ServerWorld world){return spreading.get()==world;}
    public static void changed(ServerWorld world,BlockPos pos,net.minecraft.block.BlockState block) {
        if(block.isOf(Blocks.FIRE)){if(raidFireTick(world))noteFire(world,pos);return;}
        var state=RtsState.get(world.getServer());var fires=state.raidFires.get(RtsEngine.dimension(world));
        if(fires!=null&&fires.remove(pos.asLong()))state.markDirty();
    }
}
