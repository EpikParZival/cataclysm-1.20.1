package parzival.cataclysm.gametest;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class BuilderBreakGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_builder_breaks",tickLimit=1400)
    public void fixedCrewEatsWalksResumesAndStaysAfterCompletion(TestContext context) {
        var center=context.getAbsolutePos(new BlockPos(0,180,1900));
        SeekRaidGameTest.floor(context.getWorld(),center.down(),24);
        SeekRaidGameTest.whenArenaReady(context,center,24,()->exerciseCrew(context,center));
    }

    private static void exerciseCrew(TestContext context,BlockPos center) {
        var world=context.getWorld();var old=RtsState.get(world.getServer());var state=new RtsState();state.markDirty();
        world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",state);
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center.west(7));SeekRaidGameTest.equipBook(owner);world.spawnEntity(owner);
        var blocks=new ArrayList<RtsTemplate.Entry>();
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)blocks.add(new RtsTemplate.Entry(new BlockPos(x,0,z),Blocks.SPRUCE_PLANKS.getDefaultState()));
        state.templates.put(BuildingKind.CAMP,new RtsTemplate("Break fixture",blocks));state.materials=150;
        context.assertTrue(RtsEngine.build(owner,BuildingKind.CAMP,center),"Camp construction must start");var job=state.buildings.get(0);
        var crew=RtsBuilders.crew(world,job);
        context.assertTrue(crew.size()==4&&BuildingKind.OUTPOST.workers()==5&&BuildingKind.BIG_OUTPOST.workers()==6,"Expected crews of 4, 5 and 6, got "+crew.size()+", "+BuildingKind.OUTPOST.workers()+" and "+BuildingKind.BIG_OUTPOST.workers());
        Map<UUID,Vec3d> starts=new HashMap<>(),previous=new HashMap<>(),finishedPositions=new HashMap<>();Set<UUID> ate=new HashSet<>(),walked=new HashSet<>();
        for(var worker:crew){starts.put(worker.getUuid(),worker.getPos());previous.put(worker.getUuid(),worker.getPos());}
        boolean[] done={false},ateAfterCompletion={false};int[] tick={0},completedAt={-1};
        Runnable cleanup=()->{for(var entity:new ArrayList<>(world.getEntitiesByClass(net.minecraft.entity.raid.RaiderEntity.class,job.box().expand(40),e->RtsActors.belongs(e,job.id))))entity.discard();owner.discard();old.markDirty();world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",old);};
        context.runAtEveryTick(()->{
            if(done[0])return;tick[0]++;
            try {
                for(var worker:crew) {
                    context.assertTrue(worker.isAlive()&&!worker.isRemoved(),"Idle/completed workers must never disappear");
                    context.assertTrue(worker.getPos().squaredDistanceTo(previous.put(worker.getUuid(),worker.getPos()))<2.25,"Workers must walk rather than teleport");
                    if(tick[0]<120) {
                        if(worker.isUsingItem()&&worker.getActiveItem().isOf(Items.BREAD))ate.add(worker.getUuid());
                        if(worker.getPos().squaredDistanceTo(starts.get(worker.getUuid()))>1)walked.add(worker.getUuid());
                    }
                    if(job.complete&&worker.isUsingItem()&&worker.getActiveItem().isOf(Items.BREAD))ateAfterCompletion[0]=true;
                }
                if(tick[0]==120) {
                    context.assertTrue(job.cursor==0,"Builders must take breaks when no construction time is available");
                    context.assertTrue(ate.size()==4&&walked.size()==4,"Every idle worker must eat bread and walk around: ate="+ate.size()+", walked="+walked.size());
                    job.workTicks=job.kind.ticks();
                }
                if(job.complete&&completedAt[0]<0){completedAt[0]=tick[0];for(var worker:crew)finishedPositions.put(worker.getUuid(),worker.getPos());}
                if(completedAt[0]>=0&&tick[0]-completedAt[0]>=80) {
                    context.assertTrue(job.cursor==25&&ateAfterCompletion[0],"The same crew must resume building and return to bread breaks after completion");
                    context.assertTrue(RtsBuilders.crew(world,job).size()==4,"Completing a camp must retain its four builders");
                    context.assertTrue(crew.stream().anyMatch(w->w.getPos().squaredDistanceTo(finishedPositions.get(w.getUuid()))>1),"Completed builders must keep walking during their breaks");
                    NbtCompound saved=new NbtCompound();crew.get(0).writeNbt(saved);saved.putUuid("UUID",UUID.randomUUID());
                    var restored=EntityType.PILLAGER.create(world);restored.readNbt(saved);world.spawnEntity(restored);
                    context.assertTrue(!restored.isRemoved()&&new RtsBuilders.Work(restored).canStart(),"Completed builders must remain valid after a save/reload");
                    restored.discard();done[0]=true;cleanup.run();context.complete();
                } else if(tick[0]>1300)context.throwGameTestException("Crew failed to resume construction after its break: "+job.cursor+"/25");
            } catch(RuntimeException|AssertionError failure){done[0]=true;cleanup.run();throw failure;}
        });
    }
}
