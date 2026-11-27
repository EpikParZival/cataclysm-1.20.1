package parzival.cataclysm.gametest;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.math.*;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.type.illager.raid.*;
import parzival.cataclysm.character.type.illager.rts.*;

public final class RaidOrdersGameTest implements FabricGameTest {
    private static void state(ServerWorld world,RtsState s){s.markDirty();world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",s);}
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="defensive_raid_rules",tickLimit=100)
    public void defendersWaitRetaliateAndPersistWithoutSpecialists(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,170,3400));SeekRaidGameTest.floor(w,p.down(),40);
        var raid=new Raid(900001,w,p);((CommandedRaid)raid).cataclysm$setCommander(UUID.randomUUID());((CommandedRaid)raid).cataclysm$setDefensive(true);
        var mob=EntityType.PILLAGER.create(w);raid.addRaider(1,mob,p.down(),false);mob.setPosition(p.toCenterPos());
        var villager=EntityType.VILLAGER.create(w);villager.setPosition(p.east(3).toCenterPos());
        var zombie=EntityType.ZOMBIE.create(w);zombie.setPosition(p.east(5).toCenterPos());
        var stranger=SeekRaidGameTest.player(w,UUID.randomUUID(),"Stranger",p.east(20));
        var owner=SeekRaidGameTest.player(w,UUID.randomUUID(),"BookOwner",p.east());SeekRaidGameTest.equipBook(owner);
        try{
            c.assertTrue(!SeekHornRaid.validTarget(mob,villager)&&!SeekHornRaid.validTarget(mob,zombie)&&!SeekHornRaid.validTarget(mob,stranger),"Defenders must leave villagers, peaceful mobs and distant players alone");
            var hold=new RaidOrders.Hold(mob);c.assertTrue(hold.canStart(),"Idle defenders must hold position instead of attacking homes");
            stranger.setPosition(p.east(8).toCenterPos());c.assertTrue(SeekHornRaid.validTarget(mob,stranger),"Hostile player entering 12 blocks must trigger defense");
            c.assertTrue(!SeekHornRaid.validTarget(mob,owner),"Book wearer remains protected at close range");
            mob.setAttacker(zombie);c.assertTrue(SeekHornRaid.validTarget(mob,zombie),"A defender must retaliate against its attacker");
            SeekHornRaid.addSpecialists(raid,w,p.down());RaidFireSupport.spawn(raid,w);
            c.assertTrue(raid.getAllRaiders().stream().noneMatch(m->SeekHornRaid.isSpecialist(m)||RaidFireSupport.active(m)),"Defensive waves must have no fire, TNT or fire-crossbow specialists");
            var restored=new Raid(w,raid.writeNbt(new NbtCompound()));c.assertTrue(((CommandedRaid)restored).cataclysm$isDefensive(),"Raid stance must survive reload");
            var saved=new RtsState();saved.defensiveRaid=true;c.assertTrue(RtsState.load(saved.writeNbt(new NbtCompound())).defensiveRaid,"Menu selection must survive reload");
        }finally{mob.discard();villager.discard();zombie.discard();stranger.discard();owner.discard();raid.invalidate();}c.complete();
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="raid_spread",tickLimit=100)
    public void commandedRaidersOccupyDistinctSafePositions(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,170,3550));SeekRaidGameTest.floor(w,p.down(),36);
        var raid=new Raid(900002,w,p);((CommandedRaid)raid).cataclysm$setCommander(UUID.randomUUID());
        var positions=new HashSet<BlockPos>();
        try{for(int i=0;i<18;i++){
            var mob=EntityType.PILLAGER.create(w);raid.addRaider(1,mob,p.down(),false);
            c.assertTrue(positions.add(mob.getBlockPos()),"Raid wave must not stack members on one block");
            c.assertTrue(w.getBlockState(mob.getBlockPos().down()).isSolidBlock(w,mob.getBlockPos().down()),"Raiders require safe ground");
        }}finally{new ArrayList<>(raid.getAllRaiders()).forEach(Entity::discard);raid.invalidate();}c.complete();
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="raid_retreat",tickLimit=1600)
    public void stoppingRaidPreservesTroopsUntilTheyWalkAway(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var s=new RtsState();state(w,s);
        var p=c.getAbsolutePos(new BlockPos(0,170,3700));SeekRaidGameTest.floor(w,p.down(),90);
        var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"RetreatObserver",p);observer.setInvulnerable(true);w.spawnEntity(observer);
        var raid=new Raid(900003,w,p);((CommandedRaid)raid).cataclysm$setCommander(observer.getUuid());((CommandedRaid)raid).cataclysm$setDefensive(true);
        var mob=EntityType.PILLAGER.create(w);raid.addRaider(1,mob,p.down(),false);var start=mob.getPos();
        RaidOrders.retreat(w,raid);var campaign=s.campaigns.get(0);
        c.assertTrue(raid.hasStopped()&&!mob.isRemoved()&&RaidAftermath.active(mob)&&campaign.retreat,"Stop must end waves immediately and retain walking, peaceful troops");
        c.assertTrue(!mob.canTarget(observer)&&campaign.stage==3&&!w.getBlockState(p).isOf(Blocks.WHITE_BANNER),"Retreat must not attack, celebrate victory or steal livestock");
        var restored=RtsState.Campaign.load(campaign.save());c.assertTrue(restored.retreat&&restored.stage==3&&restored.procession.contains(mob.getUuid()),"Retreat must survive reload");
        boolean[] walked={false},done={false};int[] ticks={0};
        c.runAtEveryTick(()->{if(done[0])return;try{
            walked[0]|=mob.squaredDistanceTo(start)>100;
            if(mob.isRemoved()){c.assertTrue(walked[0],"Troops must physically retreat before disappearing");done[0]=true;c.complete();}
            else if(++ticks[0]>1500){done[0]=true;c.throwGameTestException("Retreat stalled at "+mob.getPos()+" stage="+campaign.stage);}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){mob.discard();observer.discard();state(w,old);}}});
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="garrison_integrity",tickLimit=100)
    public void buildingsReplenishUntilTheirLastOriginalBlockIsGone(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var s=new RtsState();state(w,s);
        var p=c.getAbsolutePos(new BlockPos(0,170,3900));SeekRaidGameTest.floor(w,p.down(),24);
        var b=new RtsState.Construction();b.kind=BuildingKind.CAMP;b.dimension=RtsEngine.dimension(w);b.origin=p;b.complete=true;
        b.template=new RtsTemplate("Garrison",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.STONE_BRICKS.getDefaultState()),new RtsTemplate.Entry(BlockPos.ORIGIN.east(),Blocks.STONE_BRICKS.getDefaultState())));s.buildings.add(b);
        w.setBlockState(p,Blocks.STONE_BRICKS.getDefaultState());w.setBlockState(p.east(),Blocks.STONE_BRICKS.getDefaultState());
        c.runAtTick(10,()->{try{
            for(int i=0;i<6;i++){b.nextGarrison=0;BuildingGarrisons.tick(w,s,b);}c.assertTrue(b.garrison.size()==4,"Garrison must replenish up to its cap");
            var lost=w.getEntity(b.garrison.iterator().next());lost.damage(w.getDamageSources().outOfWorld(),1000);b.nextGarrison=0;BuildingGarrisons.tick(w,s,b);c.assertTrue(b.garrison.size()==4,"A dead guard leaves a replenishable slot");
            w.removeBlock(p,false);c.assertTrue(BuildingGarrisons.intact(w,b),"Partial damage must not disable the building");
            w.removeBlock(p.east(),false);b.nextGarrison=0;BuildingGarrisons.tick(w,s,b);c.assertTrue(b.destroyed,"Losing the last original block disables the building");
            b.garrison.clear();b.nextGarrison=0;BuildingGarrisons.tick(w,s,b);c.assertTrue(b.garrison.isEmpty(),"Destroyed buildings must never spawn replacements");
            c.assertTrue(RtsState.Construction.load(b.save()).destroyed,"Destroyed state survives reload");
        }finally{for(var e:new ArrayList<>(w.getEntitiesByClass(RaiderEntity.class,new Box(p).expand(50),m->b.id.equals(RtsActors.group(m)))))e.discard();state(w,old);}c.complete();});
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="raid_fire_arrows",tickLimit=100)
    public void fireArrowReallyFliesAndIgnitesOnlyAllowedBuildings(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,170,4050));SeekRaidGameTest.floor(w,p.down(),20);
        var mob=EntityType.PILLAGER.create(w);mob.setPosition(p.toCenterPos());mob.addCommandTag(SeekHornRaid.RAIDER_TAG);mob.addCommandTag(RaidFireSupport.TAG);w.spawnEntity(mob);
        for(var pos:BlockPos.iterate(p.add(8,0,-3),p.add(8,5,3)))w.setBlockState(pos,Blocks.OAK_PLANKS.getDefaultState());
        var arrow=new ArrowEntity(w,mob);RaidFireSupport.projectile(mob,arrow);arrow.setVelocity(1,0.05,0,2,0);w.spawnEntity(arrow);
        try{
            c.assertTrue(arrow.isOnFire()&&RaidFireProjectiles.tagged(arrow),"Support crossbow must produce a tagged burning arrow");
            for(int i=0;i<12;i++)arrow.tick();
            boolean fire=false;for(var pos:BlockPos.iterate(p.add(7,0,-3),p.add(7,5,3)))fire|=w.getBlockState(pos).isOf(Blocks.FIRE);
            c.assertTrue(fire,"Arrow impact must ignite a real flammable building face");
            var old=RtsState.get(w.getServer());var s=new RtsState();var area=new RtsState.Settlement();area.dimension=RtsEngine.dimension(w);area.min=p.add(6,0,-4);area.max=p.add(10,0,4);s.areas.add(area);state(w,s);
            try{c.assertTrue(!RaidFireProjectiles.ignite(w,arrow,p.add(8,3,2),p.add(7,3,2)),"Protected selected areas must never ignite");}finally{state(w,old);}
            mob.addCommandTag(RaidOrders.DEFENSIVE);var normal=new ArrowEntity(w,mob);RaidFireSupport.projectile(mob,normal);c.assertTrue(!RaidFireProjectiles.tagged(normal),"Defenders cannot produce fire support arrows");normal.discard();
        }finally{mob.discard();arrow.discard();}c.complete();
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="caravan_muster",tickLimit=2200)
    public void allAnimalTypesGatherBeforeOneSharedDeparture(TestContext c){
        var w=c.getWorld();var old=RtsState.get(w.getServer());var s=new RtsState();state(w,s);
        var p=c.getAbsolutePos(new BlockPos(0,170,4250));SeekRaidGameTest.floor(w,p.down(),90);
        var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"CaravanObserver",p.west(25));observer.setInvulnerable(true);w.spawnEntity(observer);
        var raid=new Raid(900004,w,p);((CommandedRaid)raid).cataclysm$setCommander(observer.getUuid());
        List<RaiderEntity> troops=new ArrayList<>();for(int i=0;i<3;i++){var mob=EntityType.VINDICATOR.create(w);raid.addRaider(1,mob,p.down(),false);troops.add(mob);}
        List<net.minecraft.entity.passive.AnimalEntity> animals=new ArrayList<>();
        var types=List.of(EntityType.HORSE,EntityType.CAT,EntityType.PIG,EntityType.SHEEP,EntityType.COW);
        for(int i=0;i<types.size();i++){
            var animal=types.get(i).create(w);animal.setPosition(p.add(i*3-6,0,8).toCenterPos());animal.setPersistent();
            if(animal instanceof net.minecraft.entity.passive.CatEntity cat){cat.setOwnerUuid(UUID.randomUUID());cat.setTamed(true);cat.setSitting(true);}
            if(animal instanceof net.minecraft.entity.passive.AbstractHorseEntity horse)horse.setTame(true);
            w.spawnEntity(animal);animals.add(animal);
        }
        var campaign=new RtsState.Campaign();campaign.raidId=raid.getRaidId();campaign.center=p;campaign.radius=20;campaign.dimension=RtsEngine.dimension(w);campaign.rewarded=true;s.campaigns.add(campaign);
        RaidAftermath.begin(w,campaign,raid);campaign.aftermathTicks=RaidAftermath.CELEBRATION;campaign.stage=1;
        Set<UUID> led=new HashSet<>();boolean[] gathered={false},departed={false},done={false};int[] ticks={0};
        c.runAtEveryTick(()->{if(done[0])return;try{
            for(var animal:animals)if(animal.getHoldingEntity() instanceof RaiderEntity holder&&troops.contains(holder))led.add(animal.getUuid());
            if(campaign.stage==3&&!departed[0]){
                c.assertTrue(led.size()==5,"Horses, cats, pigs, sheep and cows must all be collected before departure");
                c.assertTrue(troops.stream().allMatch(m->m.getPos().subtract(p.toCenterPos()).horizontalLengthSquared()<=160),"Every troop must rally at the village before the group leaves");
                gathered[0]=true;departed[0]=true;
            }
            if(troops.stream().allMatch(Entity::isRemoved)){
                c.assertTrue(gathered[0]&&departed[0]&&animals.stream().allMatch(Entity::isRemoved),"Entire caravan must depart together with its livestock: gathered="+gathered[0]+" departed="+departed[0]+" phase="+campaign.stage+" elapsed="+campaign.aftermathTicks+" animals="+animals.stream().map(a->a.getType()+":"+a.isRemoved()+":"+a.isLeashed()).toList());done[0]=true;c.complete();
            }else if(++ticks[0]>2100){done[0]=true;c.throwGameTestException("Caravan stalled stage="+campaign.stage+" led="+led.size()+" troops="+troops.stream().map(Entity::getPos).toList()+" animals="+animals.stream().map(a->a.getPos()+" leash="+a.isLeashed()).toList());}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){troops.forEach(Entity::discard);animals.forEach(Entity::discard);observer.discard();state(w,old);}}});
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="ravager_impact_pin",tickLimit=100)
    public void chargeDentsTerrainAndPinsAtSolidWallsWithoutSlowness(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,170,4470));SeekRaidGameTest.floor(w,p.down(),24);
        boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
        var rider=SeekRaidGameTest.player(w,UUID.randomUUID(),"ImpactRider",p);SeekRaidGameTest.equipBook(rider);
        var victim=SeekRaidGameTest.player(w,UUID.randomUUID(),"PinnedPlayer",p.east(6));
        var mount=EntityType.RAVAGER.create(w);mount.setPosition(p.toCenterPos());w.spawnEntity(mount);
        for(int y=0;y<4;y++)w.setBlockState(p.add(7,y,0),Blocks.STONE_BRICKS.getDefaultState());
        try{
            c.assertTrue(parzival.cataclysm.character.type.illager.ability.RavagerRiding.tryMount(rider,mount),"Book wearer must mount for impact test");
            parzival.cataclysm.character.type.illager.ability.RavagerImpact.ground(mount);
            c.assertTrue(w.getBlockEntity(p.down()) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity dent&&dent.offset().y<0,"Charge must use the existing pushed-in block renderer");
            victim.setPosition(p.getX()+6.5,p.getY(),p.getZ()+0.5);
            c.assertTrue(parzival.cataclysm.character.type.illager.ability.RavagerImpact.pinAtWall(victim,rider,new Vec3d(1,0,0)),"Charge impact beside a solid wall must pin the player; pvp="+w.getServer().isPvpEnabled()+" protected="+SeekHornRaid.isProtected(victim)+" allowed="+rider.shouldDamagePlayer(victim));
            c.assertTrue(victim.hasStatusEffect(parzival.cataclysm.character.build.power.sorcery.SorceryEffects.HELD),"Wall impact must use shared rooted hold and escape rules");
            c.assertTrue(w.getBlockEntity(p.east(7).up()) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity,"Wall must visibly dent without breaking through stone");
            victim.removeStatusEffect(parzival.cataclysm.character.build.power.sorcery.SorceryEffects.HELD);
            double normal=victim.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED);
            victim.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(parzival.cataclysm.character.type.illager.ability.RavagerStun.EFFECT,40));
            c.assertTrue(!victim.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS)&&victim.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED)<normal*0.3,"Ravager stun must slow movement without vanilla Slowness");
            victim.removeStatusEffect(parzival.cataclysm.character.type.illager.ability.RavagerStun.EFFECT);
            c.assertTrue(Math.abs(victim.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED)-normal)<0.00001,"Stun removal must restore movement speed");
        }finally{rider.stopRiding();rider.discard();victim.discard();mount.discard();w.getServer().setPvpEnabled(pvp);}c.complete();
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="fire_volley_distance",tickLimit=700)
    public void supportKeepsDistanceAndLoadsArcingFireVolleys(TestContext c){
        var w=c.getWorld();var p=c.getAbsolutePos(new BlockPos(0,170,4650));SeekRaidGameTest.floor(w,p.down(),75);
        var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"VolleyObserver",p.west(40));observer.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);w.spawnEntity(observer);
        var raid=new Raid(900005,w,p);((CommandedRaid)raid).cataclysm$setCommander(observer.getUuid());
        var mob=EntityType.PILLAGER.create(w);mob.addCommandTag(RaidFireSupport.TAG);raid.addRaider(1,mob,p.down(),false);mob.setPosition(p.west(28).toCenterPos());mob.equipStack(EquipmentSlot.MAINHAND,new ItemStack(Items.CROSSBOW));
        var villager=EntityType.VILLAGER.create(w);villager.setPosition(p.toCenterPos());villager.setAiDisabled(true);villager.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);villager.setHealth(1000);w.spawnEntity(villager);
        boolean[] loaded={false},arced={false},done={false};int[] ticks={0};Set<UUID> arrows=new HashSet<>();
        c.runAtEveryTick(()->{if(done[0])return;try{
            loaded[0]|=mob.isUsingItem();
            for(var arrow:w.getEntitiesByType(EntityType.ARROW,new Box(p).expand(80),e->e.getOwner()==mob)){
                if(RaidFireProjectiles.tagged(arrow)){arrows.add(arrow.getUuid());arced[0]|=arrow.getY()>mob.getY()+4;}
            }
            c.assertTrue(mob.squaredDistanceTo(villager)>18*18,"Fire support must stay at range instead of charging into the village");
            if(arrows.size()>=2&&arced[0]){c.assertTrue(loaded[0],"Every fire volley uses actual crossbow loading");done[0]=true;c.complete();}
            else if(++ticks[0]>650){done[0]=true;c.throwGameTestException("Volley stalled: loaded="+loaded[0]+" arrows="+arrows.size()+" arc="+arced[0]+" pos="+mob.getPos());}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){mob.discard();villager.discard();observer.discard();raid.invalidate();w.getEntitiesByType(EntityType.ARROW,new Box(p).expand(80),e->e.getOwner()==mob).forEach(Entity::discard);}}});
    }

}
