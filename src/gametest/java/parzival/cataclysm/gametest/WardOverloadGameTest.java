package parzival.cataclysm.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.combat.kinetic.CrookedBlock;

public final class WardOverloadGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_overload_verdict",tickLimit=360)
    public void crownDecidesWhoSurvivesAndGriefingControlsTerrain(TestContext ctx){
        var center=ctx.getAbsolutePos(new BlockPos(4,70,2110));
        var world=ctx.getWorld();
        SeekRaidGameTest.floor(world,center.down(),22);
        SeekRaidGameTest.whenArenaReady(ctx,center,22,()->{
            var rule=world.getGameRules().get(GameRules.DO_MOB_GRIEFING);
            boolean old=rule.get();
            try {
                scenario(ctx,center,false,false);
                scenario(ctx,center,true,true);
            } catch(CommandSyntaxException e){throw new AssertionError(e);}
            finally{rule.set(old,world.getServer());}
            ctx.complete();
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_crossings",tickLimit=280)
    public void actualCrossingsAccelerateOnlyOutgoingArrows(TestContext test){
        var pos=test.getAbsolutePos(new BlockPos(900,90,1200));var w=test.getWorld();
        SeekRaidGameTest.floor(w,pos.down(),26);
        SeekRaidGameTest.whenArenaReady(test,pos,25,()->{
            var actors=new ArrayList<Entity>();
            var captain=Duskbinder.create(w,Vec3d.ofBottomCenter(pos));actors.add(captain);
            var caller=w.getServer().getCommandSource().withWorld(w).withPosition(captain.getPos()).withLevel(2);
            try{
                test.assertTrue(w.getServer().getCommandManager().getDispatcher().execute("illagerrts captain_event duskbinder ward",caller)==1,
                        "The test captain raises a real ward");
            }catch(CommandSyntaxException ex){throw new AssertionError(ex);}
            var ward=Duskbinder.activeWard(captain);var center=ward.center();
            var point=center.add(ward.radius(),0,0);
            Duskbinder.wardCracks(captain,1,java.util.List.of(point,point,point,point));
            test.assertTrue(Duskbinder.wardCrackPoints(captain).equals(java.util.List.of(point,point,point,point)),
                    "Four coincident impacts must retain their four independent origins");
            Duskbinder.wardCrack(captain,0,point);
            var arrow=EntityType.ARROW.create(w);var spectral=EntityType.SPECTRAL_ARROW.create(w);
            var snow=EntityType.SNOWBALL.create(w);var egg=EntityType.EGG.create(w);
            for(var p:java.util.List.of(arrow,spectral,snow,egg)){p.setNoGravity(true);actors.add(p);}
            arrow.setPosition(center.add(ward.radius()-1,1,0));arrow.setVelocity(1,0,0);
            spectral.setPosition(center.add(0,1,-ward.radius()+1));spectral.setVelocity(0,0,-1);
            snow.setPosition(center.add(-ward.radius()+1,1,0));snow.setVelocity(-1,0,0);
            egg.setPosition(center.add(0,1,ward.radius()+1));egg.setVelocity(0,0,-1.7);
            for(var p:java.util.List.of(arrow,spectral,snow,egg))test.assertTrue(w.spawnEntity(p),"Projectile can enter the arena");
            // The empty GameTest server can leave fresh remote projectiles registered but unticked.
            // Advance the actual ServerWorld entry point, exercising vanilla collision AND the ward mixin.
            try{
                for(int tick=0;tick<5;tick++)for(var p:java.util.List.of(arrow,spectral,snow,egg))w.tickEntity(p);
                    for(var a:java.util.List.of(arrow,spectral))
                        test.assertTrue(a.getPos().distanceTo(center)>ward.radius() && a.getVelocity().length()>1.19
                            && a.getVelocity().length()<1.36,"One 35% boost per outward crossing for "+a.getType()+" age="+a.age+" velocity="+a.getVelocity()+" from="+center+" relative="+a.getPos().subtract(center));
                    test.assertTrue(snow.getPos().distanceTo(center)>ward.radius()&&snow.getVelocity().length()<1.005,
                            "Other outbound projectiles can pass and ripple without being accelerated");
                    test.assertTrue(egg.isAlive()&&egg.getVelocity().z>0 && egg.getPos().distanceTo(center)>=ward.radius(),
                            "An incoming non-arrow bounces and continues outside the shield");
            }finally{actors.forEach(Entity::discard);}
            test.complete();
        });
    }

    private static void scenario(TestContext ctx,BlockPos pos,boolean crown,boolean grief) throws CommandSyntaxException{
        var w=ctx.getWorld();var feet=Vec3d.ofBottomCenter(pos);
        w.getGameRules().get(GameRules.DO_MOB_GRIEFING).set(grief,w.getServer());
        var actors=new ArrayList<Entity>();
        try {
            var caster=Duskbinder.create(w,feet);
            ctx.assertTrue(caster!=null,"Test arena must admit a captain");actors.add(caster);
            var victim=add(w,EntityType.VILLAGER,pos.east(4),actors);
            var ally=add(w,EntityType.PILLAGER,pos.west(4),actors);
            var outside=add(w,EntityType.VILLAGER,pos.south(18),actors);
            var src=w.getServer().getCommandSource().withWorld(w).withPosition(feet).withLevel(2);
            var cmd=w.getServer().getCommandManager().getDispatcher();
            ctx.assertTrue(cmd.execute("illagerrts captain_event duskbinder ward",src)==1,"The ward must open");
            var contact=Duskbinder.activeWard(caster);
            ctx.assertTrue(contact!=null,"A ward must exist before the overload");
            int hits=crown?2:3;
            for(int n=1;n<=hits;n++)ctx.assertTrue(cmd.execute("illagerrts captain_event duskbinder totem_hit",src)==1
                && Duskbinder.wardTotemHits(caster)==n,"The real crown needs one distinct contact per stage");
            ctx.assertTrue(Duskbinder.wardTotemEnabled(caster)==crown,"A twice-cracked crown still protects the occupants at detonation");
            var bedrock=pos.north(3).down();w.setBlockState(bedrock,Blocks.BEDROCK.getDefaultState());
            var chest=pos.south(3).down();w.setBlockState(chest,Blocks.CHEST.getDefaultState());
            float hp=victim.getHealth(), ap=ally.getHealth(), op=outside.getHealth(), cp=caster.getHealth();
            Duskbinder.shatterWard(caster,contact.center().add(contact.radius(),0,0));
            ctx.assertTrue(Duskbinder.wardShattered(caster) && Duskbinder.activeWard(caster)==null && !Duskbinder.wardTotemEnabled(caster),
                "An overload permanently closes this caster's ward and spends its crown");
            if(crown){
                ctx.assertTrue(caster.isAlive() && caster.getHealth()>=cp && Duskbinder.isPhaseTwo(caster)
                    && victim.getHealth()==hp && ally.getHealth()==ap,"An intact crown saves every occupant without blast damage");
            } else {
                ctx.assertTrue(!caster.isAlive() && !Duskbinder.isPhaseTwo(caster) && victim.getHealth()<hp && ally.getHealth()==ap,
                    "Breaking the crown kills even a phase-I caster and the overload spares allied illagers");
            }
            ctx.assertTrue(outside.getHealth()==op,"Targets outside the shield should not receive its interior damage");
            ctx.assertTrue(w.getBlockState(bedrock).isOf(Blocks.BEDROCK)&&w.getBlockState(chest).isOf(Blocks.CHEST),"Unbreakable and inventory blocks survive");
            if(grief){
                int far=0;
                for(var at:BlockPos.iterate(pos.add(-20,-1,-20),pos.add(20,-1,20)))
                    if(at.getSquaredDistance(pos.down())>=14*14 && w.getBlockState(at).getBlock() instanceof CrookedBlock)far++;
                ctx.assertTrue(far>0 && w.getBlockState(pos.down()).isAir() && w.getBlockState(pos.east(10).down()).isAir(),
                    "The core, distant terrain and displaced rim must all change in the detonation tick");
            }else ctx.assertTrue(w.getBlockState(pos.down()).isOf(Blocks.STONE),"mobGriefing off must preserve terrain");
        } finally {
            actors.forEach(Entity::discard);
            for(var e:w.getOtherEntities(null,new Box(pos).expand(24),e->Duskbinder.isGuardian(e)))e.discard();
        }
    }

    private static <T extends LivingEntity> T add(ServerWorld w,EntityType<T> type,BlockPos pos,ArrayList<Entity> actors){
        T entity=type.create(w);entity.setPosition(Vec3d.ofBottomCenter(pos));w.spawnEntity(entity);actors.add(entity);return entity;
    }
}
