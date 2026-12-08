package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;

/** Builders prioritise the actual floors and stairs, then finish the reachable structure. */
public final class RtsBuilders {
    public static final double REACH = 6.5;
    private RtsBuilders() {}
    public static RtsState.Construction job(RaiderEntity mob) {
        return RtsState.get(mob.getServer()).buildings.stream().filter(b->b.dimension.equals(RtsEngine.dimension((ServerWorld)mob.getWorld()))&&RtsActors.belongs(mob,b.id)).findFirst().orElse(null);
    }
    public static List<RaiderEntity> crew(ServerWorld world,RtsState.Construction job) {
        return world.getEntitiesByClass(RaiderEntity.class,job.box().expand(128),w->w.isAlive()
                &&RtsActors.belongs(w,job.id)&&RtsActors.role(w,RtsActors.BUILDER));
    }
    public static void recruit(ServerWorld world,RtsState state,RtsState.Construction job) {
        if(job.complete)return;
        // Fixed crews. Slots lost in combat are not endlessly replaced, and surplus
        // workers from older saves stay on site instead of being deleted or moved.
        for(int attempt=0;job.workersIssued<job.kind.workers()&&attempt<24;attempt++) {
            int slot=job.workersIssued;
            var worker=RtsActors.spawn(world,job.origin.add(slot%Math.max(3,job.template.width),-1,
                    -2-slot/Math.max(3,job.template.width)-attempt/8),RtsActors.BUILDER,job.id);
            if(worker!=null){job.workersIssued++;state.markDirty();}
        }
    }
    public static boolean withinReach(RaiderEntity worker,BlockPos target) {
        return worker.getEyePos().squaredDistanceTo(target.toCenterPos())<=REACH*REACH;
    }
    public static void retireScaffolding(RtsState state,RtsState.Construction job) {
        if(job.scaffolding.isEmpty())return;
        state.scaffoldCleanup.computeIfAbsent(job.dimension,k->new HashSet<>()).addAll(job.scaffolding);job.scaffolding.clear();state.markDirty();
    }
    public static void cleanScaffolding(MinecraftServer server,RtsState state) {
        int budget=128;
        for(var entry:state.scaffoldCleanup.entrySet()) {
            var world=RtsEngine.world(server,entry.getKey());if(world==null)continue;
            for(var iterator=entry.getValue().iterator();iterator.hasNext()&&budget>0;) {
                BlockPos pos=BlockPos.fromLong(iterator.next());if(!world.isChunkLoaded(pos))continue;
                if(world.getBlockState(pos).isOf(Blocks.OAK_PLANKS))world.setBlockState(pos,Blocks.AIR.getDefaultState(),Block.NOTIFY_ALL);
                iterator.remove();budget--;state.markDirty();
            }
        }
    }
    private static boolean standable(ServerWorld world,RaiderEntity worker,BlockPos feet) {
        return world.isChunkLoaded(feet)&&world.getWorldBorder().contains(feet)
                &&(world.getBlockState(feet.down()).isSideSolidFullSquare(world,feet.down(),Direction.UP)
                    ||world.getBlockState(feet.down()).getBlock() instanceof net.minecraft.block.StairsBlock
                    ||world.getBlockState(feet.down()).getBlock() instanceof net.minecraft.block.SlabBlock)
                &&world.getFluidState(feet).isEmpty()&&world.isSpaceEmpty(worker,new Box(feet.getX()+0.15,feet.getY(),feet.getZ()+0.15,feet.getX()+0.85,feet.getY()+1.95,feet.getZ()+0.85));
    }
    private static boolean freeOfAssignments(RtsState.Construction job,Box body) {
        for(int index:job.assignments.keySet())if(new Box(job.origin.add(job.template.blocks.get(index).pos())).intersects(body))return false;
        return true;
    }
    private static void stepAside(ServerWorld world,RaiderEntity worker,RtsState.Construction job) {
        if(!worker.getNavigation().isIdle())return;
        Set<BlockPos> space=new HashSet<>();
        for(BlockPos feet:BlockPos.iterate(worker.getBlockPos().add(-4,-2,-4),worker.getBlockPos().add(4,2,4))) {
            Box body=new Box(feet.getX()-0.7,feet.getY(),feet.getZ()-0.7,feet.getX()+1.7,feet.getY()+1.95,feet.getZ()+1.7);
            if(standable(world,worker,feet)&&freeOfAssignments(job,body))space.add(feet.toImmutable());
        }
        Path path=space.isEmpty()?null:worker.getNavigation().findPathTo(space,0);
        if(path!=null&&path.reachesTarget())worker.getNavigation().startMovingAlong(path,1.0);
    }
    private static Path approach(ServerWorld world,RaiderEntity worker,BlockPos target,RtsState.Construction job) {
        Set<BlockPos> candidates=new HashSet<>();
        for(BlockPos feet:BlockPos.iterate(target.add(-5,-6,-5),target.add(5,3,5))) {
            if(feet.getX()==target.getX()&&feet.getZ()==target.getZ()&&Math.abs(feet.getY()-target.getY())<2)continue;
            Vec3d eye=Vec3d.ofBottomCenter(feet).add(0,worker.getStandingEyeHeight(),0);
            // Navigation stops near the destination's centre, so leave one block of reach margin.
            Box body=new Box(feet.getX()+0.1,feet.getY(),feet.getZ()+0.1,feet.getX()+0.9,feet.getY()+1.95,feet.getZ()+0.9);
            if(eye.squaredDistanceTo(target.toCenterPos())<(REACH-1)*(REACH-1)&&standable(world,worker,feet)&&freeOfAssignments(job,body))candidates.add(feet.toImmutable());
        }
        return candidates.isEmpty()?null:worker.getNavigation().findPathTo(candidates,0);
    }
    public static final class Work extends Goal {
        private final RaiderEntity worker;
        private RtsState.Construction job;
        private int index=-1,lookTicks,cooldown,pathTicks,taskTicks,stuckTicks;
        private Vec3d lastLook,progressPos;
        private List<Vec3d> route;
        private int routeIndex;
        private boolean resting;
        private int restTicks,nextMeal,restPathTicks;
        private BlockPos restTarget;
        public Work(RaiderEntity worker){this.worker=worker;setControls(EnumSet.of(Control.MOVE,Control.LOOK));}
        @Override public boolean canStart(){if(!RtsActors.role(worker,RtsActors.BUILDER)||!(worker.getWorld() instanceof ServerWorld))return false;job=job(worker);return job!=null;}
        @Override public boolean shouldContinue(){return job!=null&&RtsActors.belongs(worker,job.id);}
        @Override public boolean shouldRunEveryTick(){return true;}
        @Override public void start(){worker.setTarget(null);worker.getNavigation().setRangeMultiplier(8);}
        private void release(){if(job!=null&&index>=0)job.assignments.remove(index,worker.getUuid());index=-1;lookTicks=taskTicks=pathTicks=stuckTicks=0;progressPos=null;route=null;routeIndex=0;}
        @Override public void stop(){endBreak();release();worker.setAttacking(false);worker.getNavigation().stop();worker.getNavigation().resetRangeMultiplier();}
        private long retry(int block){return job.workerRetry.getOrDefault(worker.getUuid(),Map.of()).getOrDefault(block,0L);}
        private void assign(ServerWorld world) {
            var candidates=new ArrayList<Integer>();
            BitSet available=job.template.buildOrder.available(world,job);
            for(int i=available.nextSetBit(0);i>=0;i=available.nextSetBit(i+1)) {
                if(job.assignments.containsKey(i)||job.retryAfter.getOrDefault(i,0L)>world.getTime()||retry(i)>world.getTime())continue;
                candidates.add(i);
            }
            candidates.sort(Comparator.comparingDouble(i-> {
                BlockPos p=job.origin.add(job.template.blocks.get(i).pos());
                return job.template.blocks.get(i).pos().getY()*100
                        +worker.getEyePos().squaredDistanceTo(p.toCenterPos());
            }));
            var colleagues=crew(world,job);
            int paths=0;
            for(int candidate:candidates) {
                BlockPos target=job.origin.add(job.template.blocks.get(candidate).pos());
                var current=world.getBlockState(target);
                if(!world.isChunkLoaded(target)||!current.isReplaceable()&&!current.equals(job.template.blocks.get(candidate).state())){job.blocked=true;continue;}
                Path path=null;
                if(!withinReach(worker,target)) {
                    // Let a colleague already upstairs take reachable work, even during
                    // their short swing recovery, instead of sending another worker up.
                    if(colleagues.stream().anyMatch(other->other!=worker&&!job.assignments.containsValue(other.getUuid())
                            &&withinReach(other,target)&&job.workerRetry.getOrDefault(other.getUuid(),Map.of()).getOrDefault(candidate,0L)<=world.getTime()))continue;
                    boolean stairBusy=false;
                    for(var assignment:job.assignments.entrySet()) {
                        var other=world.getEntity(assignment.getValue());
                        BlockPos destination=job.origin.add(job.template.blocks.get(assignment.getKey()).pos());
                        if(other instanceof RaiderEntity builder&&destination.getY()>builder.getY()+3
                                &&!withinReach(builder,destination)&&Math.abs(destination.getY()-target.getY())<=4
                                &&destination.toCenterPos().subtract(target.toCenterPos()).horizontalLengthSquared()<64){stairBusy=true;break;}
                    }
                    if(stairBusy)continue;
                    if(paths++>=3)continue;
                    path=approach(world,worker,target,job);
                    if(path==null||!path.reachesTarget()) {
                        job.workerRetry.computeIfAbsent(worker.getUuid(),k->new HashMap<>()).put(candidate,world.getTime()+100);continue;
                    }
                }
                index=candidate;job.assignments.put(index,worker.getUuid());taskTicks=lookTicks=pathTicks=0;
                if(path!=null)startRoute(path);
                return;
            }
        }
        @Override public void tick() {
            if(job==null)return;ServerWorld world=(ServerWorld)worker.getWorld();
            if(job.complete){if(index>=0)release();tickBreak(world);return;}
            if(cooldown>0){cooldown--;if(lastLook!=null)look(lastLook);return;}
            worker.setAttacking(false);
            if(index>=0&&(job.placed.get(index)||!worker.getUuid().equals(job.assignments.get(index))))release();
            if(!freeOfAssignments(job,worker.getBoundingBox())){if(index<0)tickBreak(world);stepAside(world,worker,job);return;}
            if(index<0) {
                int allowed=(int)((long)job.workTicks*job.template.blocks.size()/job.kind.ticks());
                if(allowed>job.cursor+job.assignments.size()&&job.assignments.size()<job.kind.workers()&&(!resting||restTicks%10==0))assign(world);
            }
            if(index<0){tickBreak(world);return;}
            endBreak();
            var entry=job.template.blocks.get(index);BlockPos target=job.origin.add(entry.pos());lastLook=target.toCenterPos();look(lastLook);
            if(worker.getMainHandStack().getItem()!=entry.state().getBlock().asItem())worker.equipStack(EquipmentSlot.MAINHAND,new ItemStack(entry.state().getBlock()));
            var existing=world.getBlockState(target);
            if(!world.isChunkLoaded(target)||(!existing.isReplaceable()&&!existing.equals(entry.state()))){fail(world);return;}
            if(!withinReach(worker,target)) {
                lookTicks=0;
                // An upstairs builder can become free after this block was assigned.
                // Release the reservation instead of forcing a colleague who fell under
                // the staircase to exhaust its path timeout while the upper floor waits.
                if(taskTicks>=20 && taskTicks%20==0 && crew(world,job).stream().anyMatch(other->
                        other!=worker && !job.assignments.containsValue(other.getUuid()) && withinReach(other,target)
                        && job.workerRetry.getOrDefault(other.getUuid(),Map.of()).getOrDefault(index,0L)<=world.getTime())){
                    job.workerRetry.computeIfAbsent(worker.getUuid(),k->new HashMap<>()).put(index,world.getTime()+35);
                    release();worker.getNavigation().stop();cooldown=4;return;
                }
                if(++taskTicks>600){fail(world);return;}
                if(taskTicks%40==0){stuckTicks=progressPos!=null&&worker.squaredDistanceTo(progressPos)<0.1?stuckTicks+40:0;progressPos=worker.getPos();}
                if(stuckTicks>=120){fail(world);return;}
                if(pathTicks++==0||route==null&&pathTicks%20==0) {
                    Path path=approach(world,worker,target,job);
                    if(path!=null&&path.reachesTarget())startRoute(path);else if(pathTicks>=60){fail(world);return;}
                }
                followRoute();return;
            }
            worker.getNavigation().stop();route=null;taskTicks=0;lookTicks++;
            int allowed=(int)((long)job.workTicks*job.template.blocks.size()/job.kind.ticks());
            if(job.cursor>=allowed){release();tickBreak(world);return;}
            if(lookTicks<4)return;
            if(!job.template.buildOrder.available(world,job).get(index)){release();return;}
            Vec3d facing=Vec3d.fromPolar(worker.getPitch(),worker.headYaw);
            if(facing.dotProduct(lastLook.subtract(worker.getEyePos()).normalize())<0.8)return;
            if(!world.getEntitiesByClass(LivingEntity.class,new Box(target),LivingEntity::isAlive).isEmpty()) {
                if(lookTicks>60){fail(world);}return;
            }
            if(!existing.equals(entry.state())&&!world.setBlockState(target,entry.state(),Block.NOTIFY_LISTENERS|Block.FORCE_STATE)){fail(world);return;}
            var state=RtsState.get(world.getServer());
            var pendingCleanup=state.scaffoldCleanup.get(job.dimension);if(pendingCleanup!=null)pendingCleanup.remove(target.asLong());
            job.placed.set(index);job.cursor++;job.blocked=false;
            if(world.getTime()-job.lastSoundTick>=5){world.playSound(null,target,entry.state().getSoundGroup().getPlaceSound(),SoundCategory.BLOCKS,0.7F,0.9F+world.random.nextFloat()*0.2F);job.lastSoundTick=world.getTime();}
            worker.setAttacking(true);worker.swingHand(Hand.MAIN_HAND);state.markDirty();release();cooldown=6;
        }
        private void endBreak() {
            if(!resting)return;
            worker.clearActiveItem();worker.getNavigation().stop();resting=false;restTarget=null;lastLook=null;
        }
        private void eat() {
            // An idle builder must not eat in the narrow stair lane needed by an assigned colleague.
            if(job!=null&&!job.complete&&job.assignments.values().stream().anyMatch(id->!id.equals(worker.getUuid()))){
                for(BlockPos nearby:BlockPos.iterate(worker.getBlockPos().add(-1,-1,-1),worker.getBlockPos().add(1,1,1))){
                    if(worker.getWorld().getBlockState(nearby).getBlock() instanceof net.minecraft.block.StairsBlock){
                        nextMeal=restTicks+40;worker.clearActiveItem();worker.equipStack(EquipmentSlot.MAINHAND,new ItemStack(net.minecraft.item.Items.BREAD));return;
                    }
                }
            }
            worker.getNavigation().stop();restTarget=null;route=null;
            worker.equipStack(EquipmentSlot.MAINHAND,new ItemStack(net.minecraft.item.Items.BREAD));
            worker.setCurrentHand(Hand.MAIN_HAND);
            nextMeal=restTicks+100+worker.getRandom().nextInt(60);
        }
        private void tickBreak(ServerWorld world) {
            worker.setAttacking(false);
            if(!resting){resting=true;restTicks=0;restPathTicks=0;lastLook=null;eat();}
            restTicks++;
            if(worker.isUsingItem()) {
                worker.getNavigation().stop();
                Vec3d gaze=worker.getPos().add(Vec3d.fromPolar(0,worker.getYaw()).multiply(3)).add(0,1.5,0);
                look(gaze);return;
            }
            if(restTicks>=nextMeal){eat();return;}
            if(worker.getMainHandStack().isEmpty())worker.equipStack(EquipmentSlot.MAINHAND,new ItemStack(net.minecraft.item.Items.BREAD));
            if(restTarget!=null&&route!=null&&restPathTicks++<160) {
                followRoute();look(Vec3d.ofBottomCenter(restTarget).add(0,1.4,0));return;
            }
            worker.getNavigation().stop();restTarget=null;restPathTicks=0;
            var spots=new ArrayList<BlockPos>();
            for(BlockPos feet:BlockPos.iterate(worker.getBlockPos().add(-6,-8,-6),worker.getBlockPos().add(6,4,6))) {
                if(!job.box().expand(8).contains(feet.toCenterPos())||worker.squaredDistanceTo(Vec3d.ofBottomCenter(feet))<2)continue;
                // Stay off future block positions and leave working colleagues room.
                if(!job.complete&&(job.template.positions.contains(feet.subtract(job.origin))
                        ||job.template.positions.contains(feet.up().subtract(job.origin))))continue;
                if(!standable(world,worker,feet)||!freeOfAssignments(job,new Box(feet).stretch(0,1,0)))continue;
                if(world.getBlockState(feet.down()).getBlock() instanceof net.minecraft.block.StairsBlock)continue;
                boolean passage=false;
                for(BlockPos near:BlockPos.iterate(feet.add(-1,-1,-1),feet.add(1,1,1)))
                    if(world.getBlockState(near).getBlock() instanceof net.minecraft.block.StairsBlock){passage=true;break;}
                if(!passage)spots.add(feet.toImmutable());
            }
            Collections.shuffle(spots,new java.util.Random(worker.getRandom().nextLong()));
            // Keep a break on the current storey where possible. Choosing uniformly among
            // all lower floors sent the only upstairs worker back down between assignments.
            spots.sort(Comparator.comparingDouble(p -> Math.abs(p.getY()-worker.getY())));
            for(int i=0;i<Math.min(6,spots.size());i++) {
                Path path=worker.getNavigation().findPathTo(spots.get(i),0);
                if(path!=null&&path.reachesTarget()){restTarget=spots.get(i);startRoute(path);return;}
            }
            // A confined worker can still visibly eat while waiting for a safe route.
            eat();
        }
        private void startRoute(Path path) {
            route=new ArrayList<>();routeIndex=0;
            for(int i=0;i<path.getLength();i++)route.add(path.getNodePosition(worker,i));
            worker.getNavigation().stop();
        }
        private void followRoute() {
            if(route==null)return;
            // Vanilla navigation cuts corners and skips nodes early. On the outpost's
            // narrow stairs, walk through each tread's centre before turning upward.
            while(routeIndex<route.size()) {
                Vec3d next=route.get(routeIndex),delta=next.subtract(worker.getPos());
                // A mob can be pushed off the side of a built staircase. Once it is
                // grounded beneath the next tread, walking into the overhead stair
                // cannot reach it. Ask navigation for a new approach from its actual feet.
                if(!resting && worker.isOnGround() && delta.y>1.45 && delta.horizontalLengthSquared()<2.25){
                    route=null;worker.getNavigation().stop();return;
                }
                if(delta.horizontalLengthSquared()<0.04&&Math.abs(delta.y)<0.6){routeIndex++;continue;}
                worker.getNavigation().stop();
                worker.getMoveControl().moveTo(next.x,next.y,next.z,resting?0.65:1.0);
                if(delta.y>0.3&&delta.horizontalLengthSquared()<1.5&&worker.isOnGround())worker.getJumpControl().setActive();
                return;
            }
            route=null;
        }
        private void look(Vec3d pos){worker.getLookControl().lookAt(pos.x,pos.y,pos.z,30,90);}
        private void fail(ServerWorld world){job.blocked=true;job.retryAfter.put(index,world.getTime()+20);
            job.workerRetry.computeIfAbsent(worker.getUuid(),k->new HashMap<>()).put(index,world.getTime()+100);
            release();worker.getNavigation().stop();cooldown=10;}
    }
}
