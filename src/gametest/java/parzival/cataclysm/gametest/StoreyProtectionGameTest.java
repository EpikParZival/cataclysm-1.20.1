package parzival.cataclysm.gametest;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.FireBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.TntEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class StoreyProtectionGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_storey_order",tickLimit=100)
    public void floorsWallsThenNextFloorAndConnectedPlacement(TestContext context) {
        var world=context.getWorld();var origin=context.getAbsolutePos(new BlockPos(0,180,1600));
        SeekRaidGameTest.floor(world,origin.down(),16);
        for(BlockPos p:BlockPos.iterate(origin,origin.add(12,8,8)))world.setBlockState(p,Blocks.AIR.getDefaultState());
        var blocks=new ArrayList<RtsTemplate.Entry>();
        for(int x=0;x<5;x++)for(int z=0;z<5;z++) {
            for(int y:new int[]{0,4})blocks.add(new RtsTemplate.Entry(new BlockPos(x,y,z),Blocks.OAK_PLANKS.getDefaultState()));
            if(x==0||x==4||z==0||z==4)for(int y=1;y<4;y++)blocks.add(new RtsTemplate.Entry(new BlockPos(x,y,z),Blocks.STONE_BRICKS.getDefaultState()));
        }
        var job=new RtsState.Construction();job.origin=origin;job.template=new RtsTemplate("Two storeys",blocks);
        context.assertTrue(job.template.buildOrder.floors.equals(List.of(0,4)),"Real floor planes must be detected");
        while(job.cursor<blocks.size()) {
            var available=job.template.buildOrder.available(world,job);
            context.assertTrue(!available.isEmpty(),"Connected storey must always have a next block");
            int index=available.length()-1;var entry=job.template.blocks.get(index);int y=entry.pos().getY();
            if(y>0)context.assertTrue(job.cursor>=25,"Ground floor must finish before any walls");
            if(y==4)context.assertTrue(job.cursor>=73,"All lower walls must finish before the next floor");
            BlockPos target=origin.add(entry.pos());boolean attached=false;
            for(Direction d:Direction.values())if(!world.getBlockState(target.offset(d)).isAir())attached=true;
            context.assertTrue(attached,"Connected schematics must never place floating blocks");
            world.setBlockState(target,entry.state());job.placed.set(index);job.cursor++;
        }
        var floating=new RtsState.Construction();floating.origin=origin.east(8);
        floating.template=new RtsTemplate("Disconnected ornament",List.of(
                new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.STONE.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(0,3,0),Blocks.GLASS.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(1,3,0),Blocks.GLASS.getDefaultState()),
                new RtsTemplate.Entry(new BlockPos(2,3,0),Blocks.GLASS.getDefaultState())));
        world.setBlockState(floating.origin,Blocks.STONE.getDefaultState());floating.placed.set(0);floating.cursor=1;
        var choices=floating.template.buildOrder.available(world,floating);
        context.assertTrue(choices.cardinality()==1&&choices.get(1),"Only one seed may float for a genuinely disconnected component");
        world.setBlockState(floating.origin.up(3),Blocks.GLASS.getDefaultState());floating.placed.set(1);
        choices=floating.template.buildOrder.available(world,floating);
        context.assertTrue(choices.cardinality()==1&&choices.get(2),"Remaining ornament blocks must connect to the seed");
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_raid_protection",tickLimit=100)
    public void sabotageBlastTargetsAndMergedFootprintsProtected(TestContext context) {
        var world=context.getWorld();var old=RtsState.get(world.getServer());var state=new RtsState();set(world,state);
        var origin=context.getAbsolutePos(new BlockPos(0,180,1700));SeekRaidGameTest.floor(world,origin.down(),24);
        var area=new RtsState.Settlement();area.dimension=RtsEngine.dimension(world);area.min=origin;area.max=origin.add(4,0,4);
        area.regions.add(new RtsState.Settlement.GroundRegion(origin,origin.add(4,0,1)));
        area.regions.add(new RtsState.Settlement.GroundRegion(origin,origin.add(1,0,4)));state.areas.add(area);
        var job=new RtsState.Construction();job.origin=origin.east(10);job.dimension=area.dimension;job.kind=BuildingKind.OUTPOST;
        job.template=new RtsTemplate("Protected schematic",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.GLASS.getDefaultState())));state.buildings.add(job);
        var mob=EntityType.PILLAGER.create(world);mob.setPosition(Vec3d.ofBottomCenter(origin.west(2)));
        mob.addCommandTag(SeekHornRaid.RAIDER_TAG);mob.addCommandTag(SeekHornRaid.BOMBER_TAG);world.spawnEntity(mob);
        var villager=EntityType.VILLAGER.create(world);villager.setPosition(Vec3d.ofBottomCenter(origin));world.spawnEntity(villager);
        try {
            context.assertTrue(RtsProtection.contains(world,origin.up(100)),"Settlement protection must cover buildings above selected ground");
            context.assertTrue(!RtsProtection.contains(world,origin.add(4,0,4)),"Merged L-shaped settlements must not claim the missing corner");
            context.assertTrue(!SeekHornRaid.validTarget(mob,villager),"Raiders must not target villagers inside protected territory");
            context.assertTrue(!villager.damage(world.getDamageSources().mobAttack(mob),5),"Already-started raid attacks must also be blocked");
            world.setBlockState(origin,Blocks.OAK_PLANKS.getDefaultState());
            context.assertTrue(!world.breakBlock(origin,true,mob),"Raid mob block breaking must respect territory protection");
            context.assertTrue(!RaidSabotageGoal.placeSabotage(world,mob,origin,origin.west(),true),"Bombers cannot target a protected building from outside");
            context.assertTrue(!RaidSabotageGoal.placeSabotage(world,mob,origin,origin.west(),false),"Arsonists cannot target a protected building from outside");
            for(BlockPos door:List.of(origin,origin.west(4))) {
                var lower=Blocks.OAK_DOOR.getDefaultState();
                world.setBlockState(door,lower,net.minecraft.block.Block.NOTIFY_LISTENERS|net.minecraft.block.Block.FORCE_STATE);
                world.setBlockState(door.up(),lower.with(net.minecraft.block.DoorBlock.HALF,net.minecraft.block.enums.DoubleBlockHalf.UPPER),net.minecraft.block.Block.NOTIFY_LISTENERS|net.minecraft.block.Block.FORCE_STATE);
                var breaker=new net.minecraft.entity.ai.goal.BreakDoorGoal(mob,difficulty->true){{doorPos=door;}};
                for(int tick=0;tick<241;tick++)breaker.tick();
                context.assertTrue(world.getBlockState(door).isOf(Blocks.OAK_DOOR)==door.equals(origin),"Raiders may break ordinary doors but must preserve protected doors");
                breaker.stop();world.setBlockState(door,Blocks.AIR.getDefaultState());world.setBlockState(door.up(),Blocks.AIR.getDefaultState());
            }
            for(BlockPos target:List.of(origin,job.origin)) {
                world.setBlockState(target,Blocks.GLASS.getDefaultState());
                world.setBlockState(target.west(),Blocks.GLASS.getDefaultState());
                var bomb=new TntEntity(world,target.getX()-1.5,target.getY(),target.getZ()+0.5,null);
                bomb.addCommandTag(SeekHornRaid.TNT_TAG);bomb.setFuse(1);world.spawnEntity(bomb);bomb.tick();
                context.assertTrue(world.getBlockState(target).isOf(Blocks.GLASS),"Raid TNT outside the boundary must preserve protected blocks");
                context.assertTrue(!world.getBlockState(target.west()).isOf(Blocks.GLASS),"Raid TNT must still damage unprotected terrain");
            }
            context.assertTrue(villager.isAlive()&&villager.getHealth()==villager.getMaxHealth(),"Raid TNT must preserve protected residents even without its igniter");
            var restored=RtsState.load(state.writeNbt(new NbtCompound()));set(world,restored);
            context.assertTrue(RtsProtection.contains(world,job.origin),"Blueprint and settlement protection must survive a reload");
        } finally {mob.discard();villager.discard();set(world,old);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="rts_raid_fire_protection",tickLimit=100)
    public void raidFireCannotCrossBoundaryOrPrimeProtectedTnt(TestContext context) {
        var world=context.getWorld();var old=RtsState.get(world.getServer());var state=new RtsState();set(world,state);
        var origin=context.getAbsolutePos(new BlockPos(0,180,1800));SeekRaidGameTest.floor(world,origin.down(),12);
        var area=new RtsState.Settlement();area.dimension=RtsEngine.dimension(world);area.min=origin;area.max=origin.add(3,0,3);state.areas.add(area);
        BlockPos fire=origin.west(),outside=origin.west(2);
        boolean burnedOutside=false;
        try {
            world.setBlockState(origin,Blocks.OAK_PLANKS.getDefaultState());
            for(int i=0;i<120;i++) {
                world.setBlockState(outside,Blocks.OAK_PLANKS.getDefaultState());world.setBlockState(fire,Blocks.FIRE.getDefaultState());
                RtsVillageRewards.noteFire(world,fire,-1);
                ((FireBlock)Blocks.FIRE).scheduledTick(world.getBlockState(fire),world,fire,Random.create(i));
                burnedOutside|=!world.getBlockState(outside).isOf(Blocks.OAK_PLANKS);
                context.assertTrue(world.getBlockState(origin).isOf(Blocks.OAK_PLANKS),"Tracked raid fire must not burn across the settlement boundary");
            }
            context.assertTrue(burnedOutside,"The same fire must still burn outside protected territory");
            world.setBlockState(origin,Blocks.TNT.getDefaultState());
            for(int i=0;i<120;i++) {
                world.setBlockState(fire,Blocks.FIRE.getDefaultState());RtsProtection.noteFire(world,fire);
                ((FireBlock)Blocks.FIRE).scheduledTick(world.getBlockState(fire),world,fire,Random.create(i));
            }
            context.assertTrue(world.getBlockState(origin).isOf(Blocks.TNT)&&world.getEntitiesByClass(TntEntity.class,new Box(origin).expand(4),e->true).isEmpty(),"Raid fire must not prime protected TNT");
            world.setBlockState(fire,Blocks.FIRE.getDefaultState());RtsProtection.noteFire(world,fire);
            var restored=RtsState.load(state.writeNbt(new NbtCompound()));set(world,restored);RtsProtection.beginFireTick(world,fire);
            context.assertTrue(RtsProtection.raidFireTick(world),"Raid fire attribution must persist without a village campaign");RtsProtection.endFireTick();
            context.assertTrue(world.setBlockState(origin,Blocks.STONE.getDefaultState()),"Ordinary building edits must remain allowed");
            world.setBlockState(origin,Blocks.FIRE.getDefaultState());RtsProtection.noteFire(world,origin);
            ((FireBlock)Blocks.FIRE).scheduledTick(world.getBlockState(origin),world,origin,Random.create(0));
            context.assertTrue(world.getBlockState(origin).isAir(),"Selecting territory over existing raid fire must extinguish it on its next tick");
            context.assertTrue(!RtsProtection.raidFireTick(world),"Cancelled fire ticks must release their protection context");
        } finally {RtsProtection.endFireTick();set(world,old);}
        context.complete();
    }
    private static void set(ServerWorld world,RtsState state){state.markDirty();world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",state);}
}
