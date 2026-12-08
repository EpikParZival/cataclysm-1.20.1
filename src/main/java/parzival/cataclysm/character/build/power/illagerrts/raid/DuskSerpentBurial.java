package parzival.cataclysm.character.build.power.illagerrts.raid;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A short physical grab. Vanilla checks the victim's eye against the real floor for suffocation. */
public final class DuskSerpentBurial {
    private static final int LOWER_TICKS = 8, RELEASE_TICK = 40;
    private static final double EYE_DEPTH = .32;
    private static final String RETURN = "cataclysm_serpent_return/";
    // Entity identities do not survive a dimension transfer or respawn.
    private static final Map<LivingEntity, Hold> HELD = new HashMap<>();

    private static final class Hold {
        final ServerWorld world;
        final EvokerEntity owner;
        final Vec3d entry;
        final BlockPos floor;
        final double buriedEyeY;
        final String marker;
        Vec3d last;
        int age;

        Hold(ServerWorld world, EvokerEntity owner, Vec3d entry, BlockPos floor, double buriedEyeY, String marker) {
            this.world = world; this.owner = owner; this.entry = entry;
            this.floor = floor; this.buriedEyeY = buriedEyeY; this.marker = marker; this.last = entry;
        }
    }

    private DuskSerpentBurial() {}
    public static boolean active(LivingEntity victim) { return HELD.containsKey(victim); }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            if (HELD.isEmpty()) return;
            for (var entry : new ArrayList<>(HELD.entrySet()))
                if (entry.getValue().world == w) tick(entry.getKey(),entry.getValue());
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,w) -> {
            if (entity instanceof EvokerEntity e) releaseOwner(w,e.getUuid());
            // If an unload serialized a mob first, its saved marker is consumed on load.
            if (entity instanceof LivingEntity victim) end(victim,true);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((victim,source) -> {
            end(victim,false);
            if (victim instanceof EvokerEntity e && e.getWorld() instanceof ServerWorld w) releaseOwner(w,e.getUuid());
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player,oldWorld,newWorld) -> {
            end(player,false);
            for (String tag : List.copyOf(player.getCommandTags()))
                if (tag.startsWith(RETURN+oldWorld.getRegistryKey().getValue()+"/")) player.removeScoreboardTag(tag);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> end(handler.player,true));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (var v : List.copyOf(HELD.keySet())) if (v.getWorld().getServer()==server) end(v,true);
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity,w) -> {
            if (entity instanceof LivingEntity v && !(v instanceof ServerPlayerEntity)) recover(w,v);
        });
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> recover(handler.player.getServerWorld(),handler.player));
    }

    public static boolean begin(ServerWorld w, EvokerEntity owner, LivingEntity victim) {
        if (owner.getWorld()!=w || victim.getWorld()!=w || active(victim) || !canHold(owner,victim)
                || victim.hasVehicle() || victim.hasPassengers() || victim.getHeight()>3 || victim.noClip) return false;
        Vec3d entry = victim.getPos();
        var hit = DuskSerpentTerrain.floorBelow(w,victim,entry,1.3);
        if (hit == null || !clear(w,victim,entry)) return false;
        // A village path, carpet or stair can cover the real soil. Find a suffocating
        // backing block in this column, but never reach through a gap under a roof.
        Vec3d eye = null;
        for (int step=0;step<7;step++) {
            Vec3d candidate=new Vec3d(entry.x,hit.getPos().y-EYE_DEPTH-step*.25,entry.z);
            BlockPos pos=BlockPos.ofFloored(candidate);
            if (candidate.y - (victim.getEyeY()-entry.y)<=w.getBottomY()
                    || w.getBlockState(pos).getCollisionShape(w,pos).isEmpty()) break;
            if (solidAtEye(w,pos,candidate)) { eye=candidate; break; }
        }
        if (eye==null) return false;
        // The entity and its way out serialize together, including during an autosave or crash.
        String marker = RETURN+w.getRegistryKey().getValue()+"/"+entry.x+"/"+entry.y+"/"+entry.z;
        if (!victim.addCommandTag(marker)) return false;
        HELD.put(victim,new Hold(w,owner,entry,BlockPos.ofFloored(eye),eye.y,marker));
        return true;
    }

    private static boolean canHold(EvokerEntity caster, LivingEntity victim) {
        return !caster.isRemoved() && !victim.isRemoved() && Duskbinder.isCaptain(caster)
                && (!Duskbinder.wardTotemEnabled(caster) || Duskbinder.wardShattered(caster))
                && RaidCaptains.canAttack(caster,victim) && caster.squaredDistanceTo(victim)<=32*32;
    }

    public static void releaseOwner(ServerWorld w, UUID owner) {
        if (HELD.isEmpty()) return;
        for (var entry : new ArrayList<>(HELD.entrySet()))
            if (entry.getValue().world==w && entry.getValue().owner.getUuid().equals(owner)) end(entry.getKey(),false);
    }

    private static void tick(LivingEntity v, Hold h) {
        if (v.getWorld()!=h.world || v.hasVehicle() || v.noClip || !canHold(h.owner,v) || ++h.age>=RELEASE_TICK
                || !h.world.isChunkLoaded(h.floor) || !solidAtEye(h.world,h.floor,new Vec3d(h.entry.x,h.buriedEyeY,h.entry.z))) {
            end(v,false); return;
        }
        // A pearl, command or other genuine displacement breaks the grab.
        if (v.squaredDistanceTo(h.last)>1.5*1.5) { end(v,false); return; }
        double t = Math.min(1,h.age/(double)LOWER_TICKS);
        t *= t * (3-2*t);
        double feet = h.buriedEyeY-(v.getEyeY()-v.getY());
        Vec3d next = new Vec3d(h.entry.x, h.entry.y+(feet-h.entry.y)*t,h.entry.z);
        if (next.y<=h.world.getBottomY()) { end(v,false); return; }
        if (v instanceof MobEntity mob) mob.getNavigation().stop();
        if (v.squaredDistanceTo(next)>.0004) place(v,next,false);
        v.setVelocity(Vec3d.ZERO); v.fallDistance=0;
        h.last=next;
    }

    private static boolean solidAtEye(ServerWorld w, BlockPos floor, Vec3d eye) {
        var state = w.getBlockState(floor);
        if (!state.shouldSuffocate(w,floor) || !state.getFluidState().isEmpty()) return false;
        double x=eye.x-floor.getX(), y=eye.y-floor.getY(), z=eye.z-floor.getZ();
        return state.getCollisionShape(w,floor).getBoundingBoxes().stream().anyMatch(b -> b.contains(x,y,z));
    }

    /** Never bring a teleported player back from another location or another world. */
    private static void end(LivingEntity v, boolean saving) {
        Hold h = HELD.remove(v);
        if (h == null) return;
        // An unload can run after removal but before the chunk is written. Keep the saved
        // marker in that case; recovery on the next load is independent of unload order.
        if (v.isRemoved() && saving) return;
        if (v.getWorld()==h.world && v.isAlive() && (v.squaredDistanceTo(h.last)<=2.25
                || v.squaredDistanceTo(h.entry)<=16 && v.isInsideWall())) {
            if (!restore(h.world,v,h.entry,saving)) return;
        }
        v.removeScoreboardTag(h.marker);
    }

    private static void recover(ServerWorld w, LivingEntity v) {
        if (active(v)) return;
        for (String tag : List.copyOf(v.getCommandTags())) if (tag.startsWith(RETURN)) {
            String prefix=RETURN+w.getRegistryKey().getValue()+"/";
            if (tag.startsWith(prefix)) {
                String[] xyz=tag.substring(prefix.length()).split("/");
                if (xyz.length==3) try {
                    Vec3d entry=new Vec3d(Double.parseDouble(xyz[0]),Double.parseDouble(xyz[1]),Double.parseDouble(xyz[2]));
                    if (v.squaredDistanceTo(entry)<=36) restore(w,v,entry,false);
                } catch (NumberFormatException ignored) {}
            }
            v.removeScoreboardTag(tag);
        }
    }

    private static boolean restore(ServerWorld w, LivingEntity v, Vec3d entry, boolean saving) {
        Vec3d to=exit(w,v,entry);
        if (to==null) return false;
        place(v,to,saving); v.setVelocity(Vec3d.ZERO); v.fallDistance=0;
        return true;
    }

    private static void place(LivingEntity v, Vec3d p, boolean saving) {
        if (!saving && v instanceof ServerPlayerEntity player && player.networkHandler!=null && !player.isDisconnected())
            player.networkHandler.requestTeleport(p.x,p.y,p.z,v.getYaw(),v.getPitch());
        else v.refreshPositionAndAngles(p.x,p.y,p.z,v.getYaw(),v.getPitch());
    }

    @Nullable private static Vec3d exit(ServerWorld w, LivingEntity v, Vec3d entry) {
        if (clear(w,v,entry)) return entry;
        // Construction during the grab can fill the original exit.
        for (int r=0;r<=3;r++) for (int y=0;y<=4;y++) for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz++) {
            if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            Vec3d p=entry.add(dx,y,dz);
            if (clear(w,v,p) && DuskSerpentTerrain.floorBelow(w,v,p,1.1)!=null) return p;
        }
        // Last resort for an entirely filled room: the first clear space higher in the same loaded column.
        for (double y=entry.y+1;y<=w.getTopY()+1;y++) {
            Vec3d p=new Vec3d(entry.x,y,entry.z);
            if (clear(w,v,p)) return p;
        }
        return null;
    }

    private static boolean clear(ServerWorld w, LivingEntity v, Vec3d p) {
        Box box=v.getBoundingBox().offset(p.subtract(v.getPos())).contract(.001);
        BlockPos at=BlockPos.ofFloored(p);
        if (box.minY<w.getBottomY() || !w.getWorldBorder().contains(box)
                || !w.isRegionLoaded(BlockPos.ofFloored(box.minX,box.minY,box.minZ),BlockPos.ofFloored(box.maxX,box.maxY,box.maxZ))) return false;
        var state=w.getBlockState(at);
        return state.getFluidState().isEmpty() && !state.isOf(Blocks.FIRE) && !state.isOf(Blocks.SOUL_FIRE)
                && !w.getBlockCollisions(v,box).iterator().hasNext();
    }
}
