package parzival.cataclysm.character.build.power.illagerrts.ability;

import java.util.ArrayDeque;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection;
import parzival.cataclysm.combat.kinetic.CrookedBlock;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;
import parzival.cataclysm.combat.kinetic.Kinetics;

/** A spreading pressure wave depresses the floor and tilts exposed walls and roofs. */
public final class RavagerRoarImpact {
    public static final Identifier SNAPSHOT=Cataclysm.id("ravager_roar_terrain");
    private static final int DURATION=14, WORLD_BUDGET=192, SLICE=16;
    private static final class Work{
        final Map<UUID,Wave> sources=new HashMap<>();
        final ArrayDeque<Wave> queue=new ArrayDeque<>();
        final Map<ChunkPos,Long2ObjectOpenHashMap<CrookedBlockEntity>> changed=new HashMap<>();
    }
    private static final Map<ServerWorld,Work> active=new WeakHashMap<>();
    // A fully loaded fringe chunk can receive edits before it starts invoking block-entity tickers.
    private static final class RecoveryChunk{
        final ChunkPos chunk;int minY=Integer.MAX_VALUE,maxY=Integer.MIN_VALUE;
        final it.unimi.dsi.fastutil.longs.LongOpenHashSet cells=new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        RecoveryChunk(ChunkPos chunk){this.chunk=chunk;}
        void add(BlockPos pos){minY=Math.min(minY,pos.getY());maxY=Math.max(maxY,pos.getY());cells.add(pos.asLong());}
    }
    private static final Map<ServerWorld,java.util.TreeMap<Long,Map<ChunkPos,RecoveryChunk>>> restores=new WeakHashMap<>();
    private static final class Wave {
        final RavagerEntity mount;
        final Vec3d origin, voice;
        final double radius,centerDistance;
        final int centerX,centerZ;
        final boolean empowered;
        final long born;
        final int[] cells,ends=new int[DURATION+1];
        final java.util.ArrayList<CrookedBlockEntity> marked=new java.util.ArrayList<>();
        // Columns discover real surfaces only. Their 3D arrival time can be later than that of the floor.
        final LongArrayFIFOQueue[] structures = new LongArrayFIFOQueue[DURATION + 1];
        int cursor, pendingSurfaces;
        void enqueue(BlockPos pos, double distance){
            int stage=MathHelper.clamp((int)Math.ceil(DURATION*distance/radius),1,DURATION);
            if(structures[stage]==null)structures[stage]=new LongArrayFIFOQueue();
            structures[stage].enqueue(pos.asLong());
            pendingSurfaces++;
        }
        Wave(RavagerEntity mount,double radius,boolean empowered){
            this.mount=mount;origin=mount.getPos();voice=origin.add(0,1.35,0);this.radius=radius;this.empowered=empowered;
            centerX=MathHelper.floor(origin.x);centerZ=MathHelper.floor(origin.z);
            centerDistance=Math.hypot(centerX+.5-origin.x,centerZ+.5-origin.z);
            born=mount.getWorld().getTime();
            // Bucket-sort the tiny fixed square once. No probing the world, sorting floats, or per-block tasks.
            int reach=(int)Math.ceil(radius)+1,side=reach*2+1;
            var stages=new byte[side*side];int n=0,total=0;
            for(int dz=-reach;dz<=reach;dz++)for(int dx=-reach;dx<=reach;dx++,n++){
                double d=Math.hypot(centerX+dx+.5-origin.x,centerZ+dz+.5-origin.z);
                if(d>radius || dx==0&&dz==0)continue;
                int age=MathHelper.clamp((int)Math.ceil(DURATION*d/radius),1,DURATION);
                stages[n]=(byte)age;ends[age]++;total++;
            }
            int[] write=new int[DURATION+1];
            for(int t=1;t<=DURATION;t++){write[t]=ends[t-1];ends[t]+=ends[t-1];}
            cells=new int[total];n=0;
            for(int dz=-reach;dz<=reach;dz++)for(int dx=-reach;dx<=reach;dx++,n++){
                int t=stages[n];if(t>0)cells[write[t]++]=(dx<<16)|(dz&0xffff);
            }
        }
    }
    private RavagerRoarImpact(){}
    public static void register(){
        ServerTickEvents.END_WORLD_TICK.register(RavagerRoarImpact::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{active.clear();restores.clear();});
    }
    private static boolean enabled(ServerWorld w){
        return Kinetics.config().terrain && w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
    }
    public static void start(RavagerEntity mount,double radius,boolean empowered){
        if(!(mount.getWorld() instanceof ServerWorld w)||!enabled(w)||!mount.isAlive()||RaidAftermath.active(mount)
                || !Double.isFinite(radius)||radius<1||radius>16)return;
        var work=active.computeIfAbsent(w,k->new Work());
        if(work.sources.containsKey(mount.getUuid()))return;
        var wave=new Wave(mount,radius,empowered);
        work.sources.put(mount.getUuid(),wave);work.queue.addLast(wave);
        visitColumn(w,work,wave,wave.centerX,wave.centerZ);
    }
    private static void tick(ServerWorld w){
        restoreDue(w);
        var work=active.get(w);if(work==null)return;
        if(!enabled(w)){for(var wave:work.queue)finish(w,work,wave);flush(w,work);active.remove(w);return;}
        int budget=WORLD_BUDGET,idle=0;
        while(budget>0 && !work.queue.isEmpty() && idle<work.queue.size()){
            var wave=work.queue.removeFirst();
            if(wave.mount.isRemoved()||!wave.mount.isAlive()||RaidAftermath.active(wave.mount)){
                finish(w,work,wave);work.sources.remove(wave.mount.getUuid());idle=0;continue;
            }
            int age=(int)MathHelper.clamp(w.getTime()-wave.born,0,DURATION);
            int next=Math.min(wave.ends[age],wave.cursor+Math.min(SLICE,budget));
            int amount=next-wave.cursor;
            while(wave.cursor<next){int cell=wave.cells[wave.cursor++];visitColumn(w,work,wave,wave.centerX+(cell>>16),wave.centerZ+(short)cell);}
            int limit=Math.min(SLICE,budget);
            for(int stage=1;stage<=age && amount<limit && wave.pendingSurfaces>0;stage++){
                var surfaces=wave.structures[stage];
                while(surfaces!=null && !surfaces.isEmpty() && amount<limit){
                    tiltSurface(w,work,wave,BlockPos.fromLong(surfaces.dequeueLong()));
                    amount++;
                    wave.pendingSurfaces--;
                }
            }
            budget-=amount;idle=amount==0?idle+1:0;
            if(wave.cursor==wave.cells.length && wave.pendingSurfaces==0){finish(w,work,wave);work.sources.remove(wave.mount.getUuid());}
            else work.queue.addLast(wave); // Under load, defer the remainder. Never omit cells to meet budget.
        }
        flush(w,work);
        if(work.queue.isEmpty())active.remove(w);
    }
    private static void visitColumn(ServerWorld w, Work work, Wave wave, int x, int z){
        var at=new BlockPos.Mutable(x,0,z);
        if(!w.isChunkLoaded(at))return;
        // A ray to this column can cross either of the other corners when travelling diagonally.
        // Never generate or load terrain to find a surface.
        if(!w.isChunkLoaded(x>>4,wave.centerZ>>4) || !w.isChunkLoaded(wave.centerX>>4,z>>4))return;
        dent(w,work,wave,x,z);
        double dx=x+.5-wave.voice.x,dz=z+.5-wave.voice.z;
        double height=Math.sqrt(Math.max(0,wave.radius*wave.radius-dx*dx-dz*dz));
        int bottom=Math.max(w.getBottomY(),MathHelper.ceil(wave.voice.y-height-.5));
        int top=Math.min(w.getTopY()-1,MathHelper.floor(wave.voice.y+height-.5));
        var neighbor=new BlockPos.Mutable();
        for(int y=bottom;y<=top;y++){
            at.set(x,y,z);
            var state=w.getBlockState(at);
            if(state.isAir() || !state.getFluidState().isEmpty())continue;
            double dy=y+.5-wave.voice.y;
            // Do not turn underground strata or the top of a level field into structural tiles.
            if(!(dx!=0 && openFace(w,at,neighbor,dx>0?Direction.WEST:Direction.EAST))
                    && !(dz!=0 && openFace(w,at,neighbor,dz>0?Direction.NORTH:Direction.SOUTH))
                    && !(dy>0 && openFace(w,at,neighbor,Direction.DOWN))
                    && !(dy<0 && y>=wave.origin.y && openFace(w,at,neighbor,Direction.UP)))continue;
            if(CrookedBlock.canTiltFromRoar(w,at,state))
                wave.enqueue(at,Math.sqrt(dx*dx+dy*dy+dz*dz));
        }
    }

