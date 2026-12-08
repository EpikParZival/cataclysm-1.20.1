package parzival.cataclysm.gametest;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.test.*;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;

public final class IllagerJobsCombatGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="resident_jobs",tickLimit=700)
    public void jobsRequireExclusiveVisitedWorksiteAndRestock(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var state=new RtsState();
        w.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",state);
        var p=c.getAbsolutePos(new BlockPos(0,170,2700));SeekRaidGameTest.floor(w,p.down(),36);
        var a=new RtsState.Settlement();a.dimension=RtsEngine.dimension(w);a.min=p.add(-20,-1,-20);a.max=p.add(20,-1,20);a.nextSpawn=Long.MAX_VALUE;state.areas.add(a);
        var one=RtsActors.spawnResident(w,p.down(),a.id,50);var two=RtsActors.spawnResident(w,p.south(3).down(),a.id,50);
        var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"JobsObserver",p.east());observer.setInvulnerable(true);w.spawnEntity(observer);
        var site=p.east(12);boolean[] done={false},walked={false};int[] ticks={0},phase={0};RaiderEntity[] employee={null};
        UseEntityCallback.EVENT.invoker().interact(observer,w,Hand.MAIN_HAND,one,null);
        c.assertTrue(!(observer.currentScreenHandler instanceof MerchantScreenHandler)&&RtsTrades.offers(one).isEmpty(),"Unemployed residents cannot open trade offers");
        w.setBlockState(site,Blocks.COMPOSTER.getDefaultState());
        c.runAtEveryTick(()->{if(done[0])return;try{
            ++ticks[0];
            if(phase[0]==0){
                for(var mob:List.of(one,two))if(RtsTrades.data(mob).station!=null){employee[0]=mob;walked[0]|=mob.squaredDistanceTo(site.toCenterPos())>9&&RtsTrades.data(mob).job==null;}
                if(employee[0]!=null&&RtsTrades.data(employee[0]).job!=null){
                    var mob=employee[0];var d=RtsTrades.data(mob);var other=mob==one?two:one;
                    c.assertTrue(walked[0]&&d.job==RtsJobs.Job.FARMER,"Job must follow walking to the composter");
                    c.assertTrue(RtsTrades.data(other).station==null&&RtsTrades.data(other).job==null,"One workstation must not employ two residents");
                    var offer=RtsTrades.offers(mob).get(0);offer.use();d.restock=w.getTime()-1;RtsJobs.tick(mob);
                    c.assertTrue(offer.getUses()==0,"Returning to a workstation must replenish stock");
                    w.removeBlock(site,false);phase[0]=1;
                }
            }else if(phase[0]==1&&w.getBlockState(site).isAir()){
                var d=RtsTrades.data(employee[0]);RtsJobs.tick(employee[0]);
                if(d.job==null){
                    c.assertTrue(d.offers.isEmpty(),"Untraded worker must lose profession and offers when station breaks");
                    w.setBlockState(site,Blocks.FLETCHING_TABLE.getDefaultState());phase[0]=2;
                }
            }else if(phase[0]==2){
                for(var mob:List.of(one,two))if(RtsTrades.data(mob).job==RtsJobs.Job.FLETCHER){
                    employee[0]=mob;var d=RtsTrades.data(mob);var offer=RtsTrades.offers(mob).get(0);
                    new RtsTrades.Trader(mob).trade(offer);d.restock=w.getTime()-1;
                    var restored=EntityType.PILLAGER.create(w);restored.readNbt(mob.writeNbt(new NbtCompound()));
                    c.assertTrue(RtsTrades.data(restored).job==RtsJobs.Job.FLETCHER&&RtsTrades.data(restored).traded&&RtsTrades.data(restored).offers.get(0).getUses()==1,"Profession and paid stock must survive save/reload");
                    // This detached NBT copy must not release the live entity's station.
                    RtsTrades.data(restored).station=null;restored.discard();w.removeBlock(site,false);phase[0]=3;break;
                }
            }else if(phase[0]==3){
                var d=RtsTrades.data(employee[0]);RtsJobs.tick(employee[0]);
                if(d.station==null){c.assertTrue(d.job==RtsJobs.Job.FLETCHER&&d.offers.get(0).getUses()==1,"Traded profession stays locked, but cannot restock without a workstation");done[0]=true;c.complete();}
            }
            if(ticks[0]>650){done[0]=true;c.throwGameTestException("Jobs stalled phase="+phase[0]+" first="+one.getPos()+" second="+two.getPos());}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){one.discard();two.discard();observer.discard();w.removeBlock(site,false);old.markDirty();w.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",old);}}});
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="commanded_combat",tickLimit=900)
    public void everyIllagerTypeAdvancesAndAttacksDistantGolems(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,150,3000));SeekRaidGameTest.floor(w,p.down(),90);
        var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"CombatObserver",p);observer.setInvulnerable(true);observer.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);w.spawnEntity(observer);
        List<RaiderEntity> mobs=new ArrayList<>();List<net.minecraft.entity.passive.IronGolemEntity> targets=new ArrayList<>();
        var types=List.of(EntityType.PILLAGER,EntityType.VINDICATOR,EntityType.EVOKER,EntityType.ILLUSIONER);
        for(int i=0;i<types.size();i++){
            var mob=types.get(i).create(w);mob.setPosition(p.add(0,0,i*12).toCenterPos());mob.addCommandTag(SeekHornRaid.RAIDER_TAG);mob.setPersistent();
            mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(i==0?Items.CROSSBOW:i==1?Items.IRON_AXE:i==3?Items.BOW:Items.AIR));w.spawnEntity(mob);mobs.add(mob);
            var target=EntityType.IRON_GOLEM.create(w);target.setPosition(p.add(48,0,i*12).toCenterPos());target.setAiDisabled(true);target.setPersistent();w.spawnEntity(target);targets.add(target);
        }
        boolean[] acquired=new boolean[4],advanced=new boolean[4],attacked=new boolean[4],done={false};int[] ticks={0};
        c.runAtEveryTick(()->{if(done[0])return;try{
            ++ticks[0];for(int i=0;i<4;i++){
                var mob=mobs.get(i);acquired[i]|=mob.getTarget()!=null;advanced[i]|=mob.getX()>p.getX()+20;
                for(var target:targets){var attacker=target.getAttacker();attacked[i]|=attacker==mob||attacker instanceof net.minecraft.entity.mob.VexEntity vex&&vex.getOwner()==mob;}
            }
            boolean all=true;for(int i=0;i<4;i++)all&=acquired[i]&&advanced[i]&&attacked[i];
            if(all){done[0]=true;c.complete();}
            else if(ticks[0]>820){done[0]=true;c.throwGameTestException("Raid combat acquired="+Arrays.toString(acquired)+" advanced="+Arrays.toString(advanced)+" attacked="+Arrays.toString(attacked));}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){mobs.forEach(Entity::discard);targets.forEach(Entity::discard);w.getEntitiesByType(EntityType.VEX,new Box(p).expand(100),v->mobs.contains(v.getOwner())).forEach(Entity::discard);observer.discard();}}});
    }
}
