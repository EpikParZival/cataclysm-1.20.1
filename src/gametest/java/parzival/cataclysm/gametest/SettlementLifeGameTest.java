package parzival.cataclysm.gametest;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class SettlementLifeGameTest implements FabricGameTest {
    private static void set(ServerWorld w,RtsState s){s.markDirty();w.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",s);}
    private static RtsState.Settlement area(ServerWorld w,RtsState s,BlockPos p){var a=new RtsState.Settlement();a.dimension=RtsEngine.dimension(w);a.min=p.add(-10,-1,-10);a.max=p.add(10,-1,10);a.nextSpawn=Long.MAX_VALUE;s.areas.add(a);return a;}
    private static void cleanup(ServerWorld w,RtsState.Settlement a){RtsActors.residents(w,a).forEach(Entity::discard);}

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="settlement_roster",tickLimit=100)
    public void rosterRoamingTradingAndVanillaIsolation(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var state=new RtsState();set(w,state);
        var p=c.getAbsolutePos(new BlockPos(0,150,1900));SeekRaidGameTest.floor(w,p.down(),36);var a=area(w,state,p);
        var normal=EntityType.PILLAGER.create(w);
        try{
            int guards=0,evokers=0,vindicators=0,crossbows=0;
            for(int roll=0;roll<100;roll++){var type=RtsActors.residentType(roll);if(roll<10)guards++;else if(type==EntityType.EVOKER)evokers++;else if(type==EntityType.VINDICATOR)vindicators++;else crossbows++;}
            c.assertTrue(guards==10&&evokers==10&&vindicators==30&&crossbows==50,"Base resident distribution must be exactly 10/10/30/50");
            int i=0;for(int roll:new int[]{0,10,20,50,100}){
                var mob=RtsActors.spawnResident(w,p.add(i++*2,-1,0),a.id,roll);
                c.assertTrue(mob!=null&&!SeekHornRaid.isSpecialist(mob)&&!mob.canJoinRaid(),"Residents must never be raid specialists or join vanilla raids");
                c.assertTrue(roll!=100||mob instanceof IllusionerEntity,"Rare resident must be a real illusioner");
                c.assertTrue(RtsTrades.peaceful(mob),"New residents must be peaceful traders");
            }
            c.assertTrue(RtsActors.nearHome(a,p.add(25,0,0).toCenterPos(),24),"Residents may stroll outside the selected footprint");
            c.assertTrue(!RtsActors.nearHome(a,p.add(40,0,0).toCenterPos(),24),"Residents must return when too far from the settlement");
            c.assertTrue(!RtsTrades.peaceful(normal)&&!RaidAftermath.active(normal),"Ordinary pillagers must not gain settlement or victory behavior");
            Raid vanilla=new Raid(99990,w,p);SeekHornRaid.addSpecialists(vanilla,w,p.down());
            c.assertTrue(vanilla.getAllRaiders().isEmpty(),"A normal raid must never spawn bomber or firestarter addons");
        }finally{cleanup(w,a);normal.discard();set(w,old);}c.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="settlement_trades",tickLimit=100)
    public void realMerchantPaymentAndPersistentStock(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var state=new RtsState();set(w,state);
        var p=c.getAbsolutePos(new BlockPos(0,160,2050));SeekRaidGameTest.floor(w,p.down(),20);var a=area(w,state,p);
        var station=p.north();w.setBlockState(station,Blocks.COMPOSTER.getDefaultState());
        // This arena is outside the template. Wait for navigation and the real job-site POI
        // before spawning the resident, so it cannot cache a failed search during chunk load.
        c.createTimedTaskRunner().createAndAdd(()->c.assertTrue(w.shouldTickEntity(p)
                && w.getPointOfInterestStorage().hasTypeAt(net.minecraft.world.poi.PointOfInterestTypes.FARMER,station),
                "Waiting for the trading arena and composter"))
        .createAndAddReported(()->{
            var mob=RtsActors.spawnResident(w,p.down(),a.id,50);mob.setOnGround(true);
            var player=SeekRaidGameTest.player(w,UUID.randomUUID(),"Customer",p.east());
            var restored=EntityType.PILLAGER.create(w);
            try{
            RtsJobs.tick(mob);
            c.assertTrue(RtsTrades.data(mob).job==RtsJobs.Job.FARMER,"Nearby composter must grant Farmer before trading");
            var result=UseEntityCallback.EVENT.invoker().interact(player,w,Hand.MAIN_HAND,mob,null);
            c.assertTrue(result==ActionResult.SUCCESS&&player.currentScreenHandler instanceof MerchantScreenHandler,"Right-click must open the vanilla merchant screen");
            var screen=(MerchantScreenHandler)player.currentScreenHandler;
            screen.getSlot(0).setStack(new ItemStack(Items.WHEAT,20));
            c.assertTrue(screen.getSlot(2).getStack().isOf(Items.EMERALD),"The real trade result must appear for the required payment");
            screen.onSlotClick(2,0,SlotActionType.PICKUP,player);
            c.assertTrue(screen.getCursorStack().isOf(Items.EMERALD)&&screen.getSlot(0).getStack().isEmpty(),"Taking a trade must consume payment and give the purchased item");
            c.assertTrue(RtsTrades.offers(mob).get(0).getUses()==1,"Trading must consume finite stock");
            restored.readNbt(mob.writeNbt(new NbtCompound()));
            c.assertTrue(RtsTrades.data(restored).offers.get(0).getUses()==1,"Used stock must survive entity reload");
            a.threat=player.getUuid();new RtsTrades.Trading(mob).tick();
            c.assertTrue(!(player.currentScreenHandler instanceof MerchantScreenHandler),"An alarm must close an active trade before defense starts");
        }finally{player.closeHandledScreen();player.discard();restored.discard();cleanup(w,a);w.removeBlock(station,false);set(w,old);}c.complete();});
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="settlement_bell_gate",tickLimit=360)
    public void nobodyAttacksBeforeMessengerReachesBell(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var state=new RtsState();set(w,state);
        var p=c.getAbsolutePos(new BlockPos(0,170,2200));SeekRaidGameTest.floor(w,p.down(),40);var a=area(w,state,p);
        w.setBlockState(p.east(8),Blocks.BELL.getDefaultState());
        var guard=RtsActors.spawnResident(w,p.add(-8,-1,0),a.id,0);
        for(int i=0;i<4;i++)RtsActors.spawnResident(w,p.add(-8+i,-1,3),a.id,50);
        var enemy=SeekRaidGameTest.player(w,UUID.randomUUID(),"Invader",p.west(5));w.spawnEntity(enemy);
        enemy.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);enemy.setHealth(1000);
        RtsActors.raiseAlarm(w,a,enemy);RtsActors.mobilize(w,a);
        c.assertTrue(!a.bellRung&&a.militia.isEmpty()&&!guard.canTarget(enemy),"Calling mobilize remotely must not ring the bell or enable attacks");
        int[] ticks={0};boolean[] done={false};
        c.runAtEveryTick(()->{if(done[0])return;try{
            if(!a.bellRung)c.assertTrue(RtsActors.residents(w,a).stream().allMatch(m->!m.canTarget(enemy)),"Every resident must wait for the physical bell ring");
            if(a.bellRung){done[0]=true;c.assertTrue(a.militia.size()==2&&guard.squaredDistanceTo(p.east(8).toCenterPos())<=12,"Messenger must walk to the bell before half the civilians defend");
                var copy=RtsState.Settlement.load(a.save());c.assertTrue(copy.bellRung,"Bell state must persist");c.complete();}
            else if(++ticks[0]>320){done[0]=true;c.throwGameTestException("Messenger did not reach the bell");}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){cleanup(w,a);enemy.discard();set(w,old);}}});
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="raid_victory_procession",tickLimit=1000)
    public void fireworksBannersLeadsWalkingAndDeparture(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var state=new RtsState();set(w,state);
        var p=c.getAbsolutePos(new BlockPos(0,180,2350));SeekRaidGameTest.floor(w,p.down(),64);
        var owner=SeekRaidGameTest.player(w,UUID.randomUUID(),"Observer",p.west(5));owner.setInvulnerable(true);w.spawnEntity(owner);
        var manager=(RaidManagerAccessor)w.getRaidManager();var raid=new Raid(manager.cataclysm$nextRaidId(),w,p);((CommandedRaid)raid).cataclysm$setCommander(owner.getUuid());manager.cataclysm$getRaids().put(raid.getRaidId(),raid);
        var shooter=EntityType.PILLAGER.create(w);raid.addRaider(1,shooter,p.down(),false);shooter.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        var carrier=EntityType.VINDICATOR.create(w);raid.addRaider(1,carrier,p.east(4).down(),false);
        var cow=EntityType.COW.create(w);cow.setPosition(p.east(5).toCenterPos());cow.setPersistent();w.spawnEntity(cow);
        var campaign=new RtsState.Campaign();campaign.raidId=raid.getRaidId();campaign.dimension=RtsEngine.dimension(w);campaign.center=p;campaign.radius=8;campaign.rewarded=true;state.campaigns.add(campaign);
        RaidAftermath.begin(w,campaign,raid);
        c.assertTrue(raid.hasStopped()&&RaidAftermath.active(carrier)&&!carrier.canTarget(owner),"Victory must stop waves and turn the surviving raid into a peaceful procession");
        c.assertTrue(w.getBlockEntity(p) instanceof BannerBlockEntity,"Victory must place a real banner in the village center");
        var saved=RtsState.Campaign.load(campaign.save());c.assertTrue(saved.procession.contains(carrier.getUuid()),"Procession identity must survive reload");
        Vec3d start=carrier.getPos();boolean[] led={false},walked={false},done={false},loading={false},loaded={false},fired={false};int[] ticks={0};
        c.runAtEveryTick(()->{if(done[0])return;try{
            loading[0]|=shooter.isUsingItem()&&shooter.getOffHandStack().isOf(Items.FIREWORK_ROCKET);
            loaded[0]|=CrossbowItem.isCharged(shooter.getMainHandStack())&&CrossbowItem.hasProjectile(shooter.getMainHandStack(),Items.FIREWORK_ROCKET)&&shooter.getOffHandStack().isEmpty();
            if(!fired[0]&&!w.getEntitiesByType(EntityType.FIREWORK_ROCKET,new Box(p).expand(30),e->true).isEmpty()){
                c.assertTrue(loading[0]&&loaded[0],"Rocket must be visibly loaded into the crossbow before firing");
                c.assertTrue(!CrossbowItem.isCharged(shooter.getMainHandStack())&&shooter.getMainHandStack().getDamage()>0,"Real firing must clear charge and damage the crossbow");
                fired[0]=true;campaign.aftermathTicks=RaidAftermath.CELEBRATION;
            }
            led[0]|=cow.getHoldingEntity() instanceof RaiderEntity holder&&campaign.procession.contains(holder.getUuid());walked[0]|=carrier.squaredDistanceTo(start)>36;
            if(carrier.isRemoved()){done[0]=true;c.assertTrue(fired[0]&&led[0]&&walked[0]&&cow.isRemoved(),"Illager must attach an actual lead, walk away and disappear with its animal");c.complete();}
            else if(++ticks[0]>900){done[0]=true;c.throwGameTestException("Victory caravan stalled at "+carrier.getPos()+" led="+led[0]+" elapsed="+campaign.aftermathTicks+" stage="+campaign.stage+" cow="+cow.getPos()+" shooter="+shooter.getPos());}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){shooter.discard();carrier.discard();cow.discard();owner.discard();manager.cataclysm$getRaids().remove(raid.getRaidId());set(w,old);}}});
    }
}
