package parzival.cataclysm.gametest;

import java.util.List;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.compat.BrimstoneWardCompat;

public final class BrimstoneWardGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_optional_brimstone",tickLimit=1400)
    public void actualEnchancementBeamReturnsFromWardAndCrown(TestContext ctx){
        var w=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(2,82,12));
        SeekRaidGameTest.floor(w,center.down(),36);
        SeekRaidGameTest.whenArenaReady(ctx,center,32,()->{
            var at=Vec3d.ofBottomCenter(center);
            var caller=w.getServer().getCommandSource().withWorld(w).withPosition(at).withLevel(2);
            var cmds=w.getServer().getCommandManager().getDispatcher();
            try{
                if(!BrimstoneWardCompat.available()){
                    ctx.assertTrue(cmds.execute("illagerrts captain_event duskbinder brimstone_reflect",caller)==0,
                        "Without Enchancement the optional event should fail cleanly");
                    ctx.complete();return;
                }
                ctx.assertTrue(cmds.execute("illagerrts captain_event duskbinder brimstone_reflect",caller)==1,
                    "Installed Enchancement should supply a real Brimstone caster");
            }catch(CommandSyntaxException ex){throw new AssertionError(ex);}
            Box arena=Box.of(at,110,110,110);
            var boss=w.getEntitiesByClass(EvokerEntity.class,arena,Duskbinder::isCaptain).get(0);
            var marksman=w.getEntitiesByClass(HuskEntity.class,arena,e->e.hasCustomName()&&e.getName().getString().equals("Brimstone Marksman")).get(0);
            var first=w.getEntitiesByClass(PersistentProjectileEntity.class,arena,e->BrimstoneWardCompat.isBrimstone(e)&&e.getOwner()==marksman).get(0);
            var ward=Duskbinder.activeWard(boss);var dir=first.getRotationVector().normalize();
            // The test director and targets stay put during Enchancement's native three-tick firing delay.
            boss.setAiDisabled(true);
            var witness=EntityType.COW.create(w);
            var wc=ward.center();witness.setPosition(wc.x,wc.y-.9,wc.z);witness.setAiDisabled(true);w.spawnEntity(witness);
            var crownShooter=EntityType.HUSK.create(w);
            var crown=wc.add(0,ward.radius()+1.25,0);
            var muzzle=crown.add(-8,0,0);
            crownShooter.setNoGravity(true);crownShooter.setAiDisabled(true);
            crownShooter.setPosition(muzzle.x,muzzle.y-crownShooter.getStandingEyeHeight()+.3,muzzle.z);
            w.spawnEntity(crownShooter);
            var crownRay=BrimstoneWardCompat.fire(w,crownShooter,muzzle,new Vec3d(1,0,0),12);
            ctx.assertTrue(crownRay!=null,"The crown fixture needs the mod's real ray entity");
            var wallShooter=EntityType.HUSK.create(w);wallShooter.setNoGravity(true);wallShooter.setAiDisabled(true);
            var wallMuzzle=crown.add(0,0,10);wallShooter.setPosition(wallMuzzle.x,wallMuzzle.y-wallShooter.getStandingEyeHeight()+.3,wallMuzzle.z);w.spawnEntity(wallShooter);
            var wall=BlockPos.ofFloored(crown.add(0,0,5));
            w.setBlockState(wall,Blocks.STONE.getDefaultState(),Block.NOTIFY_ALL);
            BrimstoneWardCompat.fire(w,wallShooter,wallMuzzle,new Vec3d(0,0,-1),12);
            float beforeA=marksman.getHealth(),beforeB=crownShooter.getHealth(),beforeC=wallShooter.getHealth(),inside=witness.getHealth();
            long start=ctx.getTick();boolean[] seen={false,false,false};boolean[] done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                for(var b:w.getEntitiesByClass(PersistentProjectileEntity.class,arena,r->BrimstoneWardCompat.isBrimstone(r)&&r.getOwner()==boss)){
                    if(b.getRotationVector().normalize().dotProduct(dir)<-.999999)seen[0]=true;
                    if(b.getRotationVector().x<-.99999)seen[1]=true;
                    if(b.getRotationVector().z>.99999)seen[2]=true;
                }
                if(ctx.getTick()-start<13)return;
                done[0]=true;
                try{
                    ctx.assertTrue(seen[0]&&seen[1]&&!seen[2],"Real returned rays must reverse the shell and crown shots, never the stone-obstructed shot; seen="+java.util.Arrays.toString(seen)+", HP="+marksman.getHealth()+","+crownShooter.getHealth()+","+wallShooter.getHealth()+", original="+dir+", age="+first.age+"/"+crownRay.age+", crown="+Duskbinder.wardTotemHits(boss));
                    ctx.assertTrue(marksman.getHealth()<beforeA&&crownShooter.getHealth()<beforeB&&wallShooter.getHealth()==beforeC,
                        "Native reflected Brimstone must damage each source in its return path");
                    ctx.assertTrue(witness.getHealth()==inside&&Duskbinder.wardTotemHits(boss)==1,
                        "The interior must be safe and a beam must strike the crown only once");
                }finally{
                    for(var e:List.of(boss,marksman,witness,crownShooter,wallShooter))e.discard();
                    w.setBlockState(wall,Blocks.AIR.getDefaultState());
                }
                ctx.complete();
            });
        });
    }
}
