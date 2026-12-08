package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.*;

public final class IncendiaryCrossbowGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rts_incendiary_scope", tickLimit = 200)
    public void actualCrossbowReleasesTagOnlyTheirOwnBoltsAndProtectTheTerrain(TestContext ctx) {
        var world=ctx.getWorld();var feet=ctx.getAbsolutePos(new BlockPos(3420,174,-3195));
        SeekRaidGameTest.floor(world,feet.down(),13);
        SeekRaidGameTest.whenArenaReady(ctx,feet,12,()->{
            var raiders=new ArrayList<Entity>();var old=RtsState.get(world.getServer());
            var state=new RtsState();state(world,state);
            var rule=world.getGameRules().get(GameRules.DO_MOB_GRIEFING);boolean original=rule.get();
            var board=feet.east(8).up(3);var face=new BlockHitResult(board.toCenterPos().add(-.5,0,0),Direction.WEST,board,false);
            var blockBackup=new java.util.HashMap<BlockPos,net.minecraft.block.BlockState>();
            blockBackup.put(board,world.getBlockState(board));
            for(var side:Direction.values())blockBackup.put(board.offset(side),world.getBlockState(board.offset(side)));
            try{
                var target=EntityType.HUSK.create(world);target.setPosition(Vec3d.ofBottomCenter(feet.south(5)));target.setAiDisabled(true);
                ctx.assertTrue(world.spawnEntity(target),"The crossbows need a real target");raiders.add(target);
                for(String role:List.of("vanilla","royal crossbow","defender","fire support","royal fire guard","beast tamer")){
                    var mob=EntityType.PILLAGER.create(world);mob.setAiDisabled(true);mob.setPosition(Vec3d.ofBottomCenter(feet));
                    if(!role.equals("vanilla"))mob.addCommandTag(SeekHornRaid.RAIDER_TAG);
                    if(role.startsWith("royal"))mob.addCommandTag(RoyalGuards.TAG);
                    if(role.equals("defender"))mob.addCommandTag(RaidOrders.DEFENSIVE);
                    if(role.contains("fire")||role.equals("defender"))mob.addCommandTag(RaidFireSupport.TAG);
                    if(role.equals("beast tamer"))mob.addCommandTag(BeastTamer.TAG);
                    ctx.assertTrue(world.spawnEntity(mob),"The "+role+" must spawn");raiders.add(mob);mob.setTarget(target);
                    var arrows=release(world,mob,new ItemStack(Items.ARROW),raiders);
                    boolean incendiary=role.contains("fire")||role.equals("beast tamer");
                    ctx.assertTrue(arrows.size()==(role.equals("beast tamer")?5:1),"Every real crossbow should launch the intended number of bolts: "+role);
                    for(var entity:arrows){
                        ctx.assertTrue(entity instanceof ArrowEntity,"Normal ammunition must remain a real arrow");
                        var arrow=(ArrowEntity)entity;
                        ctx.assertTrue(IncendiaryArrows.hasFireTrail(arrow)==incendiary && RaidFireProjectiles.tagged(arrow)==incendiary
                                && arrow.getOwner()==mob,"Only the explicitly incendiary arrows should be marked and attributed: "+role);
                    }
                    var shot=(ArrowEntity)arrows.get(0);
                    if(!incendiary)shot.setOnFireFor(5); // Flame alone must not opt in to griefing or the custom ribbon.
                    rule.set(true,world.getServer());clear(world,board);
                    shot.setPosition(board.getX()-.95,board.getY()+.5,board.getZ()+.5);shot.setVelocity(2.4,0,0);
                    shot.tick(); // Actual entity sweep and onBlockHit mixin, not the policy helper.
                    ctx.assertTrue(IncendiaryArrows.hasFireTrail(shot)==incendiary && burningFace(world,board)==incendiary,
                            "A physical wall impact must light the structure only for a specialist's marked bolt: "+role);
                    if(incendiary){
                        clear(world,board);rule.set(false,world.getServer());RaidFireProjectiles.hit(shot,face);
                        ctx.assertTrue(!burningFace(world,board),"mobGriefing must protect the house from "+role);
                        rule.set(true,world.getServer());
                        var area=new RtsState.Settlement();area.dimension=RtsEngine.dimension(world);area.min=area.max=board;
                        state.areas.add(area);RaidFireProjectiles.hit(shot,face);
                        ctx.assertTrue(!burningFace(world,board),"The settled building itself cannot ignite from "+role);
                        area.min=area.max=board.west();RaidFireProjectiles.hit(shot,face);
                        ctx.assertTrue(!world.getBlockState(board.west()).isOf(Blocks.FIRE),"The impact face inside the adjacent selected area must remain clear");
                        state.areas.clear();clear(world,board);
                        var build=new RtsState.Construction();build.dimension=RtsEngine.dimension(world);build.origin=board;
                        build.template=new RtsTemplate("Protected wall",List.of(new RtsTemplate.Entry(BlockPos.ORIGIN,Blocks.OAK_PLANKS.getDefaultState())));
                        state.buildings.add(build);RaidFireProjectiles.hit(shot,face);
                        ctx.assertTrue(!burningFace(world,board),"The schematic footprint must protect its wall from "+role);
                        state.buildings.clear();
                    }
                    // Strong negative case: even a tagged fire-support shooter firing celebration ammunition cannot flag a rocket.
                    var rockets=release(world,mob,RaidAftermath.firework(),raiders);
                    ctx.assertTrue(rockets.size()==1 && rockets.get(0) instanceof FireworkRocketEntity && !RaidFireProjectiles.tagged(rockets.get(0)),
                            "Firework ammunition must remain one unmarked vanilla rocket for "+role);
                    clear(world,board);RaidFireProjectiles.hit(rockets.get(0),face);
                    ctx.assertTrue(!burningFace(world,board),"Victory ammunition must not ignite ordinary building blocks");
                    arrows.forEach(Entity::discard);rockets.forEach(Entity::discard);mob.discard();
                }
                ctx.complete();
            }finally{
                rule.set(original,world.getServer());raiders.forEach(Entity::discard);
                blockBackup.forEach((p,b)->world.setBlockState(p,b));state(world,old);
            }
        });
    }
    private static List<ProjectileEntity> release(ServerWorld w,PillagerEntity mob,ItemStack ammo,List<Entity> cleanup){
        var box=new Box(mob.getBlockPos()).expand(10);
        var before=w.getEntitiesByClass(ProjectileEntity.class,box,p->p.getOwner()==mob).stream().map(Entity::getUuid).collect(Collectors.toSet());
        var bow=new ItemStack(Items.CROSSBOW);var shots=new NbtList();shots.add(ammo.writeNbt(new NbtCompound()));
        bow.getOrCreateNbt().put("ChargedProjectiles",shots);CrossbowItem.setCharged(bow,true);mob.equipStack(EquipmentSlot.MAINHAND,bow);
        CrossbowItem.shootAll(w,mob,Hand.MAIN_HAND,bow,2.4f,0);
        var made=w.getEntitiesByClass(ProjectileEntity.class,box,p->p.getOwner()==mob&&!before.contains(p.getUuid()));
        cleanup.addAll(made);return made;
    }
    private static void clear(ServerWorld world,BlockPos board){
        for(var direction:Direction.values())world.setBlockState(board.offset(direction),Blocks.AIR.getDefaultState());
        world.setBlockState(board,Blocks.OAK_PLANKS.getDefaultState());
    }
    private static boolean burningFace(ServerWorld world,BlockPos board){
        return Arrays.stream(Direction.values()).anyMatch(direction->world.getBlockState(board.offset(direction)).isOf(Blocks.FIRE));
    }
    private static void state(ServerWorld world,RtsState state){
        world.getServer().getOverworld().getPersistentStateManager().set("cataclysm_illager_rts",state);
    }
}
