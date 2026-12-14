package parzival.cataclysm.gametest;

import java.io.ByteArrayOutputStream;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.*;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.item.Items;
import net.minecraft.nbt.*;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.raid.Raid;
import net.minecraft.world.poi.PointOfInterestTypes;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.raid.CommandedRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekRaidCommand;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;

public final class IllagerRtsGameTest implements FabricGameTest {
    private static final String STATE="cataclysm_illager_rts";

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_0",tickLimit=100)
    public void litematicNegativeRegionsAndPackedPalette(TestContext context) throws Exception {
        NbtCompound root=new NbtCompound(),regions=new NbtCompound(),region=new NbtCompound();root.putInt("Version",6);
        NbtCompound metadata=new NbtCompound();metadata.putString("Name","Import test");root.put("Metadata",metadata);
        NbtCompound size=new NbtCompound(),position=new NbtCompound();size.putInt("x",-17);size.putInt("y",2);size.putInt("z",-2);
        position.putInt("x",20);position.putInt("y",5);position.putInt("z",7);region.put("Size",size);region.put("Position",position);
        NbtList palette=new NbtList();for(var block:List.of(Blocks.AIR,Blocks.STONE,Blocks.OAK_PLANKS,Blocks.GLASS,Blocks.BRICKS))palette.add(NbtHelper.fromBlockState(block.getDefaultState()));
        region.put("BlockStatePalette",palette);long[] data=new long[(68*3+63)/64];
        for(int i=0;i<68;i++){int value=i%4+1,bit=i*3,word=bit/64,shift=bit%64;data[word]|=(long)value<<shift;if(shift+3>64)data[word+1]|=(long)value>>>(64-shift);}
        region.putLongArray("BlockStates",data);regions.put("negative",region);root.put("Regions",regions);
        ByteArrayOutputStream output=new ByteArrayOutputStream();NbtIo.writeCompressed(root,output);
        RtsTemplate template=RtsTemplate.importLitematic(output.toByteArray());
        context.assertTrue(template.width==17&&template.height==2&&template.length==2&&template.blocks.size()==68,"Negative-sized regions must retain all block positions");
        var crossing=template.blocks.stream().filter(b->b.pos().equals(new BlockPos(4,0,1))).findFirst().orElseThrow();
        context.assertTrue(crossing.state().isOf(Blocks.OAK_PLANKS),"Packed palette values crossing a 64-bit boundary must decode correctly");
        RtsTemplate restored=RtsTemplate.load(template.save());context.assertTrue(restored.blocks.equals(template.blocks),"Imported blocks must survive world saves");
        boolean rejected=false;try{new RtsTemplate("Unsafe",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.COMMAND_BLOCK.getDefaultState())));}catch(IllegalArgumentException expected){rejected=true;}
        context.assertTrue(rejected,"Command blocks must not be imported as buildings");
        var defaults=new RtsState();RtsDefaults.ensure(context.getWorld(),defaults);
        context.assertTrue(defaults.templates.get(BuildingKind.OUTPOST).blocks.size()>100,"The bundled outpost must be the real vanilla structure");
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_1",tickLimit=100)
    public void constructionTransactionsTimersAndCampBonus(TestContext context){
        ServerWorld world=context.getWorld();BlockPos center=context.getAbsolutePos(new BlockPos(0,180,240));SeekRaidGameTest.floor(world,center.down(),32);
        SeekRaidGameTest.whenArenaReady(context,center,32,()->{
        RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center.west(4));SeekRaidGameTest.equipBook(owner);
        var small=new RtsTemplate("Timing fixture",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.OAK_PLANKS.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(1,0,0),Blocks.OAK_PLANKS.getDefaultState()),new RtsTemplate.Entry(new BlockPos(2,0,0),Blocks.OAK_PLANKS.getDefaultState())));
        for(BuildingKind kind:BuildingKind.values())state.templates.put(kind,small);
        try{
            state.materials=149;context.assertTrue(!RtsEngine.build(owner,BuildingKind.CAMP,center)&&state.materials==149,"Insufficient materials must not create a job or charge currency");
            state.materials=150;context.assertTrue(RtsEngine.build(owner,BuildingKind.CAMP,center)&&state.materials==0,"Confirmation must debit the exact building cost once");
            var camp=state.buildings.get(0);state.materials=1000;
            context.assertTrue(!RtsEngine.build(owner,BuildingKind.CAMP,center)&&state.materials==1000,"Duplicate placement must not double charge");
            for(int i=0;i<5999;i++)RtsEngine.tickConstruction(world,state,camp);
            context.assertTrue(!camp.complete&&camp.cursor<small.blocks.size(),"Camp must take a full five minutes");
            RtsEngine.tickConstruction(world,state,camp);context.assertTrue(camp.workTicks==6000&&!camp.complete,"Five minutes must unlock all blocks, but workers must still place them");finishNearbyFixture(world,state,camp);context.assertTrue(camp.complete,"Workers must finish the available camp blocks");
            context.assertTrue(world.getBlockState(center).isOf(Blocks.OAK_PLANKS),"Builders must place actual schematic blocks");
            context.assertTrue(world.getEntitiesByClass(RaiderEntity.class,camp.box().expand(16),e->RtsActors.belongs(e,camp.id)&&RtsActors.role(e,RtsActors.MILITARY)).size()==3,"Camp completion must spawn a small garrison");
            context.assertTrue(RtsEngine.build(owner,BuildingKind.OUTPOST,center.east(20)),"Outpost job should be accepted");var outpost=state.buildings.get(1);
            context.assertTrue(RtsEngine.buildSpeed(state,outpost)==2,"A completed camp must double nearby construction speed");
            for(int i=0;i<8999;i++)RtsEngine.tickConstruction(world,state,outpost);
            context.assertTrue(!outpost.complete,"Boosted outpost must still take 7.5 minutes");RtsEngine.tickConstruction(world,state,outpost);finishNearbyFixture(world,state,outpost);context.assertTrue(outpost.complete,"Boosted outpost completes after 9,000 real ticks and local block placement");
            context.assertTrue(RtsEngine.build(owner,BuildingKind.BIG_OUTPOST,center.west(20)),"Big outpost job should be accepted");var big=state.buildings.get(2);
            for(int i=0;i<18000;i++)RtsEngine.tickConstruction(world,state,big);
            finishNearbyFixture(world,state,big);context.assertTrue(big.complete&&state.materials==200,"Big outpost must cost 500 and take 15 minutes with camp boost");
            context.assertTrue(RtsEngine.buildSpeed(state,camp)==1,"Camps must not accelerate themselves");
            RtsState loaded=RtsState.load(state.writeNbt(new NbtCompound()));
            context.assertTrue(loaded.materials==200&&loaded.buildings.size()==3&&loaded.buildings.stream().allMatch(b->b.complete),"Currency, schematics and construction progress must persist");
        }finally{cleanup(world,state);owner.discard();set(world,old);}
        context.complete();
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_2",tickLimit=100)
    public void raidPopulationRequirementsAndFreeFallback(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",context.getAbsolutePos(BlockPos.ORIGIN));
        try{
            state.selectedRaid=RaidOption.FREE;context.assertTrue(RtsArmy.canSummon(owner),"Free Raid must work with zero materials and zero population");
            state.materials=25;state.selectedRaid=RaidOption.LESSER;context.assertTrue(!RtsArmy.canSummon(owner),"Paid raids need population as well as materials");
            state.passivePopulation=10;context.assertTrue(RtsArmy.canSummon(owner),"Lesser Raid unlocks at ten population");
            state.selectedRaid=RaidOption.KINGS;state.passivePopulation=100;state.materials=149;
            context.assertTrue(!RtsArmy.canSummon(owner),"King's Raid requires all 150 materials");state.materials=150;
            context.assertTrue(RtsArmy.canSummon(owner),"King's Raid unlocks with sufficient population and currency");
            Raid raid=new Raid(88888,world,owner.getBlockPos());((RtsArmy.ArmyRaid)raid).cataclysm$configureArmy(4,state.population());
            var warrior=EntityType.PILLAGER.create(world);warrior.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND,new net.minecraft.item.ItemStack(Items.CROSSBOW));
            RtsArmy.equip(raid,warrior);context.assertTrue(warrior.getMainHandStack().hasEnchantments()&&warrior.getMaxHealth()>24,"Paid armies must gain actual enchantments and health");
            context.assertTrue(RtsArmy.count(raid,4)>4,"High population King's Raid must contain larger groups");warrior.discard();
            state.materials=0;state.passivePopulation=0;state.selectedRaid=RaidOption.FREE;
            context.assertTrue(RtsArmy.canSummon(owner),"Free Raid must remain available after resources run out");
        }finally{owner.discard();set(world,old);}context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_3",tickLimit=100)
    public void villageVictoryAllowsEveryDeathSource(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        BlockPos center=context.getAbsolutePos(new BlockPos(0,300,320));SeekRaidGameTest.floor(world,center.down(),72);
        var manager=(RaidManagerAccessor)world.getRaidManager();List<Raid> raids=new ArrayList<>();
        BlockPos bed=center.south(2);world.setBlockState(bed,Blocks.RED_BED.getDefaultState().with(BedBlock.PART,BedPart.HEAD));
        var poi=world.getPointOfInterestStorage();poi.add(bed,world.getRegistryManager().get(RegistryKeys.POINT_OF_INTEREST_TYPE).entryOf(PointOfInterestTypes.HOME));
        poi.getPosition(t->t.matchesKey(PointOfInterestTypes.HOME),(t,p)->p.equals(bed),bed,1);poi.tick(()->true);
        try{
            context.assertTrue(world.isNearOccupiedPointOfInterest(center),"Victory fixture must be a real occupied village POI");
            Raid raid=raid(world,center);raids.add(raid);var attacker=EntityType.PILLAGER.create(world);raid.addRaider(1,attacker,center.down(),false);
            var v1=villager(world,center.east(2));var v2=villager(world,center.east(4));var golem=EntityType.IRON_GOLEM.create(world);golem.setPosition(Vec3d.ofBottomCenter(center.west(3)));golem.setAiDisabled(true);world.spawnEntity(golem);
            RtsVillageRewards.start(world,raid);context.assertTrue(state.campaigns.size()==1&&state.campaigns.get(0).victims.size()==3,"Village capture must include every villager and iron golem");
            v1.damage(world.getDamageSources().mobAttack(attacker),1000);v2.damage(world.getDamageSources().mobAttack(attacker),1000);
            for(int i=0;i<6;i++)RtsVillageRewards.tick(world.getServer(),state);
            context.assertTrue(state.materials==0,"Surviving iron golem must prevent victory");golem.damage(world.getDamageSources().mobAttack(attacker),1000);
            for(int i=0;i<6;i++)RtsVillageRewards.tick(world.getServer(),state);
            context.assertTrue(state.materials==150&&state.campaigns.get(0).rewarded,"Clearing every target with the raid must award 150 materials");
            for(int i=0;i<6;i++)RtsVillageRewards.tick(world.getServer(),state);context.assertTrue(state.materials==150,"A village must never award its reward twice");
            state.campaigns.clear();var v3=villager(world,center.east(3));Raid second=raid(world,center);raids.add(second);RtsVillageRewards.start(world,second);
            v3.damage(world.getDamageSources().generic(),1000);
            for(int i=0;i<6;i++)RtsVillageRewards.tick(world.getServer(),state);
            context.assertTrue(state.materials==300&&!state.campaigns.get(0).failed,"Environmental or outsider kills must still allow village victory");
        }finally{for(Raid raid:raids)SeekRaidCommand.stopRaid(world,raid);poi.remove(bed);set(world,old);}context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_4",tickLimit=200)
    public void citizensAlarmAtBellAndPassivePopulationGrowth(TestContext context){
        ServerWorld world=context.getWorld();
        BlockPos center=context.getAbsolutePos(new BlockPos(0,120,400));
        SeekRaidGameTest.floor(world,center.down(),24);
        // A forced chunk can contain the bell blocks before its residents appear in entity queries.
        SeekRaidGameTest.whenArenaReady(context,center,24,()->{
            var old=RtsState.get(world.getServer());var state=new RtsState();set(world,state);
            int growth=RtsConfig.INSTANCE.populationGrowthTicks;RtsConfig.INSTANCE.populationGrowthTicks=20;
            var bell=center.west(2);var oldBell=world.getBlockState(bell);
            var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center);
            var enemy=SeekRaidGameTest.player(world,UUID.randomUUID(),"Invader",center.east(5));
            Runnable finish=()->{cleanup(world,state);owner.discard();enemy.discard();world.setBlockState(bell,oldBell);
                RtsConfig.INSTANCE.populationGrowthTicks=growth;set(world,old);};
            try{
                SeekRaidGameTest.equipBook(owner);
                context.assertTrue(RtsEngine.selectArea(owner,center.add(-8,-1,-8),center.add(8,-1,8)),"Commander must be able to select a citizen area");
                var area=state.areas.get(0);
                // Fix the head count for the 50% mobilization check. Random resident populations have separate tests.
                area.nextSpawn=Long.MAX_VALUE;
                world.setBlockState(bell,Blocks.BELL.getDefaultState());
                context.assertTrue(world.getBlockEntity(bell) instanceof net.minecraft.block.entity.BellBlockEntity,
                        "The alarm fixture needs a loaded standing bell on the stone floor");
                var guard=RtsActors.spawn(world,center.add(-8,-1,0),RtsActors.GUARD,area.id);
                context.assertTrue(guard!=null && world.getEntity(guard.getUuid())==guard && guard.squaredDistanceTo(bell.toCenterPos())>9,
                        "The designated guard must be tracked and must actually walk to ring the bell");guard.setOnGround(true);
                List<RaiderEntity> civilians=new ArrayList<>();
                for(int i=0;i<4;i++){var mob=RtsActors.spawn(world,center.add(i,-1,2),RtsActors.CITIZEN,area.id);
                    context.assertTrue(mob!=null && world.getEntity(mob.getUuid())==mob,"Every civilian must be entity-tracked before the attack");
                    mob.setOnGround(true);civilians.add(mob);}
                context.assertTrue(RtsActors.residents(world,area).size()==5 && civilians.stream().allMatch(c->c.getMainHandStack().isEmpty()&&c.getTarget()==null),
                        "One guard and four peaceful unarmed citizens must inhabit the settlement");
                enemy.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);enemy.setHealth(1000);
                context.assertTrue(world.spawnEntity(enemy) && RtsActors.validThreat(enemy),"The attacking player must be an eligible invader");
                context.assertTrue(civilians.get(0).damage(world.getDamageSources().playerAttack(enemy),1),"The invader must land a real hit on a citizen");
                context.assertTrue(bell.equals(area.bell)&&guard.getUuid().equals(area.messenger)&&!area.bellRung&&area.militia.isEmpty(),
                        "The attacked citizen must send the guard to the reachable bell before anyone mobilizes");
                context.waitAndRun(80,()->{
                    try{
                        context.assertTrue(area.bellRung&&area.messenger==null&&area.militia.size()==2,"Guard must ring the bell and mobilize exactly half of four civilians");
                        context.assertTrue(civilians.stream().filter(c->RtsActors.role(c,RtsActors.MILITIA)&&c.getMainHandStack().isOf(Items.IRON_SWORD)).count()==2,"Mobilized civilians must visibly equip swords");
                        context.assertTrue(civilians.stream().filter(c->!RtsActors.role(c,RtsActors.MILITIA)).allMatch(c->c.getMainHandStack().isEmpty()),"The other half must remain unarmed");
                        context.assertTrue(state.passivePopulation>0,"Settlements must grow population over elapsed server time");
                        context.assertTrue(RtsActors.residents(world,area).stream().noneMatch(c->c.getCommandTags().contains("cataclysm_raid_firestarter")||c.getCommandTags().contains("cataclysm_raid_bomber")),"Settlements must never spawn pyromaniacs or TNT pillagers");
                        context.complete();
                    }finally{finish.run();}
                });
            }catch(Throwable failure){finish.run();throw failure;}
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_5",tickLimit=100)
    public void buildingEffectsOnlyReachAllies(TestContext context){
        ServerWorld world=context.getWorld();BlockPos center=context.getAbsolutePos(new BlockPos(0,220,500));SeekRaidGameTest.floor(world,center.down(),8);
        SeekRaidGameTest.whenArenaReady(context,center,8,()->{
        var members=world.getServer().getOverworld().getPersistentStateManager().getOrCreate(
                parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState::fromNbt,
                parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState::new,"cataclysm_pillager_plus");
        NbtCompound previous=members.writeNbt(new NbtCompound());List<LivingEntity> entities=new ArrayList<>();
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center);
        SeekRaidGameTest.equipBook(owner);
        var ally=SeekRaidGameTest.player(world,UUID.randomUUID(),"Ally",center.east());
        var enemy=SeekRaidGameTest.player(world,UUID.randomUUID(),"Enemy",center.west());
        var pillager=EntityType.PILLAGER.create(world);pillager.setPosition(center.toCenterPos());
        var cow=EntityType.COW.create(world);cow.setPosition(center.toCenterPos());
        pillager.setPersistent();cow.setPersistent();pillager.setAiDisabled(true);cow.setAiDisabled(true);
        entities.addAll(List.of(owner,ally,enemy,pillager,cow));entities.forEach(world::spawnEntity);
        context.waitAndRun(5,()->{try{
            members.setMembers(Set.of(ally.getUuid()));
            for(BuildingKind kind:BuildingKind.values()){
                var building=new RtsState.Construction();building.kind=kind;building.origin=center;
                building.template=new RtsTemplate("Aura",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.STONE.getDefaultState())));
                RtsEngine.applyEffects(world,building);
            }
            for(var entity:List.of(owner,ally,pillager))for(var effect:List.of(net.minecraft.entity.effect.StatusEffects.HASTE,net.minecraft.entity.effect.StatusEffects.STRENGTH,net.minecraft.entity.effect.StatusEffects.REGENERATION))
                context.assertTrue(entity.hasStatusEffect(effect)&&entity.getStatusEffect(effect).getAmplifier()==0,"Missing level I "+effect.getTranslationKey()+" for "+entity.getName().getString()+"; effects="+entity.getStatusEffects()+"; removed="+entity.isRemoved());
            context.assertTrue(enemy.getStatusEffects().isEmpty()&&cow.getStatusEffects().isEmpty(),"Strangers and unrelated mobs must not receive building effects");
        }finally{entities.forEach(Entity::discard);world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_pillager_plus",parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState.fromNbt(previous));}
        context.complete();});
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_worker_migration",tickLimit=100)
    public void oldConstructionGetsWorkersAndKeepsProgress(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        BlockPos center=context.getAbsolutePos(new BlockPos(0,180,1250));SeekRaidGameTest.floor(world,center.down(),20);
        SeekRaidGameTest.whenArenaReady(context,center,16,()->{
        var template=new RtsTemplate("Migration",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.STONE.getDefaultState()),new RtsTemplate.Entry(new BlockPos(1,0,0),Blocks.STONE.getDefaultState()),new RtsTemplate.Entry(new BlockPos(2,0,0),Blocks.STONE.getDefaultState())));
        var job=new RtsState.Construction();job.kind=BuildingKind.BIG_OUTPOST;job.dimension=RtsEngine.dimension(world);job.origin=center;job.template=template;job.cursor=1;
        NbtCompound legacy=job.save();legacy.remove("Placed");legacy.remove("WorkersIssued");var restored=RtsState.Construction.load(legacy);state.buildings.add(restored);
        world.setBlockState(center,Blocks.STONE.getDefaultState());
        for(int i=0;i<4;i++)RtsActors.spawn(world,center.add(i,-1,-2),RtsActors.BUILDER,restored.id);
        try{
            RtsBuilders.recruit(world,state,restored);
            var crew=world.getEntitiesByClass(RaiderEntity.class,restored.box().expand(16),e->RtsActors.belongs(e,restored.id));
            context.assertTrue(crew.size()==6&&restored.workersIssued==6,"Existing big outposts must fill their six-worker roster: crew="+crew.size()+" issued="+restored.workersIssued);
            context.assertTrue(restored.placed.get(0)&&restored.placed.cardinality()==1,"Old sequential block progress must migrate safely");
            RtsEngine.tickConstruction(world,state,restored);context.assertTrue(world.getEntitiesByClass(RaiderEntity.class,restored.box().expand(16),e->RtsActors.belongs(e,restored.id)).size()==6,"Loading must not repeatedly duplicate workers");
            crew.get(0).discard();RtsEngine.tickConstruction(world,state,restored);
            context.assertTrue(world.getEntitiesByClass(RaiderEntity.class,restored.box().expand(16),e->RtsActors.belongs(e,restored.id)).size()==5,"Killed workers must not be endlessly replaced");
            restored.placed.clear();restored.placed.set(2);restored.cursor=1;BlockPos scaffold=center.west(4);restored.scaffolding.add(scaffold.asLong());
            var reloaded=RtsState.Construction.load(restored.save());context.assertTrue(reloaded.placed.get(2)&&!reloaded.placed.get(0)&&reloaded.scaffolding.contains(scaffold.asLong()),"Parallel placement progress and temporary scaffolding must survive a restart");
            RtsBuilders.retireScaffolding(state,restored);var saved=RtsState.load(state.writeNbt(new NbtCompound()));
            context.assertTrue(saved.scaffoldCleanup.get(restored.dimension).contains(scaffold.asLong()),"Deferred scaffold cleanup must persist for unloaded chunks");
        }finally{cleanup(world,state);set(world,old);}context.complete();
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_vanilla_workers",tickLimit=36500)
    public void workersFinishVanillaOutpost(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);RtsDefaults.ensure(world,state);
        var template=state.templates.get(BuildingKind.OUTPOST);context.assertTrue(template.buildOrder.floors.size()>=4,"Vanilla outpost storeys must be detected: "+template.buildOrder.floors);BlockPos center=context.getAbsolutePos(new BlockPos(0,200,1100));
        SeekRaidGameTest.floor(world,center.down(),40);
        for(BlockPos p:BlockPos.iterate(center.add(-5,0,-5),center.add(template.width+5,template.height+5,template.length+5)))world.setBlockState(p,Blocks.AIR.getDefaultState());
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center.west(5));SeekRaidGameTest.equipBook(owner);world.spawnEntity(owner);
        state.materials=300;context.assertTrue(RtsEngine.build(owner,BuildingKind.OUTPOST,center),"Vanilla outpost site must be accepted");
        var job=state.buildings.get(0);job.workTicks=job.kind.ticks();boolean[] finished={false},temporaryBlocks={false};int[] tick={0};
        context.runAtEveryTick(()->{
            if(finished[0])return;tick[0]++;temporaryBlocks[0]|=!job.scaffolding.isEmpty();
            if(job.complete){finished[0]=true;try{
                context.assertTrue(job.cursor==template.blocks.size()&&job.placed.cardinality()==template.blocks.size(),"Workers must place the entire real vanilla tower");
                context.assertTrue(!temporaryBlocks[0],"The full vanilla tower must be built using only its own stairs and floors");
                for(int i=0;i<100;i++)RtsBuilders.cleanScaffolding(world.getServer(),state);
                context.assertTrue(state.scaffoldCleanup.values().stream().allMatch(Set::isEmpty),"The tower must retain no temporary access blocks");
                for(var entry:template.blocks)context.assertTrue(world.getBlockState(job.origin.add(entry.pos())).isOf(entry.state().getBlock()),"Scaffold cleanup must preserve every real tower block");
                context.complete();
            }finally{cleanup(world,state);owner.discard();set(world,old);}}
            else if(tick[0]>=36000){finished[0]=true;cleanup(world,state);owner.discard();set(world,old);context.throwGameTestException("Vanilla tower construction stalled: "+job.cursor+"/"+template.blocks.size()+" first pending="+job.placed.nextClearBit(0));}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_workers",tickLimit=2400)
    public void buildersWalkLookPlaceAndClimb(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        BlockPos center=context.getAbsolutePos(new BlockPos(0,190,950));SeekRaidGameTest.floor(world,center.down(),40);
        for(BlockPos p:BlockPos.iterate(center.add(-5,0,-5),center.add(28,18,18)))world.setBlockState(p,Blocks.AIR.getDefaultState());
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center.west(5));SeekRaidGameTest.equipBook(owner);world.spawnEntity(owner);
        List<RtsTemplate.Entry> blocks=new ArrayList<>();
        for(int x=0;x<=18;x+=2)blocks.add(new RtsTemplate.Entry(new BlockPos(x,0,0),(x%4==0?Blocks.STONE:Blocks.OAK_PLANKS).getDefaultState()));
        for(int y=0;y<=10;y++)blocks.add(new RtsTemplate.Entry(new BlockPos(18,y,y+1),Blocks.OAK_STAIRS.getDefaultState().with(StairsBlock.FACING,net.minecraft.util.math.Direction.SOUTH)));
        for(int x=16;x<=20;x++)for(int z=12;z<=14;z++)blocks.add(new RtsTemplate.Entry(new BlockPos(x,10,z),Blocks.SPRUCE_PLANKS.getDefaultState()));
        blocks.add(new RtsTemplate.Entry(new BlockPos(18,12,14),Blocks.STONE_BRICKS.getDefaultState()));
        state.templates.put(BuildingKind.OUTPOST,new RtsTemplate("Walking and climbing",blocks));state.materials=300;
        context.assertTrue(RtsEngine.build(owner,BuildingKind.OUTPOST,center),"Physical construction must start");var job=state.buildings.get(0);job.workTicks=job.kind.ticks();
        var workers=world.getEntitiesByClass(RaiderEntity.class,job.box().expand(32),e->RtsActors.belongs(e,job.id)&&RtsActors.role(e,RtsActors.BUILDER));
        context.assertTrue(workers.size()==5,"Outposts must start with five workers even for small schematics");
        Map<UUID,Vec3d> start=new HashMap<>();for(var worker:workers){worker.setOnGround(true);start.put(worker.getUuid(),worker.getPos());}
        BitSet observed=new BitSet();boolean[] moved={false},finished={false};int[] ticks={0};
        context.runAtEveryTick(()->{
            if(finished[0])return;ticks[0]++;try {
            for(var worker:RtsBuilders.crew(world,job))if(!start.containsKey(worker.getUuid())){workers.add(worker);start.put(worker.getUuid(),worker.getPos());}
            for(var worker:workers)if(worker.getY()>center.getY()+5)moved[0]=true;
            context.assertTrue(job.scaffolding.isEmpty(),"Builders must never generate temporary oak planks");
            for(int i=job.placed.nextSetBit(0);i>=0;i=job.placed.nextSetBit(i+1))if(!observed.get(i)){
                BlockPos target=job.origin.add(job.template.blocks.get(i).pos());var expectedItem=job.template.blocks.get(i).state().getBlock().asItem();
                context.assertTrue(workers.stream().anyMatch(w->w.getMainHandStack().isOf(expectedItem)&&w.getEyePos().squaredDistanceTo(target.toCenterPos())<(RtsBuilders.REACH+0.35)*(RtsBuilders.REACH+0.35)&&Vec3d.fromPolar(w.getPitch(),w.headYaw).dotProduct(target.toCenterPos().subtract(w.getEyePos()).normalize())>0.7),"Every placed block needs a nearby worker facing it and holding that exact block item");observed.set(i);
            }
            for(var assignment:job.assignments.entrySet()){
                var worker=workers.stream().filter(w->w.getUuid().equals(assignment.getValue())).findFirst().orElseThrow();
                context.assertTrue(worker.getMainHandStack().isOf(job.template.blocks.get(assignment.getKey()).state().getBlock().asItem()),"Workers must hold their assigned block before placing it");
            }
            if(job.complete){
                finished[0]=true;
                try{context.assertTrue(moved[0],"Builders must climb the actual schematic stairs for upper-floor work");
                    for(var e:job.template.blocks)context.assertTrue(world.getBlockState(job.origin.add(e.pos())).equals(e.state()),"Every requested block must be placed");
                    for(int cleanupTick=0;cleanupTick<100;cleanupTick++)RtsBuilders.cleanScaffolding(world.getServer(),state);context.assertTrue(state.scaffoldCleanup.values().stream().allMatch(Set::isEmpty),"Completed construction must clean its temporary scaffolding");context.complete();
                }finally{cleanup(world,state);owner.discard();set(world,old);}
            }else if(ticks[0]>=2300){finished[0]=true;cleanup(world,state);owner.discard();set(world,old);context.throwGameTestException("Builders did not finish walking/climbing fixture: "+job.cursor+"/"+job.template.blocks.size()+"; placed="+job.placed+"; workers="+workers.stream().map(w->w.getUuid()+" at "+w.getPos().subtract(center.toCenterPos())+" health="+w.getHealth()+" held="+w.getMainHandStack()+" removed="+w.isRemoved()).toList()+"; assignments="+job.assignments);}
            }catch(RuntimeException failure){finished[0]=true;cleanup(world,state);owner.discard();set(world,old);throw failure;}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_access_priority",tickLimit=100)
    public void floorsFirstAndPlacementThroughWalls(TestContext context) {
        var world=context.getWorld();var old=RtsState.get(world.getServer());var state=new RtsState();set(world,state);
        var center=context.getAbsolutePos(new BlockPos(0,180,1400));SeekRaidGameTest.floor(world,center.down(),16);
        var job=new RtsState.Construction();job.origin=center;job.dimension=RtsEngine.dimension(world);job.kind=BuildingKind.OUTPOST;
        job.template=new RtsTemplate("Access priority",List.of(
                new RtsTemplate.Entry(new BlockPos(0,1,0),Blocks.GOLD_BLOCK.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(0,0,2),Blocks.SPRUCE_PLANKS.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(1,0,2),Blocks.SPRUCE_PLANKS.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(2,0,2),Blocks.SPRUCE_PLANKS.getDefaultState())));
        job.workTicks=job.kind.ticks();state.buildings.add(job);
        var worker=RtsActors.spawn(world,center.add(0,-1,-3),RtsActors.BUILDER,job.id);job.workersIssued=1;
        worker.setPosition(Vec3d.ofBottomCenter(center.add(0,0,-3)));
        for(int x=-2;x<=3;x++)for(int y=0;y<4;y++)world.setBlockState(center.add(x,y,1),Blocks.STONE.getDefaultState());
        var goal=new RtsBuilders.Work(worker);goal.canStart();goal.start();
        try {
            boolean first=false;
            for(int tick=0;tick<120&&job.cursor<job.template.blocks.size();tick++) {
                goal.tick();worker.getLookControl().tick();
                if(!first&&job.cursor>0){first=true;context.assertTrue(world.getBlockState(center.up()).isAir(),"Actual floors must be placed before decorative blocks");}
            }
            context.assertTrue(job.cursor==4,"Workers must place real floors through an intervening stone wall, within increased reach");
            context.assertTrue(job.scaffolding.isEmpty(),"No temporary platforms may be generated");
            context.assertTrue(world.getBlockState(center.add(0,0,1)).isOf(Blocks.STONE),"Placement through a wall must preserve the wall");
        } finally {goal.stop();cleanup(world,state);set(world,old);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_timeskip",tickLimit=100)
    public void timeSkipAdvancesConstructionAndPopulationSafely(TestContext context) throws Exception {
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        BlockPos center=context.getAbsolutePos(new BlockPos(0,220,800));SeekRaidGameTest.floor(world,center.down(),40);
        context.waitAndRun(5,()->{
            try{timeSkipAssertions(context,world,old,state,center);}
            catch(Exception failure){throw new RuntimeException(failure);}
        });
    }
    private static void timeSkipAssertions(TestContext context,ServerWorld world,RtsState old,RtsState state,BlockPos center) throws Exception {
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",center.west(4));SeekRaidGameTest.equipBook(owner);
        var stranger=SeekRaidGameTest.player(world,UUID.randomUUID(),"Rafiu9",center);
        var dispatcher=world.getServer().getCommandManager().getDispatcher();var source=owner.getCommandSource().withLevel(0);
        long worldTime=world.getTime(),dayTime=world.getTimeOfDay();
        try {
            boolean denied=false;try{dispatcher.execute("illagerrts timeskip",stranger.getCommandSource().withLevel(0));}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){denied=true;}
            context.assertTrue(denied,"Only the owner or an operator may skip RTS time");
            dispatcher.execute("illagerrts timeskip 1",source);
            context.assertTrue(state.passivePopulation==0,"Time skip must not grow population without a settlement or completed building");
            List<RtsTemplate.Entry> blocks=new ArrayList<>();for(int x=0;x<3;x++)for(int y=0;y<1;y++)for(int z=0;z<1;z++)blocks.add(new RtsTemplate.Entry(new BlockPos(x,y,z),Blocks.OAK_PLANKS.getDefaultState()));
            var template=new RtsTemplate("Time skip fixture",blocks);for(var kind:BuildingKind.values())state.templates.put(kind,template);
            state.materials=BuildingKind.CAMP.cost+BuildingKind.OUTPOST.cost+BuildingKind.BIG_OUTPOST.cost;
            context.assertTrue(RtsEngine.build(owner,BuildingKind.CAMP,center)&&RtsEngine.build(owner,BuildingKind.OUTPOST,center.east(20))&&RtsEngine.build(owner,BuildingKind.BIG_OUTPOST,center.west(20)),"All three construction fixtures must start");
            RtsEngine.selectArea(owner,center.add(0,-1,15),center.add(3,-1,18));state.growthTicks=1200;
            var camp=state.buildings.get(0);var outpost=state.buildings.get(1);var big=state.buildings.get(2);
            context.assertTrue(dispatcher.execute("illagerrts timeskip 1",source)==1&&camp.workTicks==1200&&outpost.workTicks==1200,"One minute must advance 1,200 construction ticks");
            context.assertTrue(state.passivePopulation==1&&state.growthTicks==0,"Population skip must include partially elapsed growth time");
            world.setBlockState(center,Blocks.BEDROCK.getDefaultState());finishNearbyFixture(world,state,camp);
            context.assertTrue(!camp.complete&&camp.cursor==0&&world.getBlockState(center).isOf(Blocks.BEDROCK),"Time skip must not override construction obstructions");
            world.setBlockState(center,Blocks.AIR.getDefaultState());camp.retryAfter.clear();dispatcher.execute("illagerrts timeskip 5",source);
            RtsEngine.tickConstruction(world,state,camp);
            context.assertTrue(camp.cursor==0&&!camp.complete,"Time skip must never place blocks without a nearby worker");
            finishNearbyFixture(world,state,camp);
            context.assertTrue(camp.complete&&camp.cursor==3,"Skipped camp must finish placing its complete template");
            int before=outpost.workTicks;dispatcher.execute("illagerrts timeskip 1",source);
            context.assertTrue(outpost.workTicks==before+2400,"Time skip must apply the current completed camp speed bonus");
            context.assertTrue(dispatcher.execute("illagerrts timeskip",source)==30,"Default skip must advance thirty minutes");
            var saved=RtsState.load(state.writeNbt(new NbtCompound()));
            context.assertTrue(saved.buildings.get(1).workTicks==BuildingKind.OUTPOST.ticks()&&!saved.buildings.get(1).complete,"Skipped progress must persist without falsely completing unplaced buildings");
            finishNearbyFixture(world,state,outpost);finishNearbyFixture(world,state,big);
            context.assertTrue(outpost.complete&&big.complete&&state.materials==0&&state.campaigns.isEmpty(),"Time skip must complete buildings without charging again or inventing raid rewards");
            context.assertTrue(world.getTime()==worldTime&&world.getTimeOfDay()==dayTime,"RTS time skip must not change the world's clocks");
            dispatcher.execute("illagerrts timeskip 1440",source);
            context.assertTrue(state.passivePopulation==RtsConfig.INSTANCE.maxPassivePopulation,"Large skips must respect the passive population cap");
            for(String value:List.of("0","-1","1441")){denied=false;try{dispatcher.execute("illagerrts timeskip "+value,source);}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){denied=true;}context.assertTrue(denied,"Skip duration must be between one minute and one day");}
        } finally {cleanup(world,state);owner.discard();stranger.discard();set(world,old);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_commands",tickLimit=100)
    public void resourceCommandsRequirePermissionAndPersist(TestContext context) throws Exception {
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",context.getAbsolutePos(BlockPos.ORIGIN));
        SeekRaidGameTest.equipBook(owner);
        var stranger=SeekRaidGameTest.player(world,UUID.randomUUID(),"Rafiu9",context.getAbsolutePos(BlockPos.ORIGIN));
        var dispatcher=world.getServer().getCommandManager().getDispatcher();var source=owner.getCommandSource().withLevel(0);
        try {
            for(String command:List.of("illagerrts materials add 500","illagerrts population add 50")){
                boolean denied=false;try{dispatcher.execute(command,stranger.getCommandSource().withLevel(0));}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){denied=true;}
                context.assertTrue(denied&&state.materials==0&&state.population()==0,"A matching username must not grant command access");
            }
            context.assertTrue(dispatcher.execute("illagerrts materials add 500",source)==500&&state.materials==500,"The book wearer must grant materials without OP");
            int before=state.population();
            context.assertTrue(dispatcher.execute("illagerrts population add 50",source)==50&&state.population()==before+50,"Population command must add to the existing population");
            context.assertTrue(state.passivePopulation==0&&state.grantedPopulation==50,"Command population must not consume passive growth");
            var saved=state.writeNbt(new NbtCompound());var loaded=RtsState.load(saved);
            context.assertTrue(loaded.materials==500&&loaded.grantedPopulation==50&&loaded.population()==state.population(),"Granted resources must survive saving");
            saved.remove("GrantedPopulation");context.assertTrue(RtsState.load(saved).grantedPopulation==0,"Older saves must remain compatible");
            for(String command:List.of("illagerrts materials add -1","illagerrts population add 0")){
                boolean denied=false;try{dispatcher.execute(command,source);}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){denied=true;}
                context.assertTrue(denied,"Only positive resource amounts are accepted");
            }
            int remaining=RtsConfig.INSTANCE.maxPopulation-state.population();
            context.assertTrue(dispatcher.execute("illagerrts population add 2147483647",source)==remaining&&state.population()==RtsConfig.INSTANCE.maxPopulation,"Population grants must respect the configured cap");
            context.assertTrue(dispatcher.execute("illagerrts population add 1",source)==0,"Grant at the cap must not add hidden population");
            context.assertTrue(dispatcher.execute("illagerrts materials add 2147483647",source)==0&&state.materials==500,"An overflowing material grant must leave the balance unchanged");
            context.assertTrue(dispatcher.execute("illagerrts materials add 25",stranger.getCommandSource().withLevel(2))==25&&state.materials==525,"Server operators must be able to administer the kingdom");
        } finally {owner.discard();stranger.discard();set(world,old);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_merge",tickLimit=100)
    public void overlappingSettlementsMergeWithoutDoubleCounting(TestContext context){
        BlockPos ground=context.getAbsolutePos(new BlockPos(0,180,700));
        SeekRaidGameTest.floor(context.getWorld(),ground,32);
        SeekRaidGameTest.whenArenaReady(context,ground,32,()->exerciseSettlementMerge(context,ground));
    }
    private static void exerciseSettlementMerge(TestContext context,BlockPos ground){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        var owner=SeekRaidGameTest.player(world,UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"),"Rafiu9",ground.west(4).up());SeekRaidGameTest.equipBook(owner);
        List<Entity> actors=new ArrayList<>();
        try{
            context.assertTrue(RtsEngine.selectArea(owner,ground,ground.add(7,0,7)),"First settlement must be accepted");
            var first=state.areas.get(0);var citizen=RtsActors.spawn(world,ground.add(2,0,2),RtsActors.CITIZEN,first.id);actors.add(citizen);
            context.assertTrue(RtsEngine.selectArea(owner,ground.add(16,0,0),ground.add(23,0,7)),"Separate settlement must be accepted");
            var second=state.areas.get(1);var guard=RtsActors.spawn(world,ground.add(18,0,2),RtsActors.GUARD,second.id);actors.add(guard);
            second.alarmUntil=world.getTime()+1000;second.threat=UUID.randomUUID();second.militia.add(citizen.getUuid());second.nextSpawn=world.getTime()+100;
            NbtCompound savedGuard=new NbtCompound();guard.writeNbt(savedGuard);
            context.assertTrue(RtsEngine.selectArea(owner,ground.add(6,0,4),ground.add(17,0,11)),"A connecting selection must merge both settlements");
            var merged=state.areas.get(0);
            context.assertTrue(state.areas.size()==1&&merged.size()==208,"Overlap must count as one settlement and 208 unique ground blocks");
            context.assertTrue(RtsActors.area(citizen)==merged&&RtsActors.area(guard)==merged&&!citizen.isRemoved()&&!guard.isRemoved(),"Existing citizens and guards must retain their settlement");
            context.assertTrue(second.threat.equals(merged.threat)&&merged.militia.contains(citizen.getUuid())&&merged.alarmUntil==second.alarmUntil,"Merge must preserve active alarm state");
            context.assertTrue(!merged.contains(ground.add(10,1,1).toCenterPos()),"Unselected gaps must not become settlement land");
            for(int i=0;i<200;i++)context.assertTrue(merged.contains(merged.randomGround(world.random).up().toCenterPos()),"Spawns must stay inside the selected footprint");
            context.assertTrue(RtsEngine.selectArea(owner,ground.add(6,0,4),ground.add(17,0,11))&&state.areas.size()==1&&state.areas.get(0).size()==208,"Repeated selections must not inflate area or population");
            context.assertTrue(RtsEngine.selectArea(owner,ground.add(8,0,0),ground.add(15,0,3))&&state.areas.size()==2,"An empty corner must remain available for a separate settlement");
            var loaded=RtsState.load(state.writeNbt(new NbtCompound()));set(world,loaded);
            var restoredArea=loaded.areas.stream().filter(a->a.matches(second.id)).findFirst().orElseThrow();
            context.assertTrue(restoredArea.size()==208&&restoredArea.matches(first.id),"Footprints and old settlement IDs must survive saving");
            guard.discard();var restoredGuard=EntityType.PILLAGER.create(world);restoredGuard.readNbt(savedGuard);actors.add(restoredGuard);
            context.assertTrue(world.spawnEntity(restoredGuard)&&world.getEntity(restoredGuard.getUuid())==restoredGuard
                            &&world.getEntity(citizen.getUuid())==citizen,
                    "Both original resident IDs must refer to loaded entities before removing the merged settlement");
            context.assertTrue(!restoredGuard.isRemoved()&&RtsActors.area(restoredGuard)==restoredArea,"Residents from unloaded chunks must rejoin the merged settlement");
            while(loaded.areas.size()<8){var a=new RtsState.Settlement();a.dimension=RtsEngine.dimension(world);a.min=ground.add(1000+loaded.areas.size()*16,0,0);a.max=a.min.add(3,0,3);loaded.areas.add(a);}
            context.assertTrue(RtsEngine.selectArea(owner,ground,ground.add(7,0,7))&&loaded.areas.size()==8,"Existing settlements must remain expandable at the settlement limit");
            context.assertTrue(!RtsEngine.selectArea(owner,ground.add(-16,0,-16),ground.add(-13,0,-13)),"A ninth separate settlement must still be rejected");
            RtsEngine.removeArea(owner,restoredArea.id);
            context.assertTrue(citizen.isRemoved()&&restoredGuard.isRemoved(),"Removing the merged settlement must remove residents with either original ID");
        }finally{actors.stream().filter(Objects::nonNull).forEach(Entity::discard);owner.discard();set(world,old);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_6",tickLimit=100)
    public void raidFireCreditsOnlyItsOwnVictims(TestContext context){
        ServerWorld world=context.getWorld();RtsState old=RtsState.get(world.getServer()),state=new RtsState();set(world,state);
        BlockPos center=context.getAbsolutePos(new BlockPos(0,220,600));SeekRaidGameTest.floor(world,center.down(),8);
        Raid raid=raid(world,center);var campaign=new RtsState.Campaign();campaign.raidId=raid.getRaidId();campaign.dimension=RtsEngine.dimension(world);campaign.center=center;campaign.radius=8;state.campaigns.add(campaign);
        var owned=villager(world,center);var unrelated=villager(world,center.east(5));campaign.victims.add(owned.getUuid());campaign.victims.add(unrelated.getUuid());
        try{
            world.setBlockState(center,Blocks.FIRE.getDefaultState());RtsVillageRewards.noteFire(world,center,raid.getRaidId());
            owned.damage(world.getDamageSources().inFire(),1000);
            context.assertTrue(campaign.killed.contains(owned.getUuid())&&!campaign.failed,"Raid-placed fire must credit the raid's victim");
            world.setBlockState(center.east(5),Blocks.FIRE.getDefaultState());unrelated.damage(world.getDamageSources().inFire(),1000);
            context.assertTrue(!campaign.failed&&campaign.killed.contains(unrelated.getUuid()),"All death sources must count toward clearing the village");
        }finally{owned.discard();unrelated.discard();SeekRaidCommand.stopRaid(world,raid);set(world,old);}
        context.complete();
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rts_sentry", tickLimit = 200)
    public void defenseAreaHoldsPostsAndFiresOnlyAtThreats(TestContext context) {
        var world = context.getWorld();
        var ground = context.getAbsolutePos(new BlockPos(0, 170, 9350));
        SeekRaidGameTest.floor(world, ground, 32);
        SeekRaidGameTest.whenArenaReady(context, ground, 32, () -> {
            var previous = RtsState.get(world.getServer());
            var state = new RtsState();
            set(world, state);
            var owner = SeekRaidGameTest.player(world, UUID.randomUUID(), "PostOwner", ground.up());
            var outsider = SeekRaidGameTest.player(world, UUID.randomUUID(), "PostIntruder", ground.up());
            var actors = new ArrayList<Entity>(List.of(owner, outsider));
            Runnable finish = () -> {
                actors.forEach(Entity::discard);
                cleanup(world, RtsState.get(world.getServer()));
                set(world, previous);
            };
            try {
                SeekRaidGameTest.equipBook(owner);
                var corner = ground.add(7, 0, 7);
                context.assertTrue(!RtsEngine.selectArea(outsider, ground, corner, true), "A stranger cannot create a post");
                context.assertTrue(RtsEngine.selectArea(owner, ground, corner), "Civilian area must be valid");
                state.areas.get(0).nextSpawn = Long.MAX_VALUE;
                context.assertTrue(RtsEngine.selectArea(owner, ground, corner, true), "Defense may overlay civilian land");
                for (int i = 0; i < 4; i++) {
                    state.areas.get(1).nextSpawn = 0;
                    RtsActors.tickSettlements(world.getServer(), state);
                }
                context.assertTrue(RtsEngine.selectArea(owner, ground.east(4), corner.east(4), true), "Defense can expand");
                var loaded = RtsState.load(state.writeNbt(new NbtCompound()));
                set(world, loaded);
                var zone = loaded.areas.get(1);
                var guards = RtsActors.residents(world, zone);
                context.assertTrue(loaded.areas.size() == 2 && zone.defense && zone.posts.size() == 2 && guards.size() == 2
                        && zone.size() == 96 && guards.stream().allMatch(g -> RtsActors.role(g, RtsActors.SENTRY)),
                        "Merging and saving must keep both posts separate from the civilian settlement");
                var guard = guards.stream().filter(g -> g.getType() == EntityType.PILLAGER).findFirst().orElseThrow();
                var archer = guards.stream().filter(g -> g.getType() == EntityType.ILLUSIONER).findFirst().orElseThrow();
                var post = zone.posts.get(guard.getUuid());
                var enemy = villager(world, post.east(17));
                actors.add(enemy);
                var cow = EntityType.COW.create(world);
                cow.setPosition(Vec3d.ofBottomCenter(post.west(2)));
                cow.setAiDisabled(true);
                world.spawnEntity(cow);
                actors.add(cow);
                var target = new RtsActors.Target(guard);
                target.start();
                context.assertTrue(guard.getTarget() == null && !guard.canTarget(owner) && !guard.canTarget(archer)
                        && !guard.canTarget(cow), "Sentries ignore allies, livestock and distant passersby");
                guard.setAttacker(enemy);
                target.start();
                context.assertTrue(guard.getTarget() == enemy && zone.threat == null, "A sentry returns distant fire without a bell");
                enemy.setPosition(Vec3d.ofBottomCenter(post.east(26)));
                target.tick();
                context.assertTrue(guard.getTarget() == null, "A distant attacker must be dropped");
                guard.setAttacker(null);
                enemy.setPosition(Vec3d.ofBottomCenter(post.east(6)));
                target.start();
                context.assertTrue(guard.getTarget() == enemy, "A nearby enemy must be acquired on sight");
                float health = archer.getHealth();
                archer.damage(world.getDamageSources().mobAttack(guard), 6);
                context.assertTrue(archer.getHealth() == health, "Allied fire cannot damage another guard");
                context.waitAndRun(60, () -> {
                    try {
                        context.assertTrue(enemy.getHealth() < enemy.getMaxHealth(), "Live sentry AI must fire at the intruder");
                        for (var sentry : guards) {
                            var home = Vec3d.ofBottomCenter(zone.posts.get(sentry.getUuid()));
                            context.assertTrue(sentry.getNavigation().isIdle() && sentry.squaredDistanceTo(home) < 1,
                                    "Combat must never lead a sentry away from its post");
                        }
                        RtsEngine.removeArea(owner, zone.id);
                        context.assertTrue(guards.stream().allMatch(Entity::isRemoved) && loaded.areas.size() == 1
                                && !loaded.areas.get(0).defense, "Removing posts must preserve the civilian area");
                        context.complete();
                    } finally {
                        finish.run();
                    }
                });
            } catch (Throwable failure) {
                finish.run();
                throw failure;
            }
        });
    }

    // Direct pacing tests use workers already standing within reach. Walking is tested with live AI separately.
    private static void finishNearbyFixture(ServerWorld world,RtsState state,RtsState.Construction job){
        var workers=world.getEntitiesByClass(RaiderEntity.class,job.box().expand(16),e->RtsActors.belongs(e,job.id)&&RtsActors.role(e,RtsActors.BUILDER));
        if(workers.isEmpty()||workers.size()>job.kind.workers())throw new AssertionError("Incorrect worker count for "+job.kind+": "+workers.size()+" issued="+job.workersIssued+" all="+RtsBuilders.crew(world,job).stream().map(w->w.getPos().toString()).toList());
        var goals=workers.stream().map(RtsBuilders.Work::new).toList();for(var goal:goals)if(goal.canStart())goal.start();
        for(int tick=0;tick<40&&!job.complete;tick++){for(int i=0;i<goals.size();i++){goals.get(i).tick();workers.get(i).getLookControl().tick();}RtsEngine.tickConstruction(world,state,job);}
        goals.forEach(RtsBuilders.Work::stop);
    }
    private static Raid raid(ServerWorld world,BlockPos center){var m=(RaidManagerAccessor)world.getRaidManager();Raid r=new Raid(m.cataclysm$nextRaidId(),world,center);((CommandedRaid)r).cataclysm$setCommander(UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"));m.cataclysm$getRaids().put(r.getRaidId(),r);return r;}
    private static net.minecraft.entity.passive.VillagerEntity villager(ServerWorld world,BlockPos pos){var v=EntityType.VILLAGER.create(world);v.setPosition(Vec3d.ofBottomCenter(pos));v.setAiDisabled(true);v.setPersistent();world.spawnEntity(v);return v;}
    private static void set(ServerWorld world,RtsState state){state.markDirty();world.getServer().getOverworld().getPersistentStateManager().set(STATE,state);}
    private static void cleanup(ServerWorld world,RtsState state){Set<String> ids=new HashSet<>();state.buildings.forEach(b->ids.add(b.id));state.areas.forEach(a->ids.add(a.id));List<Entity> remove=new ArrayList<>();for(Entity e:world.iterateEntities())if(ids.contains(RtsActors.group(e)))remove.add(e);remove.forEach(Entity::discard);}
}
