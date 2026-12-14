package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsState;

public final class DuskbinderGameTest implements FabricGameTest {
    private static <T extends MobEntity>T mob(ServerWorld w,EntityType<T> type,Vec3d p,List<Entity> all){
        T e=type.create(w);e.setPosition(p);e.setAiDisabled(true);e.setNoGravity(true);e.setPersistent();
        e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(350);e.setHealth(350);
        if(!w.spawnEntity(e))throw new AssertionError("Could not spawn "+type);all.add(e);return e;
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="duskbinder",tickLimit=300)
    public void wardCorruptionTotemsAndSecondPhase(TestContext test){
        ServerWorld w=test.getWorld();
        BlockPos base=test.getAbsolutePos(new BlockPos(3200,58,6400));
        BlockPos center=base.add(7,-1,0);int radius=14;
        java.util.Map<BlockPos,BlockState> old=new java.util.HashMap<>();
        for(BlockPos pos:BlockPos.iterate(center.add(-radius,0,-radius),center.add(radius,4,radius)))
            old.put(pos.toImmutable(),w.getBlockState(pos));
        SeekRaidGameTest.floor(w,center,radius);
        SeekRaidGameTest.whenArenaReady(test,center,radius,()->exercise(test,base,old));
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_overlap",tickLimit=260)
    public void lethalCastOverlapsAndReloads(TestContext test){
        var w=test.getWorld();var base=test.getAbsolutePos(new BlockPos(2800,56,6800));
        SeekRaidGameTest.floor(w,base.down(),11);
        SeekRaidGameTest.whenArenaReady(test,base,11,()->{
            List<Entity> all=new ArrayList<>();Vec3d pos=Vec3d.ofBottomCenter(base);
            try{
                var a=Duskbinder.create(w,pos.add(-3,0,0));var b=Duskbinder.create(w,pos.add(3,0,0));
                test.assertTrue(a!=null&&b!=null,"Two casters must spawn on an empty test platform");
                all.add(a);all.add(b);a.setAiDisabled(true);b.setAiDisabled(true);
                var pig=mob(w,EntityType.PIG,pos,all);
                a.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(Duskbinder.isPhaseTwo(a)&&Duskbinder.hasWardLife(pig),"A lethal strike before the opening ritual must create a sphere and bless its living occupants");
                b.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(Duskbinder.isPhaseTwo(b),"A second captain may independently use his phase transition in the same area");
                pig.timeUntilRegen=0;pig.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(pig.isAlive()&&!Duskbinder.hasWardLife(pig),"Two overlapping wards may hold only one magic charge");
                pig.timeUntilRegen=0;pig.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(!pig.isAlive(),"An overlapping pulse must not silently stack another life");

                var saved=new net.minecraft.nbt.NbtCompound();b.writeNbt(saved);b.discard();
                var loaded=EntityType.EVOKER.create(w);loaded.readNbt(saved);all.add(loaded);test.assertTrue(w.spawnEntity(loaded),"The phase-II evoker must reload");
                test.assertTrue(Duskbinder.isPhaseTwo(loaded)&&loaded.getMaxHealth()==112,"Rejoining the world must restore the synchronized phase and increased maximum health");
                loaded.timeUntilRegen=0;loaded.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(!loaded.isAlive(),"Reloading must not restore the already spent captain resurrection");
                test.complete();
            }finally{for(Entity e:all)e.discard();}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_sources",tickLimit=280)
    public void brokenAndDeadTotemsRevokeOnlyTheirOwnGifts(TestContext test){
        var w=test.getWorld();var base=test.getAbsolutePos(new BlockPos(2,76,2));
        SeekRaidGameTest.floor(w,base.down(),24);
        SeekRaidGameTest.whenArenaReady(test,base,24,()->{
            List<Entity> all=new ArrayList<>();Vec3d pos=Vec3d.ofBottomCenter(base);
            try{
                var a=Duskbinder.create(w,pos.add(-10,0,0));var b=Duskbinder.create(w,pos.add(10,0,0));
                var brokenEarly=Duskbinder.create(w,pos.add(0,0,26));
                test.assertTrue(a!=null&&b!=null&&brokenEarly!=null,"The three casters must spawn");all.add(a);all.add(b);all.add(brokenEarly);
                var own=mob(w,EntityType.PIG,pos.add(-19,0,0),all);var shared=mob(w,EntityType.COW,pos,all);
                var other=mob(w,EntityType.SHEEP,pos.add(19,0,0),all);var late=mob(w,EntityType.CHICKEN,pos.add(0,0,28),all);
                var uuid=java.util.UUID.randomUUID();
                var logout=SeekRaidGameTest.player(w,uuid,"AwayFromWard",base.west(17));all.add(logout);
                test.assertTrue(w.spawnEntity(logout),"Could not place the player who will disconnect before the break");
                a.damage(w.getDamageSources().generic(),1000);b.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(Duskbinder.hasWardLife(own)&&Duskbinder.hasWardLife(shared)&&Duskbinder.hasWardLife(other),"The first phase gifts must be active");

                test.assertTrue(Duskbinder.hasWardLife(logout),"The player must initially hold the ward's charge");
                logout.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
                test.assertTrue(Duskbinder.hasWardLife(logout),"Logging out alone must preserve the gift while its sponsor survives");
                own.setPosition(pos.add(-34,0,0));var save=new net.minecraft.nbt.NbtCompound();own.writeNbt(save);
                own.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                var manager=w.getServer().getOverworld().getPersistentStateManager();
                var stored=DuskbinderGifts.get(w).writeNbt(new net.minecraft.nbt.NbtCompound());
                manager.set("cataclysm_dusk_ward_gifts",DuskbinderGifts.fromNbt(stored));
                test.assertTrue(Duskbinder.breakWardTotem(w,a)&&!Duskbinder.breakWardTotem(w,a),"A single hit must break the totem and subsequent hits must do nothing");
                test.assertTrue(!Duskbinder.wardTotemEnabled(a)&&a.isAlive()&&Duskbinder.isPhaseTwo(a),"Breaking the source must leave the captain's phase intact");

                var login=SeekRaidGameTest.player(w,uuid,"AwayFromWard",base);
                test.assertTrue(!Duskbinder.hasWardLife(login),"A player who was offline when the source broke must not recover with its magic totem on reconnect");
                var back=EntityType.PIG.create(w);back.readNbt(save);back.setPosition(pos.add(-19,0,0));all.add(back);
                test.assertTrue(w.spawnEntity(back)&&!Duskbinder.hasWardLife(back),"A departed, unloaded recipient must lose its charge and cannot regain it by re-entering");
                test.assertTrue(Duskbinder.hasWardLife(shared)&&Duskbinder.hasWardLife(other),"A different live source must keep its gift active in an overlapping ward");
                back.timeUntilRegen=0;back.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(!back.isAlive(),"A revoked magical totem must be unable to save its recipient");
                other.setPosition(pos.add(40,0,0));b.timeUntilRegen=0;b.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(!b.isAlive()&&!Duskbinder.hasWardLife(other)&&!Duskbinder.hasWardLife(shared),"Caster death revokes its gifts even outside its sphere");

                test.assertTrue(Duskbinder.breakWardTotem(w,brokenEarly),"An intact first-phase source should be breakable");
                brokenEarly.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(brokenEarly.isAlive()&&Duskbinder.isPhaseTwo(brokenEarly)&&!Duskbinder.hasWardLife(late),"A broken first-phase source may still resurrect its caster but cannot grant a ward gift");
                var nbt=new net.minecraft.nbt.NbtCompound();brokenEarly.writeNbt(nbt);
                var reloaded=EntityType.EVOKER.create(w);reloaded.readNbt(nbt);
                test.assertTrue(!Duskbinder.wardTotemEnabled(reloaded),"Reloading the caster cannot restore a broken ward totem");

                var phaseTwo=Duskbinder.create(w,pos.add(0,0,-12));test.assertTrue(phaseTwo!=null,"The fourth caster must spawn");all.add(phaseTwo);
                phaseTwo.damage(w.getDamageSources().generic(),1000);
                test.assertTrue(Duskbinder.isPhaseTwo(phaseTwo)&&Duskbinder.hasWardLife(shared),"An active phase-II shell must sponsor the nearby cow");
                shared.setPosition(pos.add(0,0,-34));
                Duskbinder.shatterWard(phaseTwo,phaseTwo.getPos().add(16,.9,0));
                test.assertTrue(!Duskbinder.hasWardLife(shared)&&Duskbinder.activeWard(phaseTwo)==null&&!Duskbinder.wardTotemEnabled(phaseTwo)
                        &&phaseTwo.isAlive()&&Duskbinder.isPhaseTwo(phaseTwo),"Destroying a phase-II ward must revoke even departed recipients without killing the captain");
                test.complete();
            }finally{for(Entity e:all)e.discard();}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_beam",tickLimit=560)
    public void fourDifferentSorcerersMustMaintainTheirBeamsToShatterOneWard(TestContext test){
        var w=test.getWorld();var base=test.getAbsolutePos(new BlockPos(2,84,2));
        SeekRaidGameTest.floor(w,base.down(),26);
        SeekRaidGameTest.whenArenaReady(test,base,24,()->{
            List<Entity> all=new ArrayList<>();var pos=Vec3d.ofBottomCenter(base);
            var boss=Duskbinder.create(w,pos);test.assertTrue(boss!=null,"Duskbinder must spawn");boss.setAiDisabled(true);all.add(boss);
            var target=mob(w,EntityType.VILLAGER,pos.add(5,0,3),all);boss.setTarget(target);
            var pillager=mob(w,EntityType.PILLAGER,pos.add(5,0,0),all);
            var ps=new net.minecraft.server.network.ServerPlayerEntity[4];
            var starts=List.of(base.west(24),base.east(24),base.north(24),base.south(24));float[] yaw={-90,90,0,180};
            for(int i=0;i<ps.length;i++){
                var p=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"WardBeam"+i,starts.get(i));ps[i]=p;
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                        parzival.cataclysm.character.build.power.sorcery.SorceryEffects.SORCERY,2000,0,false,false,false));
                p.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
                var from=Vec3d.ofBottomCenter(starts.get(i));p.refreshPositionAndAngles(from.x,from.y,from.z,yaw[i],0);p.setHeadYaw(yaw[i]);
                test.assertTrue(w.spawnEntity(p),"Could not place a Sorcery player");all.add(p);
                // Held input is advanced by the Sorcery tick for online players.
                w.getServer().getPlayerManager().getPlayerList().add(p);
            }
            var sorcery=parzival.cataclysm.character.build.power.sorcery.Sorcery.INSTANCE;
            boolean[] done={false},turnedAway={false},reset={false};int[] history={0},restart={0};long started=test.getTick();
            Runnable cleanup=()->{
                done[0]=true;
                w.getServer().getPlayerManager().getPlayerList().removeAll(List.of(ps));
                for(Entity e:all)e.discard();
            };
            test.runAtEveryTick(()->{
                if(done[0])return;
                try{
                    int age=(int)(test.getTick()-started);int count=parzival.cataclysm.character.build.power.sorcery.DuskWardClash.attackingBeams(boss);
                    if(age==27){test.assertTrue(Duskbinder.activeWard(boss)!=null&&pillager.getArmor()>=4,"A real ward must be available");sorcery.onSecondary(ps[0]);}
                    if(age==81)sorcery.onSecondaryUp(ps[0],54);
                    if(age==84){
                        test.assertTrue(count==1&&Duskbinder.wardCrackStage(boss)==0,"One player can only ripple the glass");
                        sorcery.onSecondary(ps[1]);sorcery.onSecondary(ps[2]);
                    }
                    if(age==138){sorcery.onSecondaryUp(ps[1],54);sorcery.onSecondaryUp(ps[2],54);}
                    if(age==141){
                        test.assertTrue(count==3&&Duskbinder.wardCrackStage(boss)==0,"Three players still cannot damage the ward");
                        sorcery.onSecondary(ps[3]);
                    }
                    if(age==195||age==289)sorcery.onSecondaryUp(ps[3],54);
                    if(!turnedAway[0]&&Duskbinder.wardCrackStage(boss)==1){
                        test.assertTrue(count==4,"Only four simultaneous real player channels can crack the shell");
                        var roots=Duskbinder.wardCrackPoints(boss);var ward=Duskbinder.activeWard(boss);
                        test.assertTrue(roots.size()==4 && roots.stream().allMatch(p->Math.abs(p.distanceTo(ward.center())-ward.radius())<.005),
                                "Each of the four player beams must seed a crack on the real surface");
                        for(int i=0;i<4;i++)for(int j=0;j<i;j++)
                            test.assertTrue(roots.get(i).distanceTo(roots.get(j))>10,"Opposite and adjacent casters need distinct actual fracture points");
                        turnedAway[0]=true;ps[3].setYaw(0);ps[3].setHeadYaw(0);
                    }
                    if(turnedAway[0]&&count==3&&Duskbinder.wardCrackStage(boss)==0){
                        test.assertTrue(Duskbinder.wardCrackPoints(boss).isEmpty(),"Reset must retire every fracture root");
                        reset[0]=true;
                    }
                    if(age==235){
                        test.assertTrue(reset[0]&&!Duskbinder.wardShattered(boss),"Losing the fourth channel must reset cracks and pressure");
                        ps[3].setYaw(180);ps[3].setHeadYaw(180);sorcery.onSecondary(ps[3]);
                    }
                    if(age>235&&count==4){
                        if(restart[0]==0)restart[0]=age;
                        int stage=Duskbinder.wardCrackStage(boss);
                        int elapsed=parzival.cataclysm.character.build.power.sorcery.DuskWardClash.pressureTicks(boss,Duskbinder.activeWard(boss).opening());
                        test.assertTrue(stage==(elapsed<30?0:elapsed<100?1:elapsed<175?2:3),
                                "The actual shell must change stage at 30, 100 and 175 ticks; observed stage "+stage+" at "+elapsed);
                        history[0]|=1<<stage;
                    }
                    if(Duskbinder.wardShattered(boss)){
                        test.assertTrue(restart[0]>0&&age-restart[0]>=238&&age-restart[0]<=241&&(history[0]&14)==14,
                            "Four real players must hold the full twelve seconds again and pass all three crack stages");
                        test.assertTrue(Duskbinder.activeWard(boss)==null&&!Duskbinder.wardTotemEnabled(boss)&&count==0,"Breach must retire every attacking beam");
                        var nbt=new net.minecraft.nbt.NbtCompound();boss.writeNbt(nbt);
                        var copy=EntityType.EVOKER.create(w);copy.readNbt(nbt);
                        test.assertTrue(Duskbinder.wardShattered(copy),"Saving and reloading must not repair a shattered ward");
                        cleanup.run();test.complete();return;
                    }
                    test.assertTrue(age<545,"Four-player beam failed to shatter; age="+age+" count="+count+" stages="+history[0]+" reset="+reset[0]);
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_command_defenses",tickLimit=500)
    public void defenseCommandsShootIntoTheShellAndWalkAcrossIt(TestContext test){
        var w=test.getWorld();var p=test.getAbsolutePos(new BlockPos(0,84,7500));var at=Vec3d.ofBottomCenter(p);
        SeekRaidGameTest.floor(w,p.down(),30);
        Runnable[] sample={()->{}};test.runAtEveryTick(()->sample[0].run());
        SeekRaidGameTest.whenArenaReady(test,p,27,()->{
            // The crater now opens in the detonation tick. Leave solid subsoil below the floating test pad.
            for(var ground:BlockPos.iterate(p.add(-24,-4,-24),p.add(24,-4,24)))w.setBlockState(ground,net.minecraft.block.Blocks.STONE.getDefaultState());
            var caller=w.getServer().getCommandSource().withWorld(w).withPosition(at);
            java.util.function.ToIntFunction<String> play=id->{
                try{return w.getServer().getCommandManager().getDispatcher().execute("illagerrts captain_event duskbinder "+id,caller);}
                catch(com.mojang.brigadier.exceptions.CommandSyntaxException ex){throw new AssertionError(ex);}
            };
            var box=net.minecraft.util.math.Box.of(at,74,40,74);
            test.assertTrue(play.applyAsInt("projectile_block")==1 && play.applyAsInt("slow_intruder")==1,"Both defense commands must run in an empty arena");
            var boss=w.getEntitiesByClass(EvokerEntity.class,box,Duskbinder::isCaptain).get(0);
            var ward=Duskbinder.activeWard(boss);
            var arrow=w.getEntitiesByClass(net.minecraft.entity.projectile.ArrowEntity.class,box,a->true).get(0);
            var husk=w.getEntitiesByClass(net.minecraft.entity.mob.HuskEntity.class,box,h->h.hasCustomName()&&h.getName().getString().equals("Practice Intruder")).get(0);
            test.assertTrue(arrow.getPos().distanceTo(ward.center())>ward.radius() && husk.getPos().distanceTo(ward.center())>ward.radius(),"The arrow and intruder must begin outside the ward");
            boolean[] bounced={false},slowed={false},done={false};int start=boss.age;
            Vec3d initial=husk.getPos();double[] closest={Double.POSITIVE_INFINITY},walked={0};
            sample[0]=()->{
                if(done[0])return;
                var live=Duskbinder.activeWard(boss);var center=live==null?ward.center():live.center();
                double radius=live==null?ward.radius():live.radius();
                var normal=arrow.getPos().subtract(center);
                bounced[0]|=normal.dotProduct(arrow.getVelocity())>0 && normal.length()>=radius;
                var rel=husk.getBoundingBox().getCenter().subtract(center);
                closest[0]=Math.min(closest[0],rel.length());walked[0]=Math.max(walked[0],husk.getPos().subtract(initial).horizontalLength());
                var effect=husk.getStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS);
                slowed[0]|=live!=null && effect!=null && effect.getAmplifier()>=5 && rel.length()<=radius && walked[0]>.8;
                if(!(bounced[0]&&slowed[0]) && boss.age-start<140)return;
                done[0]=true;
                try{test.assertTrue(bounced[0]&&slowed[0],"The real arrow must bounce and the moving intruder must walk into the slowdown: arrow="+bounced[0]+", intrusion="+slowed[0]+", relative="+rel+", radius="+radius+", closest="+closest[0]+", walked="+walked[0]+", live="+(live!=null)+", targetable="+parzival.cataclysm.character.build.power.illagerrts.raid.RaidCaptains.canAttack(boss,husk)+", navigationIdle="+husk.getNavigation().isIdle());
                    Duskbinder.shatterWard(boss,ward.center().add(ward.radius(),0,0));
                    test.assertTrue(play.applyAsInt("corruption")==1&&Duskbinder.activeWard(boss)==null
                            && !w.getEntitiesByClass(IronGolemEntity.class,box,Duskbinder::isBoundGolem).isEmpty(),
                            "The corruption command must still corrupt a golem after the shell is gone");
                }
                finally{arrow.discard();husk.discard();boss.discard();}test.complete();
            };
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_command_playback",tickLimit=455)
    public void commandPlaybackShowsTheWardClashAndOtherEvokerSpells(TestContext test){
        var w=test.getWorld();var base=test.getAbsolutePos(new BlockPos(576,86,-640));
        SeekRaidGameTest.floor(w,base.down(),26);
        SeekRaidGameTest.whenArenaReady(test,base,24,()->{
            var at=Vec3d.ofBottomCenter(base);
            var caller=w.getServer().getCommandSource().withWorld(w).withPosition(at);
            var manager=w.getServer().getCommandManager();
            var dispatcher=manager.getDispatcher();
            java.util.function.ToIntFunction<String> play=id->{
                try{return dispatcher.execute("illagerrts captain_event duskbinder "+id,caller);}
                catch(com.mojang.brigadier.exceptions.CommandSyntaxException ex){throw new AssertionError(ex);}
            };
            var box=net.minecraft.util.math.Box.of(at,68,40,68);
            test.assertTrue(play.applyAsInt("ward")==1,"The ward command must start a captain from open ground");
            var boss=w.getEntitiesByClass(EvokerEntity.class,box,Duskbinder::isCaptain).get(0);
            try{
                test.assertTrue(Duskbinder.activeWard(boss)!=null,"Commanded ward must be real");
                test.assertTrue(play.applyAsInt("corruption")==1&&
                    !w.getEntitiesByClass(IronGolemEntity.class,box,Duskbinder::isBoundGolem).isEmpty(),
                    "In an empty arena corruption must supply and bind a real iron golem");
                test.assertTrue(play.applyAsInt("giant_fang")==1,"A real giant fang must be queued on solid ground");
                test.assertTrue(play.applyAsInt("phase_two")==1&&Duskbinder.isPhaseTwo(boss),"Phase two must use the real single revival");
                test.assertTrue(play.applyAsInt("phase_two")==0,"A real second phase cannot be spent twice");
                test.assertTrue(play.applyAsInt("totem_hit")==1 && Duskbinder.wardTotemHits(boss)==1,
                    "One repeated-use event must replay a single direct hit");
                test.assertTrue(play.applyAsInt("totem_break")==1 && Duskbinder.wardTotemHits(boss)==2 && Duskbinder.activeWard(boss)!=null,
                    "The break sequence should start visibly from current damage, with the ward still protecting its occupants");
                test.assertTrue(play.applyAsInt("beam_clash")==1,"A console caller with no power or entity must be able to watch the clash");
                test.assertTrue(play.applyAsInt("beam_clash")==0,"A second command must not steal an active clash");
            }catch(Throwable failure){boss.discard();throw failure;}
            var echoes=w.getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class,box,
                    e->e.hasCustomName()&&e.getCustomName().getString().equals("Sorcery Echo"));
            test.assertTrue(echoes.size()==1,"Exactly one casting echo must be present");
            var echo=echoes.get(0);
            int[] cracks={0};boolean[] sawFang={false},done={false},overload={false};
            var ensemble=new ArrayList<net.minecraft.entity.decoration.ArmorStandEntity>();
            long start=test.getTick();
            Runnable cleanup=()->{
                done[0]=true;
                for(Entity e:w.getOtherEntities(null,box,v->v==boss||v==echo||v.getCommandTags().stream().anyMatch(t->t.startsWith("cataclysm_event_until_"))))
                    e.discard();
            };
            test.runAtEveryTick(()->{
                if(done[0])return;
                try{
                    int age=(int)(test.getTick()-start);
                    if(!overload[0]&&age>=16)
                        test.assertTrue(!Duskbinder.wardTotemEnabled(boss)&&Duskbinder.activeWard(boss)!=null,"Final replayed hit removes the crown but leaves the shell intact");
                    if(!overload[0])
                        test.assertTrue(Duskbinder.wardCrackStage(boss)==0&&!Duskbinder.wardShattered(boss),"A solo echo cannot crack the shell");
                    if(!overload[0]&&echo.isRemoved()){
                        test.assertTrue(age>=79&&play.applyAsInt("shield_overload")==1,"The finite solo demonstration must finish and release the captain");
                        ensemble.addAll(w.getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class,box,
                                e->e.hasCustomName()&&e.getCustomName().getString().equals("Sorcery Echo")));
                        test.assertTrue(ensemble.size()==4,"Overload must stage four distinct casters");
                        overload[0]=true;
                    }
                    cracks[0]|=1<<Duskbinder.wardCrackStage(boss);
                    if(!sawFang[0]&&age<30)
                        sawFang[0]=!w.getEntitiesByClass(EvokerFangsEntity.class,box,Duskbinder::giant).isEmpty();
                    if(Duskbinder.wardShattered(boss)){
                        test.assertTrue(overload[0]&&(cracks[0]&14)==14&&age>=318,"All three crack stages must precede the four-echo shatter");
                        test.assertTrue(sawFang[0]&&ensemble.stream().allMatch(Entity::isRemoved),"The giant fang must spawn and every finished echo must be removed");
                        test.assertTrue(!boss.isAlive() && Duskbinder.activeWard(boss)==null && !Duskbinder.wardTotemEnabled(boss),
                            "The broken crown must leave this captain dead and its spent ward closed");
                        cleanup.run();test.complete();return;
                    }
                    test.assertTrue(age<355,"Playback did not finish its native ward clash. Crack mask: "+cracks[0]);
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_overload_commands",tickLimit=515)
    public void twoAndThreeBeamPreviewsStaySeparateAndShortcutsStageBothOverloads(TestContext test){
        var w=test.getWorld();var a=test.getAbsolutePos(new BlockPos(576,88,-768));var b=a.east(96);
        SeekRaidGameTest.floor(w,a.down(),25);SeekRaidGameTest.floor(w,b.down(),25);
        SeekRaidGameTest.whenArenaReady(test,a,24,()->SeekRaidGameTest.whenArenaReady(test,b,24,()->{
            var at=Vec3d.ofBottomCenter(a);var bt=Vec3d.ofBottomCenter(b);
            var caller=w.getServer().getCommandSource().withWorld(w);
            var dispatcher=w.getServer().getCommandManager().getDispatcher();
            java.util.function.BiFunction<Vec3d,String,Integer> play=(origin,id)->{
                try{return dispatcher.execute("illagerrts captain_event duskbinder "+id,caller.withPosition(origin));}
                catch(com.mojang.brigadier.exceptions.CommandSyntaxException ex){throw new AssertionError(ex);}
            };
            test.assertTrue(play.apply(at,"two_beams")==1&&play.apply(bt,"three_beams")==1,"Both team sizes need stand-alone demos");
            var bossA=w.getEntitiesByClass(EvokerEntity.class,net.minecraft.util.math.Box.of(at,52,30,52),Duskbinder::isCaptain).get(0);
            var bossB=w.getEntitiesByClass(EvokerEntity.class,net.minecraft.util.math.Box.of(bt,52,30,52),Duskbinder::isCaptain).get(0);
            var hp=bossB.getHealth();int[] first={0};boolean[] staged={false},done={false};
            long start=test.getTick();
            Runnable cleanup=()->{done[0]=true;bossA.discard();bossB.discard();};
            test.runAtEveryTick(()->{
                if(done[0])return;
                try{
                    int age=(int)(test.getTick()-start);
                    int n=parzival.cataclysm.character.build.power.sorcery.DuskWardClash.attackingBeams(bossA);
                    int m=parzival.cataclysm.character.build.power.sorcery.DuskWardClash.attackingBeams(bossB);
                    if(!staged[0]){
                        test.assertTrue(Duskbinder.wardCrackStage(bossA)==0&&Duskbinder.wardCrackStage(bossB)==0,
                                "Two and three beams on separate wards must never combine");
                        if(n==2&&m==3)first[0]++;
                        if(n==0&&m==0){
                            test.assertTrue(first[0]>=77&&age<85,"Both finite demonstrations must hold only their own beams for four seconds");
                            test.assertTrue(play.apply(at,"overload_with_totem")==1&&Duskbinder.wardTotemEnabled(bossA),"The intact shortcut must stage four beams while retaining the crown");
                            test.assertTrue(play.apply(bt,"overload_without_totem")==1 && Duskbinder.wardTotemHits(bossB)==1 && Duskbinder.wardTotemEnabled(bossB),
                                "The unprotected showcase starts with a visible first crown strike");
                            staged[0]=true;
                        }
                    }else if(age>=115&&!Duskbinder.wardShattered(bossB)){
                        test.assertTrue(!Duskbinder.wardTotemEnabled(bossB) && (Duskbinder.wardTotemEnabled(bossA)||Duskbinder.wardShattered(bossA)),
                            "Only the uncrowned shortcut must have played all three strikes. Age="+age+", A="+Duskbinder.wardTotemHits(bossA)+", B="+Duskbinder.wardTotemHits(bossB)+", channels="+n+"/"+m);
                    }else if(Duskbinder.wardShattered(bossA)&&Duskbinder.wardShattered(bossB)){
                        test.assertTrue(Duskbinder.isPhaseTwo(bossA)&&!Duskbinder.isPhaseTwo(bossB)&&bossB.getHealth()<hp,
                                "The intact shortcut must spend the crown; the broken shortcut must instead injure the caster");
                        test.assertTrue(n==0&&m==0,"All eight staged beams must be retired");
                        cleanup.run();test.complete();return;
                    }
                    test.assertTrue(age<360,"Both overload shortcuts should complete. Counts="+n+","+m+"; staged="+staged[0]);
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        }));
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_chunk",tickLimit=700)
    public void actualChunkUnloadWithWardAndVexesThenReload(TestContext test){
        var w=test.getWorld();var far=test.getAbsolutePos(new BlockPos(8650,0,4570));
        int cx=far.getX()>>4,cz=far.getZ()>>4;
        var base=new BlockPos((cx<<4)+8,192,(cz<<4)+8);var pos=Vec3d.ofBottomCenter(base);
        // GameTest's fast server defers natural section eviction without a travelling player.
        // Drive the same vanilla entity-section transitions the chunk ticket manager invokes.
        final net.minecraft.server.world.ServerEntityManager<?> sections=entitySections(w);
        var chunk=new net.minecraft.util.math.ChunkPos(base);
        forceWardArea(w,cx,cz,true);
        SeekRaidGameTest.whenArenaReady(test,base,3,()->{
            List<Entity> all=new ArrayList<>();var c=Duskbinder.create(w,pos);
            test.assertTrue(c!=null,"The chunk test captain must spawn");all.add(c);c.setAiDisabled(true);c.setNoGravity(true);
            var p=mob(w,EntityType.PILLAGER,pos.add(2,0,2),all);var target=mob(w,EntityType.VILLAGER,pos.add(3,0,-2),all);
            c.setTarget(target);int[] phase={0},since={0};boolean[] done={false};long start=test.getTick();
            Runnable cleanup=()->{done[0]=true;
                for(Entity old:all){var live=w.getEntity(old.getUuid());if(live!=null)live.discard();}
                forceWardArea(w,cx,cz,false);
            };
            test.runAtEveryTick(()->{
                if(done[0])return;int age=(int)(test.getTick()-start);
                try{
                    if(phase[0]==0&&age>=24){
                        var zone=Duskbinder.activeWard(c);
                        var guards=w.getEntitiesByClass(VexEntity.class,c.getBoundingBox().expand(15),Duskbinder::isGuardian);
                        var crowns=w.getEntitiesByClass(WardTotemEntity.class,c.getBoundingBox().expand(25),a->c.getUuid().equals(a.casterId()));
                        test.assertTrue(zone!=null&&guards.size()==2&&crowns.size()==1&&p.getArmor()>=4,"The chunk must contain the ward, physical crown, allies and both guardians");
                        var crown=crowns.get(0);
                        var striker=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"CrownWitness",base.up(15));
                        striker.setPosition(crown.getBoundingBox().getCenter().add(-2,-1.62,0));
                        test.assertTrue(crown.damage(w.getDamageSources().playerAttack(striker),1)&&crown.getHitStage()==1,"The crown must be chipped before saving");
                        c.setTarget(null);target.discard(); // No combat can trigger a fresh cast after reload.
                        for(var vex:guards){vex.setAiDisabled(true);vex.setPosition(pos.add(.5,1.3,0));all.add(vex);}
                        forceWardArea(w,cx,cz,false);
                        since[0]=age;phase[0]=1;
                    }else if(phase[0]==1&&age==since[0]+12){
                        sections.updateTrackingStatus(chunk,net.minecraft.world.entity.EntityTrackingStatus.HIDDEN);
                        sections.tick();
                    }else if(phase[0]==1&&w.getEntity(c.getUuid())==null&&w.getEntity(p.getUuid())==null&&c.isRemoved()){
                        test.assertTrue(Duskbinder.activeWard(c)==null&&p.getArmor()==0,"Chunk unload must drop the stale ward and all temporary armor");
                        phase[0]=2;since[0]=age;
                    }else if(phase[0]==2&&age-since[0]>=5){
                        forceWardArea(w,cx,cz,true);
                        sections.updateTrackingStatus(chunk,net.minecraft.world.entity.EntityTrackingStatus.TICKING);phase[0]=3;
                    }else if(phase[0]==3&&w.getEntity(c.getUuid()) instanceof EvokerEntity copy&&w.getEntity(p.getUuid()) instanceof PillagerEntity ally){
                        test.assertTrue(copy!=c&&ally!=p,"The entities must be loaded back from saved chunk data");
                        if(Duskbinder.activeWard(copy)!=null&&ally.getArmor()>=4){
                            var crowns=w.getEntitiesByClass(WardTotemEntity.class,copy.getBoundingBox().expand(24),a->copy.getUuid().equals(a.casterId()));
                            test.assertTrue(crowns.size()==1&&crowns.get(0).getHitStage()==1&&ally.getArmor()==4,
                                    "Reload must restore one chipped crown and exactly one armor bonus without a target");
                            cleanup.run();test.complete();return;
                        }
                    }
                    test.assertTrue(age<650,"Vanilla chunk unload/load did not complete, phase="+phase[0]+" tracked="+(w.getEntity(c.getUuid())!=null)
                            +" removed="+c.isRemoved()+" allyTracked="+(w.getEntity(p.getUuid())!=null)+" loaded="+sections.isLoaded(chunk.toLong()));
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        });
    }

    private static net.minecraft.server.world.ServerEntityManager<?> entitySections(ServerWorld world){
        for(var field:ServerWorld.class.getDeclaredFields())if(field.getType()==net.minecraft.server.world.ServerEntityManager.class)
            try{field.setAccessible(true);return (net.minecraft.server.world.ServerEntityManager<?>)field.get(world);}
            catch(ReflectiveOperationException e){throw new AssertionError(e);}
        throw new AssertionError("Vanilla world entity section manager missing");
    }

    private static void forceWardArea(ServerWorld w,int x,int z,boolean force){
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
            w.setChunkForced(x+dx,z+dz,force);if(force)w.getChunk(x+dx,z+dz);
        }
    }

    private void exercise(TestContext test,BlockPos base,java.util.Map<BlockPos,BlockState> old){
        ServerWorld w=test.getWorld();Vec3d origin=Vec3d.ofBottomCenter(base);
        var manager=w.getServer().getOverworld().getPersistentStateManager();var previous=RtsState.get(w.getServer());
        manager.set("cataclysm_illager_rts",new RtsState());
        List<Entity> all=new ArrayList<>();
        // A village raid can keep ticking after its commander has walked well beyond hostile despawn range.
        var distant=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"DistantWitness",test.getAbsolutePos(new BlockPos(0,8,0)));
        test.assertTrue(w.spawnEntity(distant),"Could not place distant survival player");all.add(distant);
        var c=Duskbinder.create(w,origin);test.assertTrue(c!=null,"Duskbinder must spawn on clear ground");all.add(c);c.setAiDisabled(true);
        test.assertTrue(((Duskbinder.CasterMark)c).cataclysm$duskRenderer(),"The captain must switch to the Lodestone spell renderer");
        var ordinary=EntityType.EVOKER.create(w);
        var ordinaryFang=new EvokerFangsEntity(w,origin.x,origin.y,origin.z,0,20,ordinary);
        test.assertTrue(!((Duskbinder.CasterMark)ordinary).cataclysm$duskRenderer()&&!((Duskbinder.Giant)ordinaryFang).cataclysm$quietFang(),
                "Ordinary evokers and their fangs must keep vanilla spell particles");
        var captainFang=new EvokerFangsEntity(w,origin.x,origin.y,origin.z,0,500,c);
        w.spawnEntity(captainFang);all.add(captainFang);
        test.assertTrue(((Duskbinder.Giant)captainFang).cataclysm$quietFang()&&!Duskbinder.giant(captainFang),
                "Even a normal-sized fang cast by the Duskbinder must use its model without vanilla particles");
        var g=mob(w,EntityType.IRON_GOLEM,origin.add(-2,0,2),all);
        VillagerEntity villager=mob(w,EntityType.VILLAGER,origin.add(0,0,5),all);
        var first=mob(w,EntityType.PILLAGER,origin.add(6,0,0),all);
        var next=mob(w,EntityType.PILLAGER,origin.add(12,0,0),all);
        var last=mob(w,EntityType.PILLAGER,origin.add(18,0,0),all);
        var animal=mob(w,EntityType.COW,origin.add(-2,0,-2),all);
        var outside=mob(w,EntityType.SHEEP,origin.add(-2,16,-2),all);
        var protectedPlayer=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"WardAlly",base.add(3,0,-3));
        SeekRaidGameTest.equipBook(protectedPlayer);test.assertTrue(w.spawnEntity(protectedPlayer),"Could not place allied book wearer");all.add(protectedPlayer);
        var visitor=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"WardVisitor",base.add(-2,0,3));
        visitor.setStackInHand(net.minecraft.util.Hand.OFF_HAND,new net.minecraft.item.ItemStack(net.minecraft.item.Items.TOTEM_OF_UNDYING));
        test.assertTrue(w.spawnEntity(visitor),"Could not place unallied player");all.add(visitor);
        c.setTarget(villager); Vec3d anchor=g.getPos();
        Runnable cleanup=()->{
            for(var entity:all)entity.discard();
            old.forEach((p,v)->w.setBlockState(p,v,Block.NOTIFY_LISTENERS));
            manager.set("cataclysm_illager_rts",previous);
        };
        // Always release the altered test fixtures before reporting a failed scheduled assertion.
        java.util.function.Consumer<Runnable> check=task->{try{task.run();}catch(Throwable t){cleanup.run();throw t;}};
        test.waitAndRun(8,()->check.accept(()->{
            var guards=w.getEntitiesByClass(VexEntity.class,c.getBoundingBox().expand(12),Duskbinder::isGuardian);
            var around=w.getEntitiesByClass(VexEntity.class,c.getBoundingBox().expand(80),v->true);
            test.assertTrue(guards.size()>=2,"The Duskbinder must have two guardian vexes; found="+guards.size()
                    +" allVex="+around.stream().map(v->v.getUuid()+"@"+v.getPos()+" tags="+v.getCommandTags()+" owner="+(v.getOwner()==null?null:v.getOwner().getUuid())).toList()
                    +" captain="+c.getUuid()+" pos="+c.getPos()+" age="+c.age+" alive="+c.isAlive()+" removed="+c.isRemoved()
                    +" tracked="+(w.getEntity(c.getUuid())==c)+" tags="+c.getCommandTags()+" bbox="+c.getBoundingBox().expand(12)
                    +" testTick="+test.getTick()+" worldTime="+w.getTime()+" difficulty="+w.getDifficulty());
            guards.forEach(v->{v.setAiDisabled(true);all.add(v);});
        }));
        test.waitAndRun(43,()->check.accept(()->{
            test.assertTrue(Duskbinder.isBoundGolem(g)&&Duskbinder.stage(g)>0&&Duskbinder.stage(g)<4,"The golem must freeze while corruption spreads");
            test.assertTrue(villager.hasStatusEffect(StatusEffects.DARKNESS)&&villager.hasStatusEffect(StatusEffects.BLINDNESS),"Eclipse must blind and darken exposed enemies");
            test.assertTrue(!first.hasStatusEffect(StatusEffects.DARKNESS),"Pillagers must be spared");
            g.setVelocity(.55,0,.2);
        }));
        test.waitAndRun(56,()->check.accept(()->test.assertTrue(g.squaredDistanceTo(anchor)<.02,"The golem must remain at the start of its channel")));
        test.waitAndRun(69,()->check.accept(()->{
            test.assertTrue(Duskbinder.stage(g)==4&&!RaidCaptains.canAttack(c,g),"The completed golem must change allegiance");
            g.setTarget(c);test.assertTrue(g.getTarget()!=c,"A bound golem must refuse its summoner");
        }));
        test.waitAndRun(101,()->check.accept(()->{
            test.assertTrue(last.getArmor()==0&&first.getArmor()>=4&&next.getArmor()>=4,"Ward protection must end at the sphere with no infection hopping outwards");
            test.assertTrue(protectedPlayer.getArmor()>=4&&visitor.getArmor()==0,"Only allied players get combat buffs");
            test.assertTrue(first.hasStatusEffect(StatusEffects.REGENERATION)&&first.getStatusEffect(StatusEffects.REGENERATION).getAmplifier()==1
                &&c.hasStatusEffect(StatusEffects.REGENERATION)&&g.hasStatusEffect(StatusEffects.REGENERATION)
                &&protectedPlayer.hasStatusEffect(StatusEffects.REGENERATION)&&!visitor.hasStatusEffect(StatusEffects.REGENERATION)
                &&!last.hasStatusEffect(StatusEffects.REGENERATION)&&!villager.hasStatusEffect(StatusEffects.REGENERATION),
                "Only the allied captain, raiders, corrupted golems and protected players inside the sphere receive Regeneration II");
            last.setPosition(origin.add(12,0,2));next.setPosition(origin.add(0,20,0));
            var arrow=new ArrowEntity(w,first);arrow.setDamage(2);w.spawnEntity(arrow);all.add(arrow);
            test.assertTrue(arrow.getDamage()>2.6,"Pillagers firing from the ward receive stronger crossbow shots");
        }));
        test.waitAndRun(110,()->check.accept(()->{
            test.assertTrue(last.getArmor()>=4&&next.getArmor()==0,"Entering and leaving above the sphere update ward benefits");
            last.setPosition(origin.add(19,0,0));next.setPosition(origin.add(5,0,1));
        }));
        test.waitAndRun(121,()->check.accept(()->test.assertTrue(!w.getEntitiesByClass(EvokerFangsEntity.class,villager.getBoundingBox().expand(2),f->Duskbinder.giant(f)&&((Duskbinder.Giant)f).cataclysm$quietFang()).isEmpty(),
                "The giant jaw must be a scaled, synchronized animated fang")));
        test.waitAndRun(129,()->check.accept(()->{
            test.assertTrue(villager.hasStatusEffect(StatusEffects.SLOWNESS)&&villager.getHealth()<=338,"The giant jaw must bite and pull its victim");
            test.assertTrue(villager.getY()>=base.getY()-.01,"Pull must not leave the victim embedded in a solid floor");
            c.setPosition(origin.add(3,0,0)); // Phase two must use the caster's new position.
            c.timeUntilRegen=0;c.damage(w.getDamageSources().generic(),1000);
            test.assertTrue(c.isAlive()&&Duskbinder.isPhaseTwo(c)&&c.getMaxHealth()==112&&c.getHealth()==64,"The first lethal hit must start stronger Phase II");
            test.assertTrue(Duskbinder.hasWardLife(villager)&&Duskbinder.hasWardLife(animal)&&Duskbinder.hasWardLife(visitor)&&Duskbinder.hasWardLife(protectedPlayer)
                    && Duskbinder.hasWardLife(first)&&Duskbinder.hasWardLife(g),"All living occupants, friends and enemies, receive one magical totem chance");
            test.assertTrue(!Duskbinder.hasWardLife(last)&&!Duskbinder.hasWardLife(outside)&&!Duskbinder.hasWardLife(c),"The gift snapshots the actual sphere and cannot arm its own caster again");
            net.minecraft.nbt.NbtCompound nbt=new net.minecraft.nbt.NbtCompound();c.writeNbt(nbt);
            test.assertTrue(nbt.getList("Tags",8).toString().contains("cataclysm_dusk_phase_ii"),"Phase II must survive saving and loading the evoker");
            last.setPosition(origin.add(15,0,0));visitor.setPosition(origin.add(22,0,0));
            visitor.timeUntilRegen=0;visitor.damage(w.getDamageSources().generic(),1000);
            test.assertTrue(visitor.isAlive()&&visitor.getHealth()==1&&!Duskbinder.hasWardLife(visitor)&&visitor.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING),
                    "The magical save works outside the ward and leaves the player's real totem untouched");
            animal.timeUntilRegen=0;animal.damage(w.getDamageSources().generic(),1000);
            test.assertTrue(animal.isAlive()&&!Duskbinder.hasWardLife(animal),"A neutral animal must actually receive its magic rescue");
            animal.timeUntilRegen=0;animal.damage(w.getDamageSources().generic(),1000);
            test.assertTrue(!animal.isAlive(),"A single phase pulse cannot supply two extra lives");
        }));
        test.waitAndRun(137,()->check.accept(()->{
            test.assertTrue(last.getArmor()>=4&&!Duskbinder.hasWardLife(last),"A late entrant gets the enlarged phase-II aura but no totem");
            c.timeUntilRegen=0;c.damage(w.getDamageSources().generic(),2000);
            test.assertTrue(!c.isAlive(),"The captain's own second lethal hit must kill him");
        }));
        test.waitAndRun(145,()->check.accept(()->{
            test.assertTrue(!Duskbinder.isBoundGolem(g)&&Duskbinder.stage(g)==0,"Removing the evoker must free the golem");
            test.assertTrue(last.getArmor()==0,"Losing the caster must release its ward buffs");
            test.assertTrue(w.getEntitiesByClass(VexEntity.class,g.getBoundingBox().expand(28),Duskbinder::isGuardian).isEmpty(),"Guarding vexes must depart with their caster");
            cleanup.run();test.complete();
        }));
    }
}
