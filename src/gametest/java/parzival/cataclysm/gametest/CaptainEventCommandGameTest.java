package parzival.cataclysm.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.illagerrts.raid.RoyalGuards;

public final class CaptainEventCommandGameTest implements FabricGameTest {
    private static final String ROOT="illagerrts captain_event";

    private static final class Chat implements CommandOutput {
        final List<String> messages=new ArrayList<>();
        @Override public void sendMessage(Text message){messages.add(message.getString());}
        @Override public boolean shouldReceiveFeedback(){return true;}
        @Override public boolean shouldTrackOutput(){return true;}
        @Override public boolean shouldBroadcastConsoleToOps(){return false;}
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_event_access")
    public void eventDiscoveryAndBookPermissions(TestContext ctx) throws CommandSyntaxException {
        var world=ctx.getWorld();var center=ctx.getAbsolutePos(BlockPos.ORIGIN);
        var wearer=SeekRaidGameTest.player(world,UUID.randomUUID(),"BookDirector",center);
        var stranger=SeekRaidGameTest.player(world,UUID.randomUUID(),"Rafiu9",center);
        var dispatcher=world.getServer().getCommandManager().getDispatcher();
        var chat=new Chat();
        try {
            SeekRaidGameTest.equipBook(wearer);
            var book=wearer.getCommandSource().withLevel(0).withOutput(chat);
            var guest=stranger.getCommandSource().withLevel(0);
            var op=guest.withLevel(2).withOutput(chat);
            var branch=dispatcher.getRoot().getChild("illagerrts").getChild("captain_event");
            ctx.assertTrue(dispatcher.execute(ROOT,book)==1,"The worn Illager book grants event access without OP");
            String intro=chat.messages.get(chat.messages.size()-1);
            for(String group:List.of("beast_tamer","duskbinder","illusioner")){
                ctx.assertTrue(intro.contains(group),"Event help must name "+group);
                ctx.assertTrue(dispatcher.execute(ROOT+" "+group,op)==1,"An OP without the book can list events");
                var ids=branch.getChild(group).getChildren();
                ctx.assertTrue(!ids.isEmpty(),"The group must register events");
                String help=chat.messages.get(chat.messages.size()-1);
                for(var id:ids)ctx.assertTrue(help.contains(id.getName()),"Help must show the executable event "+id.getName());
            }
            ctx.assertTrue(intro.contains("clear"),"Help must explain how to clear event captains");
            for(String command:List.of(ROOT,ROOT+" duskbinder ward",ROOT+" clear")){
                boolean denied=false;
                try {dispatcher.execute(command,guest);} catch(CommandSyntaxException expected){denied=true;}
                ctx.assertTrue(denied,"An unprivileged user without the book cannot execute "+command);
            }
        } finally {wearer.discard();stranger.discard();}
        ctx.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_event_ownership",tickLimit=180)
    public void eventsIsolateOwnersAndKeepStandaloneCaptains(TestContext ctx) {
        var center=ctx.getAbsolutePos(new BlockPos(4,52,1580));
        SeekRaidGameTest.floor(ctx.getWorld(),center.down(),18);
        SeekRaidGameTest.whenArenaReady(ctx,center,18,()->{
            try {exerciseOwnership(ctx,center);}
            catch (CommandSyntaxException ex){throw new AssertionError(ex);}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_event_props",tickLimit=900)
    public void practiceActorsDoNotCrossBetweenNearbyEvents(TestContext ctx) {
        var world=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(4,58,1720));
        SeekRaidGameTest.floor(world,center.down(),24);
        SeekRaidGameTest.whenArenaReady(ctx,center,24,()->{
            var alice=SeekRaidGameTest.player(world,UUID.randomUUID(),"ClashDirector",center);
            var bob=SeekRaidGameTest.player(world,UUID.randomUUID(),"DashDirector",center.east(4));
            var dispatcher=world.getServer().getCommandManager().getDispatcher();
            var a=alice.getCommandSource().withLevel(2);var b=bob.getCommandSource().withLevel(2);
            var box=new Box(center).expand(32);
            try {
                ctx.assertTrue(dispatcher.execute(ROOT+" illusioner beam_clash",a)==1,"The first command must stage a duel");
                var practice=world.getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class,box,Entity::hasCustomName).get(0);
                ctx.assertTrue(dispatcher.execute(ROOT+" beast_tamer dash",b)==1,"The second command must find its own target");
                var rider=world.getEntitiesByClass(net.minecraft.entity.mob.PillagerEntity.class,box,
                    parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer::isCaptain).get(0);
                var target=rider.getTarget();
                ctx.assertTrue(target instanceof net.minecraft.entity.mob.HuskEntity && target!=practice,
                    "A second director must not interrupt the duel by selecting its practice caster");
                ctx.assertTrue(dispatcher.execute(ROOT+" clear",b)>=3 && target.isRemoved() && !practice.isRemoved(),
                    "Clear must remove only the caller's practice target, rider and mount");
                ctx.assertTrue(dispatcher.execute(ROOT+" clear",a)>=2 && practice.isRemoved(),
                    "Clearing a staged clash must remove the practice caster");
            } catch (CommandSyntaxException ex){throw new AssertionError(ex);}
            finally {alice.discard();bob.discard();}
            ctx.complete();
        });
    }

    private static List<EvokerEntity> captains(ServerWorld w,BlockPos center){
        return w.getEntitiesByClass(EvokerEntity.class,new Box(center).expand(32),e->e.isAlive() && Duskbinder.isCaptain(e));
    }

    private static void exerciseOwnership(TestContext ctx,BlockPos center) throws CommandSyntaxException {
        var w=ctx.getWorld();
        var alice=SeekRaidGameTest.player(w,UUID.randomUUID(),"EventAlice",center);
        var bob=SeekRaidGameTest.player(w,UUID.randomUUID(),"EventBob",center);
        var a=alice.getCommandSource().withLevel(2);
        var b=bob.getCommandSource().withLevel(2);
        var dispatcher=w.getServer().getCommandManager().getDispatcher();
        try {
            var guard=Duskbinder.create(w,Vec3d.ofBottomCenter(center.east()));
            ctx.assertTrue(guard!=null,"The royal guard fixture needs room");
            guard.addCommandTag(RoyalGuards.TAG);
            ctx.assertTrue(dispatcher.execute(ROOT+" duskbinder ward",a)==1,"A guard must be skipped when creating Alice's captain");
            var list=captains(w,center);
            ctx.assertTrue(list.size()==2 && Duskbinder.activeWard(guard)==null,"A royal guard must not be commandeered");
            var first=list.stream().filter(e->e!=guard).findFirst().orElseThrow();
            ctx.assertTrue(dispatcher.execute(ROOT+" duskbinder ward",a)==1 && captains(w,center).size()==2,"A second event reuses Alice's captain");
            ctx.assertTrue(dispatcher.execute(ROOT+" duskbinder phase_two",b)==1,"Bob must get his own event captain");
            list=captains(w,center);
            ctx.assertTrue(list.size()==3 && !Duskbinder.isPhaseTwo(first),"Bob may not trigger a spell on Alice's event captain");
            var second=list.stream().filter(e->e!=first && e!=guard).findFirst().orElseThrow();
            ctx.assertTrue(Duskbinder.isPhaseTwo(second),"Bob's new caster must perform the event");
            ctx.assertTrue(dispatcher.execute(ROOT+" clear",a)>0 && first.isRemoved() && !second.isRemoved() && !guard.isRemoved(),
                        "Clear must remove Alice's event captain only");
            var standalone=Duskbinder.create(w,Vec3d.ofBottomCenter(center.west(2)));
            ctx.assertTrue(standalone!=null,"The standalone captain fixture needs room");
            ctx.assertTrue(dispatcher.execute(ROOT+" duskbinder ward",a)==1 && Duskbinder.activeWard(standalone)!=null
                        && captains(w,center).size()==3,"A nearby standalone captain should perform the event without duplication");
            dispatcher.execute(ROOT+" clear",a);
            ctx.assertTrue(!standalone.isRemoved() && !guard.isRemoved() && !second.isRemoved(),"Reusing a standalone captain must not give clear ownership of it");
            ctx.assertTrue(dispatcher.execute(ROOT+" clear",b)>0 && second.isRemoved() && !standalone.isRemoved() && !guard.isRemoved(),
                        "Bob can clear his own captain while both permanent captains survive");
        } finally {
            captains(w,center).forEach(Entity::discard);
            alice.discard();bob.discard();
        }
        ctx.complete();
    }
}
