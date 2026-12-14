package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import parzival.cataclysm.character.build.power.illagerrts.raid.CaptainWinds;

public final class CaptainWindGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="captain_blast_wind",tickLimit=260)
    public void repeatedGroundWindCountersInwardMotionAndReleasesSurvivors(TestContext ctx){
        var world=ctx.getWorld();var at=ctx.getAbsolutePos(new BlockPos(4,110,1560));
        SeekRaidGameTest.floor(world,at.down(),25);
        Runnable[] sample={()->{}};ctx.runAtEveryTick(()->sample[0].run());
        SeekRaidGameTest.whenArenaReady(ctx,at,23,()->{
            List<Entity> clean=new ArrayList<>();
            try{
                var caster=villager(world,at.north(3),clean);
                var west=villager(world,at.west(6),clean);
                var late=villager(world,at.south(22),clean);
                var free=villager(world,at.north(7),clean);
                // NoAI mobs keep their velocity value but suppress normal self movement. Leave
                // the observed villager's physics enabled and remove only its voluntary wandering.
                free.setAiDisabled(false);
                ((parzival.cataclysm.mixin.character.build.power.sorcery.MobEntityGoalsAccessor)free)
                        .cataclysm$goals().clear(goal -> true);
                var resistant=villager(world,at.south(5),clean);
                resistant.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
                var survivor=player(world,at.east(6),"WindSurvivor",GameMode.SURVIVAL,clean);
                var creative=player(world,at.east(4).south(4),"WindCreative",GameMode.CREATIVE,clean);
                var spectator=player(world,at.west(4).north(4),"WindSpectator",GameMode.SPECTATOR,clean);
                var origin=Vec3d.ofBottomCenter(at);
                var westPos=west.getPos();var eastPos=survivor.getPos();var freePos=free.getPos();
                float initialHealth=survivor.getHealth(),mobHealth=west.getHealth();
                int[] playerGusts={0},mobGusts={0};double[] latePush={0},outwardTravel={0};
                long start=world.getTime();
                CaptainWinds.starfall(world,caster.getUuid(),origin,13,48);
                sample[0]=()->{
                    long age=world.getTime()-start;
                    try{
                        if(age==27)late.setPosition(Vec3d.ofBottomCenter(at.south(7)));
                        if(age>=27)latePush[0]=Math.max(latePush[0],late.getVelocity().z);
                        else ctx.assertTrue(late.getVelocity().horizontalLength()<.01,"Wind must not affect actors outside its radius");
                        if(age>1 && age<49){
                            if(survivor.getVelocity().x>.025)playerGusts[0]++;
                            if(west.getVelocity().x<-.025)mobGusts[0]++;
                            outwardTravel[0]=Math.max(outwardTravel[0],freePos.z-free.getZ());
                        }
                        if(age>=51)ctx.assertTrue(survivor.getVelocity().x<=.001 && west.getVelocity().x>=-.001,
                                "An expired wind cannot keep opposing a player's or mob's next movement");
                        for(var exempt:List.of(caster,resistant,creative,spectator))
                            ctx.assertTrue(exempt.getVelocity().horizontalLength()<.01,"The source, full resistance, creative and spectator must remain unaffected");
                        if(age>=60){
                            ctx.assertTrue(playerGusts[0]>=3 && mobGusts[0]>=3,
                                    "Multiple distinct gusts must reverse actual incoming velocity of both actors: player="+playerGusts[0]+", mob="+mobGusts[0]);
                            ctx.assertTrue(latePush[0]>.05,"A late arrival must feel ongoing wind: max speed="+latePush[0]);
                            ctx.assertTrue(outwardTravel[0]>.4,"A free mob must actually travel outward: distance="+outwardTravel[0]);
                            ctx.assertTrue(survivor.getHealth()==initialHealth && west.getHealth()==mobHealth,"Wind cannot deal extra damage");
                            sample[0]=()->{};clean.forEach(Entity::discard);ctx.complete();return;
                        }
                        // Reapply an inward movement attempt at the same sample point. This distinguishes
                        // repeated opposition from momentum remaining after a single opening shove.
                        survivor.setPosition(eastPos);survivor.setVelocity(-.14,0,0);
                        west.setPosition(westPos);west.setVelocity(.14,0,0);
                    }catch(Throwable failure){sample[0]=()->{};clean.forEach(Entity::discard);throw failure;}
                };
            }catch(Throwable failure){clean.forEach(Entity::discard);throw failure;}
        });
    }
    private static VillagerEntity villager(ServerWorld w,BlockPos pos,List<Entity> clean){
        var villager=EntityType.VILLAGER.create(w);villager.setPersistent();villager.setAiDisabled(true);villager.setNoGravity(true);
        villager.setPosition(Vec3d.ofBottomCenter(pos));if(!w.spawnEntity(villager))throw new AssertionError("Could not place villager");
        clean.add(villager);return villager;
    }
    private static ServerPlayerEntity player(ServerWorld w,BlockPos pos,String name,GameMode mode,List<Entity> clean){
        var player=SeekRaidGameTest.player(w,UUID.randomUUID(),name,pos);
        player.changeGameMode(mode);player.setNoGravity(true);
        if(!w.spawnEntity(player))throw new AssertionError("Could not place player");
        clean.add(player);return player;
    }
}