    private static boolean openFace(ServerWorld w, BlockPos at, BlockPos.Mutable neighbor, Direction face){
        neighbor.set(at).move(face);
        if(!w.isChunkLoaded(neighbor))return false;
        var state=w.getBlockState(neighbor);
        if(state.isAir())return true;
        if(!state.getFluidState().isEmpty())return false;
        if(state.getBlock() instanceof CrookedBlock && w.getBlockEntity(neighbor) instanceof CrookedBlockEntity other)
            state=other.original();
        return !state.isFullCube(w,neighbor);
    }

    private static Direction struckFace(ServerWorld w, Wave wave, BlockPos at, Vec3d target){
        var hit=w.raycast(new RaycastContext(wave.voice,target,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,wave.mount));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(at)
                && (hit.getSide()!=Direction.UP || at.getY()>=wave.origin.y) ? hit.getSide() : null;
    }

    private static void tiltSurface(ServerWorld w, Work work, Wave wave, BlockPos at){
        if(!w.isChunkLoaded(at) || !w.getWorldBorder().contains(at) || RtsProtection.contains(w,at))return;
        var state=w.getBlockState(at);
        if(!CrookedBlock.canTiltFromRoar(w,at,state))return;
        BlockState original=state.getBlock() instanceof CrookedBlock && w.getBlockEntity(at) instanceof CrookedBlockEntity old
                ? old.original():state;
        if(original.getBlock() instanceof FallingBlock && !w.getBlockState(at.down()).isSideSolidFullSquare(w,at.down(),Direction.UP))return;
        var center=at.toCenterPos();
        Direction face=struckFace(w,wave,at,center);
        if(face==null && !original.isFullCube(w,at)){
            // The center may be air on a stair or a slab. Aim inside its real collision cuboids.
            for(var box:original.getCollisionShape(w,at).getBoundingBoxes()){
                face=struckFace(w,wave,at,box.getCenter().add(at.getX(),at.getY(),at.getZ()));
                if(face!=null)break;
            }
        }
        if(face==null)return;
        long noise=tiltNoise(w,at);
        double direction=(noise&65535)*(2*Math.PI/65536);
        double proximity=MathHelper.clamp(1-center.distanceTo(wave.voice)/wave.radius,0,1);
        // Keep each component within the signed byte used by the chunk snapshot (1/12 degree).
        double degrees=(2+8.5*proximity)*(.86+.14*((noise>>>16)&65535)/65535.0);
        float pitch=(float)(degrees*Math.cos(direction)),roll=(float)(degrees*Math.sin(direction));
        // Push along the struck face normal: into a wall, up under a roof, or down onto a roof.
        double depth=.055+.47*proximity*proximity;
        Vec3d push=Vec3d.of(face.getOpposite().getVector()).multiply(depth);
        var dent=CrookedBlock.tiltFromRoar(w,at,push,pitch,roll,fallbackExpiry(w,wave));
        if(dent!=null){wave.marked.add(dent);queueSnapshot(work,dent);}
    }

