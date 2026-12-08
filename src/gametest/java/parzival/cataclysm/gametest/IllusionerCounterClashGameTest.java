package parzival.cataclysm.gametest;

import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.sorcery.IllusionerCounterClash;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;

public final class IllusionerCounterClashGameTest implements FabricGameTest {
    private static ServerPlayerEntity player(ServerWorld w,BlockPos origin){
        var p=SeekRaidGameTest.player(w,UUID.randomUUID(),"OrbCaster",origin);
        p.refreshPositionAndAngles(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,0);
        p.setHeadYaw(0);p.addExperience(5000);p.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(160);p.setHealth(160);
        w.spawnEntity(p);return p;
    }
    private static IllusionerEntity illusioner(ServerWorld w,BlockPos pos,boolean captain){
        var c=EntityType.ILLUSIONER.create(w);c.setPosition(Vec3d.ofBottomCenter(pos));c.setAiDisabled(true);
        if(captain)c.addCommandTag(IllusionerCaptain.TAG);w.spawnEntity(c);return c;
    }
    private static int playEvent(ServerWorld w,BlockPos pos,String event) {
        try {
            return w.getServer().getCommandManager().getDispatcher().execute("illagerrts captain_event illusioner "+event,
                    w.getServer().getCommandSource().withWorld(w).withPosition(Vec3d.ofBottomCenter(pos)));
        } catch(com.mojang.brigadier.exceptions.CommandSyntaxException e){throw new AssertionError(e);}
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_ward",tickLimit=600)
    public void wardBowCommandReleasesThreeSeparateProjectiles(TestContext ctx){ verifyClip(ctx,"ward_bow",28); }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_volley",tickLimit=750)
    public void volleyCommandFiresEighteenArrowsWithoutFinisher(TestContext ctx){ verifyClip(ctx,"volley",142); }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_domain",tickLimit=900)
    public void domainCommandPlaysFullVolleyAndFinisherInOrder(TestContext ctx){ verifyClip(ctx,"domain",286); }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_fissure",tickLimit=600)
    public void fissureCommandWarnsBeforeDamagingWithoutFiringBows(TestContext ctx){ verifyClip(ctx,"fissure",44); }

    private static void verifyClip(TestContext ctx,String clip,int duration) {
        var w=ctx.getWorld();int arenaOffset=switch(clip) { case "ward_bow"->9200; case "volley"->9340; case "domain"->9480; default->9620; };
        var p=ctx.getAbsolutePos(new BlockPos(0,105,arenaOffset));
        SeekRaidGameTest.floor(w,p.down(),30);
        SeekRaidGameTest.whenArenaReady(ctx,p,28,()->{
            var arena=new Box(p).expand(38);
            // GameTest's otherwise playerless ServerWorld can idle mid-way through a 13-second spell.
            var observer=SeekRaidGameTest.player(w,UUID.randomUUID(),"StarfallObserver",p.east(20));
            observer.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
            w.spawnEntity(observer);
            ctx.assertTrue(playEvent(w,p,clip)==1,"The isolated clip should start: "+clip);
            var c=w.getEntitiesByClass(IllusionerEntity.class,arena,e->e.getCommandTags().contains(IllusionerCaptain.TAG)).get(0);
            var spar=w.getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class,arena,e->e.hasCustomName()).get(0);
            // Keep the witness in place through all eighteen shots even if several explosions land on it.
            spar.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(1000);
            spar.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
            spar.setHealth(1000);
            var wards=new java.util.HashSet<Integer>();var shots=new java.util.HashSet<Integer>();int[] greatAt={-1};
            int initialAge=c.age;int[] firstHit={-1};boolean[] done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                int age=c.age-initialAge;
                if(spar.getHealth()<1000 && firstHit[0]<0)firstHit[0]=age;
                for(var a:w.getEntitiesByClass(parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity.class,arena,e->e.getOwner()==c)){
                    if(a.ward())wards.add(a.getId());
                    else if(a.finisher()){if(greatAt[0]<0)greatAt[0]=shots.size();}
                    else shots.add(a.getId());
                }
                if(age<duration)return;done[0]=true;
                try {
                    switch(clip) {
                        case "domain" -> ctx.assertTrue(greatAt[0]==18,"The full domain must fire its finisher after 18 volley arrows, saw "+shots.size()+" / "+greatAt[0]+" ward="+wards.size()+" alive="+c.isAlive()+" age="+c.age+" position="+c.getPos()+" firstHit="+firstHit[0]);
                        case "volley" -> ctx.assertTrue(shots.size()==18 && greatAt[0]<0 && wards.isEmpty(),"The volley clip must fire exactly 18 small arrows, saw "+shots.size()+" ward="+wards.size()+" great="+greatAt[0]);
                        case "fissure" -> ctx.assertTrue(firstHit[0]>=24 && firstHit[0]<41 && shots.isEmpty() && greatAt[0]<0 && wards.isEmpty(),
                                "The standalone fissure must telegraph, erupt and hurt its target without a bow, first hit "+firstHit[0]);
                        case "ward_bow" -> ctx.assertTrue(wards.size()==3 && shots.isEmpty() && greatAt[0]<0,"The ward must release three separate arrows, saw "+wards.size());
                    }
                } finally { observer.discard();c.discard();spar.discard(); }
                ctx.complete();
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_clash",tickLimit=600)
    public void commandStartsRealOrbDuelWithoutPlayerOrSorcery(TestContext ctx){
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,84,0));
        SeekRaidGameTest.floor(w,p.down(),25);
        SeekRaidGameTest.whenArenaReady(ctx,p,25,()->{
            var arena=new Box(p).expand(32);
            ctx.assertTrue(playEvent(w,p,"beam_clash")==1,"The command should start from a positioned console source");
            var c=w.getEntitiesByClass(IllusionerEntity.class,arena,e->e.getCommandTags().contains(IllusionerCaptain.TAG)).get(0);
            var targets=w.getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class,arena,e->e.hasCustomName());
            ctx.assertTrue(targets.size()==1,"A fresh disposable caster should play the opposing beam");
            var spar=targets.get(0);
            ctx.assertTrue(w.getEntitiesByClass(EnergyBoltEntity.class,arena,b->b.getOwner()==spar||b.getOwner()==c).size()==2,"Both stun orbs must actually spawn");
            long started=w.getTime();int[] ticks={0};boolean[] done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                if(IllusionerCounterClash.channeling(c))ticks[0]++;
                if(w.getTime()-started<IllusionerCounterClash.HOLD_TICKS+45)return;
                done[0]=true;
                try{ctx.assertTrue(ticks[0]>=IllusionerCounterClash.HOLD_TICKS&&!IllusionerCounterClash.channeling(c),
                        "The spectator command must sustain and finish the real captain duel; active ticks="+ticks[0]);}
                finally{spar.discard();c.discard();}ctx.complete();
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_command_bow",tickLimit=600)
    public void finisherCommandFiresGreatArrowWithoutWaitingForVolley(TestContext ctx){
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,92,0));
        SeekRaidGameTest.floor(w,p.down(),27);
        SeekRaidGameTest.whenArenaReady(ctx,p,27,()->{
            var arena=new Box(p).expand(32);
            ctx.assertTrue(playEvent(w,p,"finisher")==1,"The finisher should queue on a fresh captain");
            var c=w.getEntitiesByClass(IllusionerEntity.class,arena,e->e.getCommandTags().contains(IllusionerCaptain.TAG)).get(0);
            ctx.assertTrue(playEvent(w,p,"domain")==0,"A second cast must not overwrite an active finisher");
            long started=w.getTime();boolean[] shot={false},volley={false},done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                for(var a:w.getEntitiesByClass(parzival.cataclysm.character.build.power.illagerrts.raid.CaptainArrowEntity.class,arena,e->e.getOwner()==c)){
                    shot[0]|=a.finisher();volley[0]|=!a.ward()&&!a.finisher();
                }
                if(w.getTime()-started<83)return;done[0]=true;
                try{ctx.assertTrue(shot[0]&&!volley[0],"The short command must draw the real greatbow and release a finisher without playing the volley first");}
                finally{c.discard();for(var h:w.getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class,arena,e->e.hasCustomName()))h.discard();}ctx.complete();
            });
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_counter_duel",tickLimit=800)
    public void actualThrownStunStartsCaptainClashAndPerfectStrikesStillLose(TestContext ctx){
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,38,0));
        SeekRaidGameTest.floor(w,p.down(),22);
        SeekRaidGameTest.whenArenaReady(ctx,p.south(8),9,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var shooter=player(w,p);var c=illusioner(w,p.south(16),true);var arena=new Box(p).expand(24);
            boolean visible=c.canSee(shooter);
            Sorcery.INSTANCE.onSecondary(shooter);
            boolean threwOrb=w.getEntitiesByClass(EnergyBoltEntity.class,arena,e->e.getOwner()==shooter&&e.kind()==EnergyBoltEntity.KIND_STUN).size()==1;
            long started=w.getTime();int[] active={0};boolean[] answered={false},heldSixSeconds={false},done={false};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                answered[0]|=!w.getEntitiesByClass(EnergyBoltEntity.class,arena,e->e.getOwner()==c&&e.kind()==EnergyBoltEntity.KIND_STUN).isEmpty();
                if(IllusionerCounterClash.channeling(c)){
                    active[0]++;Sorcery.INSTANCE.onStrike(shooter,0);
                }
                if(w.getTime()-started==123)heldSixSeconds[0]=IllusionerCounterClash.channeling(c)&&shooter.getHealth()==160;
                if(w.getTime()-started<190)return;
                done[0]=true;
                try{
                    ctx.assertTrue(visible&&threwOrb,"The throw must be an actual Sorcery stun blast aimed at an exposed captain");
                    ctx.assertTrue(heldSixSeconds[0],"The captain must still be contesting the beam after six seconds");
                    ctx.assertTrue(answered[0]&&active[0]>=140,"The two projectiles must meet and sustain a real beam clash: answered="+answered[0]+" active="+active[0]);
                    ctx.assertTrue(!IllusionerCounterClash.channeling(c)&&shooter.getHealth()<160&&c.getHealth()==c.getMaxHealth(),
                            "Even perfect player strikes end with the captain's beam hitting only the shooter: hp="+shooter.getHealth()+" captain="+c.getHealth());
                    ctx.assertTrue(w.getEntitiesByClass(EnergyBoltEntity.class,arena,e->true).isEmpty(),"The paired stun blasts must be consumed");
                }finally{shooter.discard();c.discard();w.getServer().setPvpEnabled(pvp);}ctx.complete();
            });
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_counter_controls",tickLimit=600)
    public void ordinaryIllusionersAndCaptainsBehindCoverNeverCounter(TestContext ctx){
        var w=ctx.getWorld();var origin=ctx.getAbsolutePos(new BlockPos(0,55,0));SeekRaidGameTest.floor(w,origin.down(),22);
        SeekRaidGameTest.whenArenaReady(ctx,origin.south(6),8,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var a=player(w,origin.west(5));var b=player(w,origin.east(5));
            var plain=illusioner(w,origin.west(5).south(6),false);var hidden=illusioner(w,origin.east(5).south(12),true);
            for(int y=0;y<4;y++)for(int x=3;x<=7;x++)w.setBlockState(origin.add(x,y,5),Blocks.STONE.getDefaultState());
            Sorcery.INSTANCE.onSecondary(a);Sorcery.INSTANCE.onSecondary(b);
            boolean[] seen={false},done={false};long start=w.getTime();
            ctx.runAtEveryTick(()->{
                if(done[0])return;seen[0]|=IllusionerCounterClash.channeling(hidden)||!w.getEntitiesByClass(EnergyBoltEntity.class,new Box(origin).expand(24),e->e.getOwner()==hidden||e.getOwner()==plain).isEmpty();
                if(w.getTime()-start<20)return;done[0]=true;
                try{ctx.assertTrue(!seen[0]&&plain.getHealth()<plain.getMaxHealth()&&hidden.getHealth()==hidden.getMaxHealth(),"An ordinary Illusioner takes the normal stun hit; a wall blocks the hidden captain");}
                finally{a.discard();b.discard();plain.discard();hidden.discard();w.getServer().setPvpEnabled(pvp);}ctx.complete();
            });
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="starfall_counter_cleanup",tickLimit=600)
    public void removingCaptainEndsTheCounterWithoutHurtingShooter(TestContext ctx){
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(0,70,0));SeekRaidGameTest.floor(w,p.down(),22);
        SeekRaidGameTest.whenArenaReady(ctx,p.south(7),8,()->{
            boolean pvp=w.getServer().isPvpEnabled();w.getServer().setPvpEnabled(true);
            var shooter=player(w,p);var c=illusioner(w,p.south(12),true);
            Sorcery.INSTANCE.onSecondary(shooter);boolean[] seen={false},done={false};long start=w.getTime();
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                if(!seen[0]&&IllusionerCounterClash.channeling(c)){seen[0]=true;c.discard();}
                if(w.getTime()-start<27)return;done[0]=true;
                try{ctx.assertTrue(seen[0]&&!IllusionerCounterClash.channeling(c)&&shooter.getHealth()==160,
                        "Removing a captain must cancel the real clash and pending damage");}
                finally{shooter.discard();c.discard();w.getServer().setPvpEnabled(pvp);}ctx.complete();
            });
        });
    }
}
