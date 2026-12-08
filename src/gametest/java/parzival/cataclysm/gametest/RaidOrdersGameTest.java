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
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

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
        boolean[] walked={false},sprinted={false},done={false};int[] ticks={0};
        c.runAtEveryTick(()->{if(done[0])return;try{
            walked[0]|=mob.squaredDistanceTo(start)>100;
            sprinted[0]|=mob.isSprinting();
            if(mob.isRemoved()){c.assertTrue(walked[0]&&sprinted[0],"Troops must sprint away before disappearing");done[0]=true;c.complete();}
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
            c.assertTrue(arrow.isOnFire()&&RaidFireProjectiles.tagged(arrow)&&IncendiaryArrows.hasFireTrail(arrow)
                    && arrow.getOwner()==mob,"Support crossbow must send a synchronized fire arrow attributed to its own archer");
            var loaded=new ArrowEntity(w,mob);loaded.readNbt(arrow.writeNbt(new net.minecraft.nbt.NbtCompound()));
            c.assertTrue(IncendiaryArrows.hasFireTrail(loaded),"The specialized arrow must restore its tracked trail after reload");
            var mundane=new ArrowEntity(w,mob);mundane.setOnFireFor(5);
            c.assertTrue(!IncendiaryArrows.hasFireTrail(mundane),"Unrelated burning arrows must not get the specialist trail");
            loaded.discard();mundane.discard();
            for(int i=0;i<12;i++)arrow.tick();
            boolean fire=false;for(var pos:BlockPos.iterate(p.add(7,0,-3),p.add(7,5,3)))fire|=w.getBlockState(pos).isOf(Blocks.FIRE);
            c.assertTrue(fire,"Arrow impact must ignite a real flammable building face");
            var old=RtsState.get(w.getServer());var s=new RtsState();var area=new RtsState.Settlement();area.dimension=RtsEngine.dimension(w);area.min=p.add(6,0,-4);area.max=p.add(10,0,4);s.areas.add(area);state(w,s);
            try{c.assertTrue(!RaidFireProjectiles.ignite(w,arrow,p.add(8,3,2),p.add(7,3,2)),"Protected selected areas must never ignite");}finally{state(w,old);}
            var gamerule=w.getGameRules().get(net.minecraft.world.GameRules.DO_MOB_GRIEFING);
            boolean oldGrief=gamerule.get();gamerule.set(false,w.getServer());
            try{
                c.assertTrue(!RaidFireProjectiles.ignite(w,arrow,p.add(8,3,2),p.add(7,3,2)),"Fire arrows must respect mobGriefing");
                var block=p.add(2,1,-2);w.setBlockState(block,Blocks.TNT.getDefaultState());
                var wet=new ArrowEntity(w,mob);RaidFireSupport.projectile(mob,wet);
                wet.setPosition(block.getX()-.95,block.getY()+.5,block.getZ()+.5);wet.setVelocity(1.9,0,0);w.spawnEntity(wet);wet.tick();
                c.assertTrue(w.getBlockState(block).isOf(Blocks.TNT)&&!wet.isOnFire(),
                        "A burning raid arrow must not bypass mobGriefing through vanilla TNT ignition");
                wet.discard();w.removeBlock(block,false);
            }finally{gamerule.set(oldGrief,w.getServer());}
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
            c.assertTrue(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding.tryMount(rider,mount),"Book wearer must mount for impact test");
            parzival.cataclysm.character.build.power.illagerrts.ability.RavagerImpact.ground(mount);
            c.assertTrue(w.getBlockEntity(p.down()) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity dent&&dent.offset().y<0,"Charge must use the existing pushed-in block renderer");
            victim.setPosition(p.getX()+6.5,p.getY(),p.getZ()+0.5);
            c.assertTrue(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerImpact.pinAtWall(victim,rider,new Vec3d(1,0,0)),"Charge impact beside a solid wall must pin the player; pvp="+w.getServer().isPvpEnabled()+" protected="+SeekHornRaid.isProtected(victim)+" allowed="+rider.shouldDamagePlayer(victim));
            c.assertTrue(victim.hasStatusEffect(parzival.cataclysm.character.build.power.sorcery.SorceryEffects.HELD),"Wall impact must use shared rooted hold and escape rules");
            c.assertTrue(w.getBlockEntity(p.east(7).up()) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity,"Wall must visibly dent without breaking through stone");
            victim.removeStatusEffect(parzival.cataclysm.character.build.power.sorcery.SorceryEffects.HELD);
            double normal=victim.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED);
            victim.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT,40));
            c.assertTrue(!victim.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS)&&victim.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED)<normal*0.3,"Ravager stun must slow movement without vanilla Slowness");
            victim.removeStatusEffect(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun.EFFECT);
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
        for(BlockPos roof:BlockPos.iterate(p.add(-2,5,-2),p.add(2,5,2))){
            w.setBlockState(roof,Blocks.OAK_PLANKS.getDefaultState());
        }
        boolean[] loaded={false},arced={false},roofBurning={false},done={false};int[] ticks={0};Set<UUID> arrows=new HashSet<>();
        c.runAtEveryTick(()->{if(done[0])return;try{
            loaded[0]|=mob.isUsingItem();
            for(var arrow:w.getEntitiesByType(EntityType.ARROW,new Box(p).expand(80),e->e.getOwner()==mob)){
                if(RaidFireProjectiles.tagged(arrow)){arrows.add(arrow.getUuid());arced[0]|=arrow.getY()>mob.getY()+4;}
            }
            c.assertTrue(mob.squaredDistanceTo(villager)>18*18,"Fire support must stay at range instead of charging into the village");
            for(BlockPos roof:BlockPos.iterate(p.add(-3,4,-3),p.add(3,6,3))){
                roofBurning[0]|=w.getBlockState(roof).isOf(Blocks.FIRE);
            }
            if(arrows.size()>=2&&arced[0]&&roofBurning[0]){c.assertTrue(loaded[0],"Every fire volley uses actual crossbow loading");done[0]=true;c.complete();}
            else if(++ticks[0]>650){done[0]=true;c.throwGameTestException("Volley stalled: loaded="+loaded[0]+" arrows="+arrows.size()+" arc="+arced[0]+" roof burning="+roofBurning[0]+" pos="+mob.getPos());}
        }catch(RuntimeException ex){done[0]=true;throw ex;}finally{if(done[0]){mob.discard();villager.discard();observer.discard();raid.invalidate();w.getEntitiesByType(EntityType.ARROW,new Box(p).expand(80),e->e.getOwner()==mob).forEach(Entity::discard);}}});
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "raid_captain_waves", tickLimit = 200)
    public void captainsArriveOnTheirActualWaves(TestContext test) {
        var world=test.getWorld();var p=test.getAbsolutePos(new BlockPos(0,170,4900));
        SeekRaidGameTest.floor(world,p.down(),38);
        SeekRaidGameTest.whenArenaReady(test,p,38,()->{
        // Use the real Raid.tick wave hook, including a vanilla NBT reload between selection and spawn.
        int serial=0;
        for(var tier:RaidOption.values()) {
            int base=RtsArmy.waves(tier.ordinal(),0), last=base+(tier==RaidOption.KINGS?1:0);
            for(int wave=1;wave<=last;wave++) {
                var expected=CaptainKind.forWave(tier.ordinal(),wave,last);
                boolean kings=tier==RaidOption.KINGS;
                if(kings) {
                    var order=wave==(last+2)/3?CaptainKind.BEAST_TAMER:wave==(2*last+2)/3?CaptainKind.DUSKBINDER:wave==last?CaptainKind.ILLUSIONER:null;
                    test.assertTrue(expected==order,"King's Raid must have three separated ordered stages");
                }else {
                    var boss=switch(tier){case LESSER->CaptainKind.BEAST_TAMER;case MID->CaptainKind.DUSKBINDER;case BIG->CaptainKind.ILLUSIONER;default->null;};
                    test.assertTrue(expected==(wave==last?boss:null),"Only the final wave of a single-captain tier may have its boss");
                }
                if(expected==null && wave!=1 && wave!=last-1)continue;
                var source=new Raid(906000+serial++,world,p);((CommandedRaid)source).cataclysm$setCommander(UUID.randomUUID());
                ((RtsArmy.ArmyRaid)source).cataclysm$configureArmy(tier.ordinal(),0);source.setBadOmenLevel(kings?2:1);
                var n=source.writeNbt(new NbtCompound());n.putInt("GroupsSpawned",wave-1);n.putInt("PreRaidTicks",1);
                var raid=new Raid(world,n);
                try {
                    for(int t=0;t<310 && raid.getGroupsSpawned()<wave;t++)raid.tick();
                    test.assertTrue(raid.getGroupsSpawned()==wave,"Expected wave "+wave+" in "+tier);
                    var captains=raid.getAllRaiders().stream().filter(e->CaptainKind.of(e)!=null).toList();
                    test.assertTrue(captains.size()==(expected==null?0:1),"Incorrect captain count for "+tier+" wave "+wave);
                    if(expected!=null){
                        var e=captains.get(0);
                        test.assertTrue(e==raid.getCaptain(wave) && e.isPatrolLeader() && CaptainKind.of(e)==expected
                            && ItemStack.areEqual(e.getEquippedStack(EquipmentSlot.HEAD),Raid.getOminousBanner()),"Wrong wave leader or banner for "+tier);
                        if(expected==CaptainKind.BEAST_TAMER)test.assertTrue(e.getVehicle() instanceof RaiderEntity mount && mount.getRaid()==raid,"Rider and warbeast must belong to the same wave");
                        if(expected==CaptainKind.ILLUSIONER)test.assertTrue(e.getMainHandStack().isEmpty(),"The floating ward leaves the captain's hands free");
                    }
                }finally{raid.getAllRaiders().forEach(Entity::discard);raid.invalidate();}
            }
        }
        test.complete();
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="standalone_captain_commands",tickLimit=180)
    public void eachCaptainHasItsOwnSummonCommand(TestContext ctx){
        var world=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(0,170,4970));
        SeekRaidGameTest.floor(world,center.down(),12);
        SeekRaidGameTest.whenArenaReady(ctx,center,12,()->{
            var dispatch=world.getServer().getCommandManager().getDispatcher();
            var source=world.getServer().getCommandSource().withWorld(world).withPosition(Vec3d.ofBottomCenter(center)).withLevel(2);
            try{
                for(var kind:CaptainKind.values()) {
                    String name="illagerrts summon_"+kind.id;
                    for(boolean coords:new boolean[]{false,true}){
                        var pos=center.add(2,0,-2);
                        String cmd=name+(coords?" "+pos.getX()+" "+pos.getY()+" "+pos.getZ():"");
                        ctx.assertTrue(dispatch.execute(cmd,source)==1,"Command failed: "+cmd);
                        var entities=world.getEntitiesByClass(RaiderEntity.class,new Box(center).expand(12),e->CaptainKind.of(e)==kind && !e.isRemoved());
                        ctx.assertTrue(entities.size()==1 && (!coords || entities.get(0).getRootVehicle().getBlockPos().equals(pos)),
                                "Command must create exactly the requested captain at the requested position: "+cmd);
                        var cap=entities.get(0);if(cap.getVehicle()!=null)cap.getVehicle().discard();cap.discard();
                    }
                }
            }catch(com.mojang.brigadier.exceptions.CommandSyntaxException ex){throw new IllegalStateException(ex);}
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "illusioner_domain", tickLimit = 600)
    public void summonedCaptainCastsVolleyAndFinisherWithoutTerrainDamage(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 170, 5100));
        SeekRaidGameTest.floor(world, center.down(), 38);
        BlockPos wall = center.north(12).up(2);
        for (int x = -3; x <= 3; x++) for (int y = -2; y <= 2; y++) {
            if (x != 0 || y > 0) world.setBlockState(wall.add(x, y, 0), Blocks.STONE_BRICKS.getDefaultState());
        }
        var observer = SeekRaidGameTest.player(world, UUID.randomUUID(), "CaptainObserver", center.west(10));
        SeekRaidGameTest.equipBook(observer);
        observer.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
        world.spawnEntity(observer);
        String command = "illagerrts summon_captain " + center.getX() + " " + center.getY() + " " + center.getZ();
        try {
            context.assertTrue(world.getServer().getCommandManager().getDispatcher().execute(command,
                    observer.getCommandSource().withLevel(0)) == 1, "The book wearer can summon a captain without OP");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            observer.discard();
            throw new IllegalStateException(exception);
        }
        var captains = world.getEntitiesByClass(net.minecraft.entity.mob.IllusionerEntity.class,
                new Box(center).expand(4), mob -> mob.getCommandTags().contains(IllusionerCaptain.TAG));
        context.assertTrue(captains.size() == 1, "Command must spawn a live Illusioner Captain");
        var captain = captains.get(0);
        var victim = EntityType.VILLAGER.create(world);
        victim.setPosition(Vec3d.ofBottomCenter(center.east(15)));
        victim.setAiDisabled(true);
        victim.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(160);
        victim.setHealth(160);
        world.spawnEntity(victim);
        var witness = EntityType.VILLAGER.create(world);
        witness.setPosition(Vec3d.ofBottomCenter(center.east(15).south(3)));
        witness.setAiDisabled(true);
        witness.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(160);
        witness.setHealth(160);
        world.spawnEntity(witness);
        captain.setTarget(victim);
        var arrows = new HashSet<UUID>();
        int[] firstShot = {-1}, lastShot = {-1};
        var finisher = new CaptainArrowEntity[1];
        float[] beforeImpact = {20};
        int[] ticks = {0};
        boolean[] done = {false};
        context.runAtEveryTick(() -> {
            if (done[0]) return;
            try {
                for (var arrow : world.getEntitiesByType(parzival.cataclysm.index.CataclysmEntities.CAPTAIN_ARROW,
                        new Box(center).expand(50), shot -> shot.getOwner() == captain && !shot.ward())) {
                    double speed = arrow.getVelocity().length();
                    context.assertTrue(speed > 0 && speed <= (arrow.finisher() ? 2.05 : 1.55) + 1.0E-6,
                            "The Starfall volley and greatbow must respect their flight speeds");
                    if (arrow.finisher() && finisher[0] == null) {
                        context.assertTrue(arrows.size() == IllusionerCaptain.BOWS,
                                "The full eighteen-bow volley must fire before the greatbow");
                        context.assertTrue(lastShot[0] - firstShot[0] >= 100 && ticks[0] - lastShot[0] >= 65,
                                "The staggered volley and the separate greatbow charge must each have time to play");
                        beforeImpact[0] = witness.getHealth();
                        finisher[0] = arrow;
                    } else if (!arrow.finisher() && arrows.add(arrow.getUuid())) {
                        if (firstShot[0] < 0) {
                            firstShot[0] = ticks[0];
                            // Simulate sideways input left behind by the ordinary bow attack.
                            captain.setSidewaysSpeed(1F);
                        }
                        lastShot[0] = ticks[0];
                    }
                }
                if (finisher[0] != null && finisher[0].isRemoved() && witness.getHealth() < beforeImpact[0]) {
                    context.assertTrue(world.getBlockState(center.east(15).down()).isOf(Blocks.STONE),
                            "The galaxy floor and magical impact must preserve the terrain");
                    context.assertTrue(world.getBlockState(wall.east()).isOf(Blocks.STONE_BRICKS)
                            && world.getBlockState(wall.down()).isAir() && world.getBlockState(center.south(27)).isAir(),
                            "The domain must leave existing walls, doorways and its perimeter open and unchanged");
                    done[0] = true;
                    context.complete();
                } else if (++ticks[0] > 520) {
                    done[0] = true;
                    context.throwGameTestException("Captain spell incomplete: volley=" + arrows.size()
                            + " finisher=" + (finisher[0] != null) + " witness health=" + witness.getHealth()
                            + " captain=" + captain.getPos() + " target=" + captain.getTarget());
                }
            } catch (RuntimeException exception) {
                done[0] = true;
                throw exception;
            } finally {
                if (done[0]) {
                    captain.discard();
                    victim.discard();
                    witness.discard();
                    observer.discard();
                }
            }
        });
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "royal_guard_menu")
    public void royalGuardMenuRequiresTheBookAndWorksWithoutARaid(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 170, 5500));
        SeekRaidGameTest.floor(world, center.down(), 8);
        SeekRaidGameTest.whenArenaReady(context,center,8,()->{
        Box area = new Box(center).expand(9);
        var player = SeekRaidGameTest.player(world, UUID.randomUUID(), "GuardMenuTester", center);
        var oldState = RtsState.get(world.getServer());
        var menuState = new RtsState();
        menuState.selectedRaid = RaidOption.KINGS;
        state(world, menuState);
        try {
            context.assertTrue(RtsNetwork.summonRoyalGuards(player) == 0
                    && world.getEntitiesByClass(RaiderEntity.class, area, RoyalGuards::isGuard).isEmpty(),
                    "A menu request without an equipped Illager Character Book must spawn no guards");
            SeekRaidGameTest.equipBook(player);
            context.assertTrue(player.getMainHandStack().isEmpty() && player.getOffHandStack().isEmpty(),
                    "The menu fixture must have no Seek horn");
            context.assertTrue(RtsNetwork.summonRoyalGuards(player) == 7
                    && world.getEntitiesByClass(RaiderEntity.class, area, RoyalGuards::isGuard).size() == 7,
                    "The book wearer must be able to summon the whole escort directly from the menu");
            for(var k:List.of(CaptainKind.BEAST_TAMER,CaptainKind.DUSKBINDER,CaptainKind.ILLUSIONER)) {
                context.assertTrue(RtsNetwork.summonRoyalGuards(player,k.ordinal())==7,"The selected escort must summon: "+k);
                var kept=world.getEntitiesByClass(RaiderEntity.class,area,e->!e.isRemoved()&&RoyalGuards.isGuard(e));
                context.assertTrue(kept.size()==7 && kept.stream().filter(e->CaptainKind.of(e)!=null).count()==1
                    && kept.stream().anyMatch(e->CaptainKind.of(e)==k) && RoyalGuards.selected(player)==k,
                    "Changing captain must replace the old escort and remember the choice");
            }
            context.assertTrue(RtsNetwork.summonRoyalGuards(player,42)==0,"Invalid choices must not change the escort");
            context.assertTrue(menuState.materials == 0 && menuState.population() == 0
                    && menuState.campaigns.isEmpty() && menuState.selectedRaid == RaidOption.KINGS,
                    "Summoning an escort must leave resources, campaigns and the selected raid unchanged");
        } finally {
            world.getEntitiesByClass(RaiderEntity.class, area, RoyalGuards::isGuard).forEach(Entity::discard);
            player.discard();
            state(world, oldState);
        }
        context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "royal_guards", tickLimit = 440)
    public void royalGuardCommandAssemblesAnEscortWithDistinctWeapons(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos center = context.getAbsolutePos(new BlockPos(0, 170, 5300));
        SeekRaidGameTest.floor(world, center.down(), 43);
        SeekRaidGameTest.whenArenaReady(context,center,43,()->{
        var owner = SeekRaidGameTest.player(world, UUID.randomUUID(), "RoyalGuardCommander", center);
        SeekRaidGameTest.equipBook(owner);
        owner.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
        world.spawnEntity(owner);
        try {
            int result = world.getServer().getCommandManager().getDispatcher()
                    .execute("illagerrts summon_royal_guards", owner.getCommandSource().withLevel(0));
            context.assertTrue(result == 7, "The book wearer can summon the complete squad without OP");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            owner.discard();
            throw new IllegalStateException(exception);
        }

        var guards = world.getEntitiesByClass(RaiderEntity.class, new Box(center).expand(8), RoyalGuards::isGuard);
        context.assertTrue(guards.size() == 7 && guards.stream().map(Entity::getBlockPos).distinct().count() == 7,
                "The full guard must spawn on seven separate spots");
        context.assertTrue(guards.stream().filter(mob -> RaidFireSupport.active(mob) && mob.getMainHandStack().isOf(Items.CROSSBOW)).count() == 2,
                "Two guards must be fire crossbow pillagers");
        context.assertTrue(guards.stream().filter(mob -> !RaidFireSupport.active(mob) && mob.getMainHandStack().isOf(Items.CROSSBOW)).count() == 2,
                "Two guards must be ordinary crossbow pillagers");
        context.assertTrue(guards.stream().filter(mob -> mob.getCommandTags().contains(RoyalGuards.AXE) && mob.getMainHandStack().isOf(Items.IRON_AXE)).count() == 2,
                "Two guards must carry iron axes");
        context.assertTrue(guards.stream().filter(mob -> mob.getType() == EntityType.ILLUSIONER
                && mob.getCommandTags().contains(IllusionerCaptain.TAG)).count() == 1, "One guard must be the full Illusioner Captain");

        BlockPos destination = center.east(15);
        owner.setPosition(Vec3d.ofBottomCenter(destination));
        var villager = EntityType.VILLAGER.create(world);
        villager.setPosition(Vec3d.ofBottomCenter(destination.south(2)));
        villager.setAiDisabled(true);
        world.spawnEntity(villager);
        var zombie = EntityType.ZOMBIE.create(world);
        zombie.setPosition(Vec3d.ofBottomCenter(destination.east(7)));
        zombie.setAiDisabled(true);
        zombie.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        zombie.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);
        zombie.setHealth(1000);
        context.waitAndRun(120, () -> {
            context.assertTrue(guards.stream().allMatch(mob -> mob.squaredDistanceTo(owner) < 9 * 9),
                    "The escort should follow the owner across open ground at "+owner.getPos()+": " + guards.stream()
                            .map(mob -> mob.getBlockPos() + " target=" + mob.getTarget()).toList());
            context.assertTrue(guards.stream().noneMatch(mob -> mob.getTarget() == villager),
                    "Escorting guards must leave peaceful villagers alone");
            world.spawnEntity(zombie);
        });

        boolean[] fire = {false}, normal = {false}, melee = {false}, done = {false};
        context.runAtEveryTick(() -> {
            if (done[0] || !zombie.isAlive() || world.getEntity(zombie.getUuid()) == null) return;
            for (var arrow : world.getEntitiesByClass(ArrowEntity.class, new Box(center).expand(48),
                    shot -> guards.contains(shot.getOwner()) && shot.getOwner() instanceof net.minecraft.entity.mob.PillagerEntity)) {
                if (RaidFireProjectiles.tagged(arrow)) fire[0] = true;
                else normal[0] = true;
            }
            melee[0] |= guards.stream().anyMatch(guard -> guard.getCommandTags().contains(RoyalGuards.AXE)
                    && guard.getTarget() == zombie && guard.handSwinging && guard.squaredDistanceTo(zombie) < 9);
            if (fire[0] && normal[0] && melee[0]) {
                done[0] = true;
                guards.forEach(Entity::discard);
                zombie.discard();
                villager.discard();
                owner.discard();
                context.complete();
            }
        });
        context.waitAndRun(400, () -> {
            if (done[0]) return;
            guards.forEach(Entity::discard);
            zombie.discard();
            villager.discard();
            owner.discard();
            context.throwGameTestException("Escort combat incomplete: fire=" + fire[0] + " normal=" + normal[0] + " axe=" + melee[0]);
        });
        });
    }
}