    private static long tiltNoise(ServerWorld w, BlockPos pos){
        long noise=w.getSeed()^pos.asLong();
        noise=(noise^(noise>>>30))*0xbf58476d1ce4e5b9L;
        noise=(noise^(noise>>>27))*0x94d049bb133111ebL;
        return noise^(noise>>>31);
    }

    private static long fallbackExpiry(ServerWorld w, Wave wave){
        return w.getTime()+DURATION+(wave.empowered?200:120)+CrookedBlockEntity.ROAR_RISE_TICKS;
    }

    private static void dent(ServerWorld w,Work work,Wave wave,int cellX,int cellZ){
        double x=cellX+.5,z=cellZ+.5;
        var at=new BlockPos.Mutable(cellX,MathHelper.floor(wave.origin.y+2.35),cellZ);
        if(!w.isChunkLoaded(at))return;
        int bottom=MathHelper.floor(wave.origin.y-2.65);
        for(;at.getY()>=bottom;at.move(Direction.DOWN)){
            var s=w.getBlockState(at);
            if(!s.getFluidState().isEmpty())return;
            if(s.isAir() || s.getCollisionShape(w,at).isEmpty() && !(s.getBlock() instanceof CrookedBlock))continue;
            // A low overhang is not the ground. Keep looking for a floor the roar can reach beneath it.
            if(at.getY()>=MathHelper.floor(wave.origin.y) && (w.getBlockState(at.down()).isAir()
                    || at.getY()+1-wave.origin.y>2.25 || w.getBlockEntity(at) instanceof CrookedBlockEntity old && old.isRoarStructure()))continue;
            break;
        }
        double top=at.getY()+1;
        if(at.getY()<bottom||Math.abs(top-wave.origin.y)>2.25 || !w.getWorldBorder().contains(at)||RtsProtection.contains(w,at)
                || !w.getBlockState(at.up()).isAir())return;
        var state=w.getBlockState(at);
        if(state.getBlock() instanceof CrookedBlock){
            if(!(w.getBlockEntity(at) instanceof CrookedBlockEntity existing)||!existing.isRoarDent()||existing.isRoarStructure())return;
            state=existing.original();
        }else if(!CrookedBlock.crookable(w,at))return;
        // A low wall can have air above and solid support below, just like a step. If the
        // wave strikes its vertical face, leave it to the structural pass instead of sinking it.
        if(at.getY()>=MathHelper.floor(wave.origin.y)){
            Direction face=struckFace(w,wave,at,at.toCenterPos());
            if(face!=null && face.getAxis().isHorizontal())return;
        }
        if(state.getBlock() instanceof FallingBlock && !w.getBlockState(at.down()).isSideSolidFullSquare(w,at.down(),Direction.UP))return;
        if(w.raycast(new RaycastContext(wave.voice,new Vec3d(x,top+.14,z),RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,wave.mount)).getType()!=HitResult.Type.MISS)return;
        double distance=Math.hypot(x-wave.origin.x,z-wave.origin.z);
        double fraction=MathHelper.clamp((distance-wave.centerDistance)/(wave.radius-wave.centerDistance),0,1);
        double maximum=1,edge=wave.empowered?.035:.018;
        double depth=edge+(maximum-edge)*Math.pow(1-fraction,1.55);
        // Save a bounded expiry immediately. Finalise the shared hold only when the last queued cell arrives.
        long fallback=fallbackExpiry(w,wave);
        // A per-cell SplitMix64 finalizer avoids striping, checkerboards and per-frame randomness.
        long noise=tiltNoise(w,at);
        double theta=(noise&65535)*(2*Math.PI/65536);
        double slope=Math.tan(Math.toRadians(5+4*((noise>>>16)&65535)/65535.0));
        double sx=Math.cos(theta),sz=Math.sin(theta);
        // Keep every corner between the real support and the undisturbed surface, even at full depth.
        slope=Math.min(slope,Math.max(0,2*Math.min(depth,1-depth)-.002)/(Math.abs(sx)+Math.abs(sz)));
        float roll=(float)Math.toDegrees(Math.atan(sx*slope)),pitch=(float)-Math.toDegrees(Math.atan(sz*slope));
        var dent=CrookedBlock.sinkFromRoar(w,at.toImmutable(),depth,pitch,roll,fallback);
        if(dent!=null){
            wave.marked.add(dent);queueSnapshot(work,dent);
        }
    }
    private static void finish(ServerWorld w,Work work,Wave wave){
        long end=w.getTime()+(wave.empowered?200:120)+CrookedBlockEntity.ROAR_RISE_TICKS;
        for(var mark:wave.marked){
            // Saving an unloaded chunk already persisted its finite fallback. Never force-load it.
            if(mark.isRemoved() || !mark.isRoarDent())continue;
            mark.finishRoar(end);queueSnapshot(work,mark);
            restores.computeIfAbsent(w,k->new java.util.TreeMap<>())
                .computeIfAbsent(mark.until(),k->new HashMap<>())
                .computeIfAbsent(new ChunkPos(mark.getPos()),RecoveryChunk::new).add(mark.getPos());
        }
        wave.marked.clear();
    }
    private static void restoreDue(ServerWorld w){
        var dates=restores.get(w);if(dates==null)return;
        long now=w.getTime();
        var due=dates.headMap(now+CrookedBlockEntity.ROAR_RISE_TICKS,false);
        for(var batches=due.entrySet().iterator();batches.hasNext();){
            var batch=batches.next();long deadline=batch.getKey();
            for(var patch:batch.getValue().values()){
                if(!w.isChunkLoaded(patch.chunk.x,patch.chunk.z))continue;
                int x0=patch.chunk.getStartX(),z0=patch.chunk.getStartZ();
                var bounds=new net.minecraft.util.math.Box(x0,patch.minY-.056,z0,x0+16,patch.maxY+1.001,z0+16);
                for(var entity:w.getOtherEntities(null,bounds,e->!e.noClip && !e.hasVehicle())){
                    var box=entity.getBoundingBox();double best=box.minY;
                    int footY=MathHelper.floor(box.minY+.055);
                    for(int x=Math.max(x0,MathHelper.floor(box.minX+.00001));x<=Math.min(x0+15,MathHelper.floor(box.maxX-.00001));x++){
                        for(int z=Math.max(z0,MathHelper.floor(box.minZ+.00001));z<=Math.min(z0+15,MathHelper.floor(box.maxZ-.00001));z++){
                            for(int y=MathHelper.floor(box.minY-.000001);y<=footY;y++){
                                var at=new BlockPos(x,y,z);
                                if(patch.cells.contains(at.asLong()) && w.getBlockEntity(at) instanceof CrookedBlockEntity d && !d.isRoarStructure() && d.readyToRise(now,deadline))
                                    best=Math.max(best,y+d.roarTop(now));
                            }
                        }
                    }
                    CrookedBlockEntity.raiseEntity(w,entity,best);
                }
                if(now>=deadline)for(var it=patch.cells.iterator();it.hasNext();){
                    var at=BlockPos.fromLong(it.nextLong());
                    if(w.getBlockEntity(at) instanceof CrookedBlockEntity d && d.readyToRise(now,deadline))d.restoreRoarIfExpired(now);
                }
            }
            if(now>=deadline)batches.remove();
        }
        if(dates.isEmpty())restores.remove(w);
    }
    private static void queueSnapshot(Work work,CrookedBlockEntity dent){
        work.changed.computeIfAbsent(new ChunkPos(dent.getPos()),k->new Long2ObjectOpenHashMap<>()).put(dent.getPos().asLong(),dent);
    }
    /** A structure moves along a single face normal. Store the direction and magnitude in two bytes. */
    private static int packStructureOffset(Vec3d v){
        Direction direction=Direction.getFacing(v.x,v.y,v.z);
        return (direction.getId()<<13) | MathHelper.clamp((int)Math.round(v.length()*8191),0,8191);
    }
    public static Vec3d unpackStructureOffset(int bits){
        return Vec3d.of(Direction.byId(bits>>>13).getVector()).multiply((bits&8191)/8191.0);
    }
    /** Chunk snapshots carry the original materials and presentation alongside vanilla block updates. */
    private static void flush(ServerWorld w,Work work){
        long now=w.getTime();
        for(var group:work.changed.entrySet()){
            var viewers=PlayerLookup.tracking(w,group.getKey());
            if(viewers.isEmpty())continue;
            group.getValue().values().removeIf(dent->dent.isRemoved() || !dent.isRoarDent());
            var entries=group.getValue().values().iterator();
            for(int remaining=group.getValue().size();remaining>0;){
                // Simultaneous roars in a tall structure may exceed the client's per-packet limit.
                int count=Math.min(remaining,4096);remaining-=count;
                var buf=PacketByteBufs.create();
                buf.writeInt(group.getKey().x);buf.writeInt(group.getKey().z);buf.writeVarLong(now);buf.writeVarInt(count);
                // Append the structural offsets after the legacy floor records. A floor-only packet is unchanged.
                short[] pushes=null;int structural=0;
                for(int i=0;i<count;i++){
                    var dent=entries.next();
                    var pos=dent.getPos();buf.writeByte(((pos.getX()&15)<<4)|(pos.getZ()&15));buf.writeShort(pos.getY());
                    buf.writeVarInt(Block.getRawIdFromState(dent.original()));
                    if(dent.isRoarStructure()){
                        buf.writeShort(0);
                        if(pushes==null)pushes=new short[count];
                        pushes[structural++]=(short)packStructureOffset(dent.offset());
                    }else buf.writeShort((int)Math.round(-dent.offset().y*65535));
                    buf.writeByte(Math.round(dent.tiltX()*12));buf.writeByte(Math.round(dent.tiltZ()*12));
                    buf.writeVarLong(Math.max(0,now-dent.since()));buf.writeVarLong(Math.max(0,dent.until()-now));
                }
                for(int i=0;i<structural;i++)buf.writeShort(pushes[i]);
                for(var p:viewers)if(ServerPlayNetworking.canSend(p,SNAPSHOT))ServerPlayNetworking.send(p,SNAPSHOT,buf);
            }
        }
        work.changed.clear();
    }
}
