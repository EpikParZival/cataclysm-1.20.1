package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsState;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;

public final class BeastTamerGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast")
    public void mountedBellowAndFiveSecondPursuit(TestContext ctx){
        var world=ctx.getWorld();var anchor=ctx.getAbsolutePos(new BlockPos(2,32,2));Vec3d base=Vec3d.ofBottomCenter(anchor);
        var original=new LinkedHashMap<BlockPos,BlockState>();var spawned=new ArrayList<Entity>();
        var manager=world.getServer().getOverworld().getPersistentStateManager();
        var old=RtsState.get(world.getServer());
        manager.set("cataclysm_illager_rts",new RtsState());
        try{
            for(int x=-5;x<=18;x++)for(int z=-6;z<=6;z++){
                BlockPos pos=anchor.add(x,-1,z);original.put(pos,world.getBlockState(pos));world.setBlockState(pos,Blocks.DIRT.getDefaultState(),Block.NOTIFY_LISTENERS);
                for(int y=0;y<6;y++){BlockPos air=anchor.add(x,y,z);original.put(air,world.getBlockState(air));world.setBlockState(air,Blocks.AIR.getDefaultState(),Block.NOTIFY_LISTENERS);}
            }
            var ceiling=anchor.up(3);world.setBlockState(ceiling,Blocks.STONE_BRICKS.getDefaultState(),Block.NOTIFY_LISTENERS);
            ctx.assertTrue(BeastTamer.create(world,base)==null,"A mounted captain needs headroom for its rider");
            world.setBlockState(ceiling,Blocks.AIR.getDefaultState(),Block.NOTIFY_LISTENERS);
            var side=anchor.east();world.setBlockState(side,Blocks.STONE_BRICKS.getDefaultState(),Block.NOTIFY_LISTENERS);
            ctx.assertTrue(BeastTamer.create(world,base)==null,"A narrow passage must fail the scaled mount collision check");
            world.setBlockState(side,Blocks.AIR.getDefaultState(),Block.NOTIFY_LISTENERS);
            var rider=BeastTamer.create(world,base);ctx.assertTrue(rider!=null,"The rider and warbeast must spawn together");spawned.add(rider);
            var beast=BeastTamer.mount(rider);ctx.assertTrue(beast!=null,"The tamer must start in the saddle");spawned.add(beast);
            ctx.assertTrue(rider.getMainHandStack().isOf(Items.CROSSBOW)&&rider.getHealth()==36&&beast.getHealth()==72,"Lesser Raid boss equipment and health");
            ctx.assertTrue(beast.getWidth()>EntityType.RAVAGER.getWidth()*1.15 && beast.getHeight()>EntityType.RAVAGER.getHeight()*1.15,"The larger warbeast needs matching physical size");
            var close=mob(world,EntityType.VILLAGER,base.add(3,0,0),spawned);var far=mob(world,EntityType.VILLAGER,base.add(10,0,0),spawned);
            var sheltered=mob(world,EntityType.VILLAGER,base.add(6,0,5),spawned);
            for(int y=0;y<4;y++)for(int z=2;z<=5;z++){var at=anchor.add(4,y,z);world.setBlockState(at,Blocks.STONE_BRICKS.getDefaultState(),Block.NOTIFY_LISTENERS);}
            var ally=mob(world,EntityType.PILLAGER,base.add(2,0,-1),spawned);rider.setTarget(far);beast.setTarget(far);
            beast.beginBellow(world);
            ctx.assertTrue(far.getHealth()==50,"The pressure wave does not hit distant targets immediately");
            for(int i=0;i<5;i++)beast.tickAbilities(world);
            ctx.assertTrue(close.getHealth()==44 && far.getHealth()==50,"The front must reach the near villager first");
            for(int i=5;i<WarbeastEntity.ROAR_TICKS;i++)beast.tickAbilities(world);
            ctx.assertTrue(close.getHealth()==44&&far.getHealth()==44&&far.hasStatusEffect(RavagerStun.EFFECT),"One six-point bellow hit and short stagger per target");
            ctx.assertTrue(ally.getHealth()==50&&sheltered.getHealth()==50&&rider.getHealth()==36,"The bellow must spare allies, rider and targets behind stone");
            ctx.assertTrue(ally.hasStatusEffect(StatusEffects.STRENGTH) && ally.hasStatusEffect(StatusEffects.RESISTANCE)
                && rider.hasStatusEffect(StatusEffects.STRENGTH) && !far.hasStatusEffect(StatusEffects.RESISTANCE),
                "Only the allied line gets Strength and Resistance from the bellow");
            for(int y=0;y<4;y++)for(int z=2;z<=5;z++)world.setBlockState(anchor.add(4,y,z),Blocks.AIR.getDefaultState(),Block.NOTIFY_LISTENERS);
            beast.beginDash(far,true);for(int i=0;i<17;i++)beast.tickAbilities(world);
            ctx.assertTrue(beast.chargeTicksLeft()==100,"The complete long pursuit must last five seconds after its windup");
            int duration=0;
            while(beast.chargeTicksLeft()>0 && duration<101){
                if(duration==5)far.setPosition(base.add(9,0,-1.5));
                beast.tickAbilities(world);duration++;
            }
            ctx.assertTrue(duration==100,"The pursuit should run for 100 ticks in clear space, got "+duration);
            ctx.assertTrue(far.getVelocity().y>=1 && beast.squaredDistanceTo(base)>4,"The charge must reach a moved target and throw it upward");
            ctx.assertTrue(ally.getHealth()==50,"The charge must not damage friendly raiders");
            rider.stopRiding();beast.discard();
            ctx.assertTrue(rider.isAlive()&&rider.getMainHandStack().isOf(Items.CROSSBOW),"A fallen mount leaves the crossbow captain fighting on foot");
            ctx.complete();
        }finally{
            spawned.forEach(Entity::discard);original.forEach((p,b)->world.setBlockState(p,b,Block.NOTIFY_LISTENERS));
            manager.set("cataclysm_illager_rts",old);
        }
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast_volley",tickLimit=170)
    public void tamerDrawsAndFiresFiveFlamingArrows(TestContext ctx){
        var w=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(2,30,4));
        SeekRaidGameTest.floor(w,center.down(),16);
        SeekRaidGameTest.whenArenaReady(ctx,center,16,()->{
            var spawned=new ArrayList<Entity>();
            var rider=BeastTamer.create(w,Vec3d.ofBottomCenter(center.west(5)));
            ctx.assertTrue(rider!=null,"The Beast Tamer needs open arena space");
            var mount=BeastTamer.mount(rider); mount.setAiDisabled(true);
            spawned.add(rider);spawned.add(mount);
            // Simulate loading a captain from a world saved with the old weapon.
            rider.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND,new net.minecraft.item.ItemStack(Items.BOW));
            var foe=mob(w,EntityType.VILLAGER,Vec3d.ofBottomCenter(center.east(8)),spawned);
            var ally=mob(w,EntityType.PILLAGER,Vec3d.ofBottomCenter(center.east(1)),spawned);
            rider.setTarget(foe);
            boolean[] seenDraw={false}, seenCharged={false}, done={false};
            long start=w.getTime();
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                try{
                    seenDraw[0]|=rider.getActiveItem().isOf(Items.CROSSBOW);
                    seenCharged[0]|=net.minecraft.item.CrossbowItem.isCharged(rider.getMainHandStack());
                    var arrows=w.getEntitiesByClass(net.minecraft.entity.projectile.ArrowEntity.class,rider.getBoundingBox().expand(24),
                        a->a.getOwner()==rider && a.getCommandTags().contains(BeastTamerVolley.ARROW));
                    if(arrows.isEmpty()){
                        ctx.assertTrue(w.getTime()-start<70,"The mounted archer did not complete its draw");
                        return;
                    }
                    spawned.addAll(arrows);
                    ctx.assertTrue(seenDraw[0]&&seenCharged[0]&&rider.getMainHandStack().isOf(Items.CROSSBOW)
                            && net.minecraft.enchantment.EnchantmentHelper.getLevel(net.minecraft.enchantment.Enchantments.FLAME,rider.getMainHandStack())==1,
                            "The migrated captain must charge and hold a real Flame crossbow before firing");
                    ctx.assertTrue(arrows.size()==5 && arrows.stream().allMatch(a->a.isOnFire()&&a.isShotFromCrossbow()&&IncendiaryArrows.hasFireTrail(a)&&a.getVelocity().length()>1)
                            && arrows.stream().map(a->a.getVelocity().z).distinct().count()==5,
                            "One release must create five distinct burning arrows in a fan");
                    var shot=arrows.get(2);
                    // Cross the pillager's whole body on this tick, then the hostile villager's body on the next.
                    shot.setPosition(ally.getX()-.95,ally.getBodyY(.52),ally.getZ());shot.setVelocity(1.9,0,0);shot.tick();
                    ctx.assertTrue(!shot.isRemoved()&&!ally.isOnFire()&&ally.getHealth()==50,"A flaming arrow passes allies without lighting or hurting them");
                    shot.setPosition(foe.getX()-.95,foe.getBodyY(.52),foe.getZ());shot.setVelocity(1.9,0,0);shot.tick();
                    ctx.assertTrue(foe.getHealth()<50 && foe.isOnFire(),"The same arrow must physically hit and ignite an eligible enemy");
                    var wall=center.add(12,2,3);
                    w.setBlockState(wall,Blocks.OAK_LOG.getDefaultState(),Block.NOTIFY_ALL);
                    var other=arrows.get(3);other.setPosition(wall.getX()-.95,wall.getY()+.5,wall.getZ()+.5);other.setVelocity(1.9,0,0);other.tick();
                    ctx.assertTrue(w.getBlockState(wall.west()).isOf(Blocks.FIRE),"A real tamer bolt must light its struck exposed wooden face");
                    w.removeBlock(wall.west(),false);w.removeBlock(wall,false);
                    done[0]=true;spawned.forEach(Entity::discard);ctx.complete();
                }catch(Throwable failure){done[0]=true;spawned.forEach(Entity::discard);throw failure;}
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast_commands")
    public void beastEventsUseNativeAbilities(TestContext ctx) {
        var world=ctx.getWorld();
        var center=ctx.getAbsolutePos(new BlockPos(2,38,1490));
        SeekRaidGameTest.floor(world,center.down(),18);
        SeekRaidGameTest.whenArenaReady(ctx,center,18,()->{
            try { exerciseBeastCommands(ctx,center); }
            catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) { throw new AssertionError(ex); }
        });
    }

    private static void exerciseBeastCommands(TestContext ctx,BlockPos center) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var world=ctx.getWorld();
        var viewer=SeekRaidGameTest.player(world,java.util.UUID.randomUUID(),"BeastDirector",center);
        viewer.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
        var source=viewer.getCommandSource().withLevel(2);
        var dispatcher=world.getServer().getCommandManager().getDispatcher();
        var prefix="illagerrts captain_event beast_tamer ";
        var spawned=new ArrayList<Entity>();
        try {
            ctx.assertTrue(dispatcher.execute(prefix+"roar",source)==1,"The bellow should summon a mounted captain and start immediately");
            var riders=world.getEntitiesByClass(net.minecraft.entity.mob.PillagerEntity.class,new net.minecraft.util.math.Box(center).expand(32),BeastTamer::isCaptain);
            ctx.assertTrue(riders.size()==1,"A single Beast Tamer should perform the event");
            var rider=riders.get(0);var beast=BeastTamer.mount(rider);
            spawned.add(rider);spawned.add(beast);
            var victim=mob(world,EntityType.VILLAGER,beast.getPos().add(3,0,0),spawned);
            for(int i=0;i<WarbeastEntity.ROAR_TICKS;i++)beast.tickAbilities(world);
            ctx.assertTrue(victim.getHealth()==44 && victim.hasStatusEffect(RavagerStun.EFFECT),"The event must release the damaging stun wave");
            var second=mob(world,EntityType.VILLAGER,beast.getPos().add(0,0,3),spawned);
            ctx.assertTrue(dispatcher.execute(prefix+"ordinary_roar",source)==1 && second.getHealth()==46
                && second.hasStatusEffect(RavagerStun.EFFECT),"The ordinary roar uses the close-range stagger");
            rider.setTarget(victim);beast.setTarget(victim);
            ctx.assertTrue(dispatcher.execute(prefix+"short_dash",source)==1 && beast.isChargingUp(),"The short dash must telegraph");
            for(int i=0;i<9;i++)beast.tickAbilities(world);
            ctx.assertTrue(beast.chargeTicksLeft()==20,"The short dash must last one second");
            ctx.assertTrue(dispatcher.execute(prefix+"dash",source)==1 && beast.isChargingUp(),"The long dash must restart with its own windup");
            for(int i=0;i<17;i++)beast.tickAbilities(world);
            ctx.assertTrue(beast.chargeTicksLeft()==100,"The enhanced dash must last five seconds");
            ctx.assertTrue(dispatcher.execute(prefix+"stone_stun",source)==1 && beast.chargeTicksLeft()==0
                && beast.getStunTick()==40 && beast.hasStatusEffect(RavagerStun.EFFECT),"Stone impact must stop the charge and stagger the mount");
            ctx.assertTrue(dispatcher.execute(prefix+"roar",source)==0,"A staggered mount cannot silently accept an event");
        } finally {spawned.forEach(Entity::discard);viewer.discard();}
        ctx.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast_escort",tickLimit=180)
    public void mountedRoyalCaptainFollows(TestContext ctx){
        var w=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(2,74,114));
        SeekRaidGameTest.floor(w,center.down(),26);
        var owner=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"TamerEscort",center);
        SeekRaidGameTest.equipBook(owner);owner.changeGameMode(net.minecraft.world.GameMode.CREATIVE);w.spawnEntity(owner);
        var p=BeastTamer.create(w,Vec3d.ofBottomCenter(center.west(5)));
        ctx.assertTrue(p!=null,"The escort must assemble on open ground");
        var mount=BeastTamer.mount(p);p.addCommandTag(RoyalGuards.TAG);p.addCommandTag("cataclysm_royal_owner_"+owner.getUuid());
        mount.addCommandTag("cataclysm_royal_mount");mount.addCommandTag("cataclysm_royal_owner_"+owner.getUuid());
        owner.setPosition(Vec3d.ofBottomCenter(center.east(13)));Vec3d from=mount.getPos();
        ctx.runAtTick(115,()->{
            try{
                ctx.assertTrue(p.getVehicle()==mount && mount.getTarget()==null && mount.squaredDistanceTo(owner)<64 && mount.squaredDistanceTo(from)>64,
                    "The idle tamer must ride its warbeast after the book wearer; distance="+mount.distanceTo(owner)+" pos="+mount.getBlockPos());
            }finally{p.discard();mount.discard();owner.discard();}
            ctx.complete();
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast_dust",tickLimit=700)
    public void supportedGroundDustSurvivesGravityAndRoar(TestContext ctx){
        var world=ctx.getWorld();var feet=ctx.getAbsolutePos(new BlockPos(2,98,142));
        var surface=feet.down(); // Stone sits immediately below the entire dirt/sand/gravel layer.
        SeekRaidGameTest.floor(world,surface.down(),15);
        SeekRaidGameTest.whenArenaReady(ctx,feet,15,()->{
            Block[] materials={Blocks.DIRT,Blocks.SAND,Blocks.GRAVEL};
            for(int x=-14;x<=14;x++)for(int z=-14;z<=14;z++){
                Block material=materials[Math.floorMod(x,3)];var at=surface.add(x,0,z);
                world.setBlockState(at,material.getDefaultState(),Block.NOTIFY_ALL);
                if(material==Blocks.SAND||material==Blocks.GRAVEL)world.scheduleBlockTick(at,material,2);
            }
            after(ctx,6,()->{
                for(int x=0;x<3;x++){
                    var pos=surface.east(x);
                    ctx.assertTrue(world.getBlockState(pos.down()).isOf(Blocks.STONE) && world.getBlockState(pos).isOf(materials[x]),
                        "Gravity must have processed a supported "+materials[x]+" surface");
                    ctx.assertTrue(pos.equals(BeastTamer.dustSurface(world,pos.getX()+.5,feet.getY()+1.3,pos.getZ()+.5)),
                        "The pressure wave must sample exposed "+materials[x]+" for block-colored dust");
                }
                // Do not centre the source in its block: the vertical profile must use the true horizontal distances.
                Vec3d origin=Vec3d.ofBottomCenter(feet).add(.31,0,-.17);
                var rider=BeastTamer.create(world,origin);
                ctx.assertTrue(rider!=null,"The supported ground must hold a mounted tamer");
                var mount=BeastTamer.mount(rider);var entities=new ArrayList<Entity>();
                var villager=mob(world,EntityType.VILLAGER,Vec3d.ofBottomCenter(feet.east(8)),entities);
                float[] firstSlope=new float[2];long empoweredStart=world.getTime();mount.beginBellow(world);
                ctx.assertTrue(world.getBlockEntity(surface) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity central
                        && Math.abs(central.offset().y+1)<.00001
                        && !(world.getBlockEntity(surface.east(8)) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity),
                    "The first pressure impact must depress the block beneath the roaring mount by exactly one block, before the front reaches the edge");
                after(ctx,18,()->{
                    try{
                        ctx.assertTrue(villager.getHealth()<50 && villager.hasStatusEffect(RavagerStun.EFFECT),
                            "A bellow must still propagate across all three supported materials");
                        int dents=0,centralCells=0,expectedDents=0,directions=0,adjacentChanges=0;boolean outer=false,inner=false;var depths=new java.util.TreeMap<Double,Double>();
                        for(int x=-14;x<=14;x++)for(int z=-14;z<=14;z++){
                            var pos=surface.add(x,0,z);var expected=materials[Math.floorMod(x,3)];
                            ctx.assertTrue(world.getBlockState(pos.down()).isOf(Blocks.STONE) && BeastTamer.dustMaterial(world,pos).isOf(expected),
                                "The bellow must preserve original surface material and its real support at "+pos);
                            double distance=Math.hypot(pos.getX()+.5-origin.x,pos.getZ()+.5-origin.z);
                            boolean inDisc=distance<=13;
                            if(inDisc)expectedDents++;
                            ctx.assertTrue((world.getBlockEntity(pos) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity)==inDisc,
                                "Every cell of the pressure disk must deform, including its rim, and none beyond it: "+pos+" distance="+distance);
                            if(world.getBlockEntity(pos) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity dent){
                                double sx=Math.tan(Math.toRadians(dent.tiltZ())),sz=-Math.tan(Math.toRadians(dent.tiltX()));
                                double edgeRise=(Math.abs(sx)+Math.abs(sz))*.5,mid=1+dent.offset().y;
                                ctx.assertTrue(mid-edgeRise>=-.00001 && mid+edgeRise<=1.00001,"The tilted corners must clear the support and stay below the undisturbed surface");
                                if(x==4 && z==2){
                                    firstSlope[0]=dent.tiltX();firstSlope[1]=dent.tiltZ();
                                    var copy=new parzival.cataclysm.combat.kinetic.CrookedBlockEntity(pos,dent.getCachedState());
                                    copy.readNbt(dent.toInitialChunkDataNbt());
                                    ctx.assertTrue(copy.tiltX()==dent.tiltX() && copy.tiltZ()==dent.tiltZ() && copy.roarSlopeX()==dent.roarSlopeX()
                                        && copy.roarSlopeZ()==dent.roarSlopeZ(),"Late tracking and reload must preserve each tilted surface exactly");
                                }
                                if(distance>=2&&distance<=9){
                                    directions|=1<<((sx>=0?2:0)|(sz>=0?1:0));
                                    if(world.getBlockEntity(pos.west()) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity other && sx*other.tiltZ()-sz*other.tiltX()<0)adjacentChanges++;
                                    ctx.assertTrue(Math.hypot(sx,sz)>.087 && Math.hypot(sx,sz)<.16,"Interior blocks need a discernible five-to-nine degree lean");
                                    ctx.assertTrue(dent.roarFraction(dent.until())==0,"Tilt and depression must both vanish at recovery");
                                }
                                dents++;int r2=x*x+z*z;inner|=r2<25;outer|=r2>81;
                                if(r2<=5)centralCells++;
                                var equal=depths.put(distance,-dent.offset().y);
                                ctx.assertTrue(equal==null || Math.abs(equal+dent.offset().y)<.0000001,"Equidistant blocks must sink by the same amount");
                                ctx.assertTrue(dent.offset().y<=-.035 && dent.offset().y>=-1.000001 && dent.until()>world.getTime(),
                                    "Each temporary pressure dent must remain within the centre-to-edge depth profile");
                            }
                        }
                        ctx.assertTrue(directions==15 && adjacentChanges>20,"Neighbouring blocks must tilt in genuinely different directions across all four quadrants");
                        ctx.assertTrue(centralCells==21,"The five-block-wide central depression must have no empty cells");
                        ctx.assertTrue(dents==expectedDents && expectedDents>520 && inner && outer,
                            "The entire off-centre disk must be displaced: "+dents);
                        double lastDepth=Double.POSITIVE_INFINITY,lastDistance=-1;
                        for(var sample:depths.entrySet()){
                            if(sample.getKey()>lastDistance+1e-7)ctx.assertTrue(sample.getValue()<lastDepth,"Further blocks must sink less, including between cells in the same sampling ring");
                            lastDepth=sample.getValue();lastDistance=sample.getKey();
                        }
                        ctx.assertTrue(Math.abs(depths.firstEntry().getValue()-1)<.00001 && depths.lastEntry().getValue()<.06,
                            "Expected the strongest central depression and a shallow edge");
                    }finally{entities.forEach(Entity::discard);rider.discard();mount.discard();}
                    var stood=EntityType.ARMOR_STAND.create(world);stood.setPosition(Vec3d.ofBottomCenter(surface));
                    ctx.assertTrue(world.spawnEntity(stood) && world.getEntity(stood.getUuid())==stood,
                        "The physical lift fixture must spawn a tracked armour stand on the exposed support");
                    after(ctx,187,()->{
                        assertHold(ctx,surface,empoweredStart+14+200+12);
                        ctx.assertTrue(Math.abs(stood.getY()-surface.getY())<.05,"An entity must stand on the original support at the bottom of the depression");
                    });
                    after(ctx,201,()->{
                        double partial=collisionHeight(world,surface);
                        ctx.assertTrue(partial>0&&partial<1,"The central block must rise smoothly only after its full ten-second hold");
                    });
                    after(ctx,213,()->{
                        ctx.assertTrue(stood.getY()>=feet.getY()-.05 && collisionHeight(world,surface)==1,
                            "Entities standing in the bowl must return with the surface without being trapped: feet="+feet+" stand="+stood.getPos()+" removed="+stood.isRemoved()+" health="+stood.getHealth()+" collision="+collisionHeight(world,surface)+" block="+world.getBlockState(surface)+" now="+world.getTime()+" start="+empoweredStart);
                        stood.discard();
                        for(int x=-14;x<=14;x++)for(int z=-14;z<=14;z++){
                            var pos=surface.add(x,0,z);
                            ctx.assertTrue(world.getBlockState(pos.down()).isOf(Blocks.STONE) && world.getBlockState(pos).isOf(materials[Math.floorMod(x,3)]),
                                "Every displaced surface must return to its original position and material: "+pos);
                        }
                        var owner=SeekRaidGameTest.player(world,java.util.UUID.randomUUID(),"GroundRoar",feet);
                        SeekRaidGameTest.equipBook(owner);world.spawnEntity(owner);
                        var ordinary=EntityType.RAVAGER.create(world);ordinary.setPosition(Vec3d.ofBottomCenter(feet));world.spawnEntity(ordinary);
                        long ordinaryStart=world.getTime();
                        ctx.assertTrue(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding.tryMount(owner,ordinary)
                                && parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding.useAbility(owner,(byte)1),
                            "The book wearer's normal right-click roar must start the ground effect");
                        after(ctx,17,()->{
                            try{
                                int count=0;
                                for(int x=-14;x<=14;x++)for(int z=-14;z<=14;z++){
                                    var pos=surface.add(x,0,z);
                                    ctx.assertTrue((world.getBlockEntity(pos) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity)==(x*x+z*z<=100),
                                        "The ordinary right-click roar must fill its entire ten-block disk at "+pos);
                                    if(world.getBlockEntity(pos) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity dent){
                                        if(x==4&&z==2)ctx.assertTrue(dent.tiltX()==firstSlope[0]&&dent.tiltZ()==firstSlope[1],"The same block and world must reproduce its original tilt on a later cast");
                                        count++;ctx.assertTrue(dent.offset().y<0 && dent.offset().y>=-1.000001 && x*x+z*z<=100,
                                            "The book-controlled ordinary roar must stay shallow and within ten blocks");
                                    }
                                }
                                ctx.assertTrue(count==317 && world.getBlockEntity(surface) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity center
                                        && Math.abs(center.offset().y+1)<.00001,
                                    "Expected a full-block central depression and all 317 cells of the normal roar: "+count);
                            }finally{owner.stopRiding();owner.discard();ordinary.discard();}
                            after(ctx,110,()->assertHold(ctx,surface,ordinaryStart+14+120+12));
                            after(ctx,135,()->{
                                for(int x=-10;x<=10;x++)for(int z=-10;z<=10;z++){
                                    var at=surface.add(x,0,z);
                                    ctx.assertTrue(world.getBlockState(at).isOf(materials[Math.floorMod(x,3)]) && collisionHeight(world,at)==1,
                                        "Ordinary roar must restore geometry and collision after its six-second hold");
                                }
                                ctx.complete();
                            });
                        });
                    });
                });
            });
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_warbeast_overlap",tickLimit=640)
    public void simultaneousPressureDisksMergeRestoreAndRespectProtectedColumns(TestContext ctx){
        var world=ctx.getWorld();var feet=ctx.getAbsolutePos(new BlockPos(2,106,237));var floor=feet.down();
        SeekRaidGameTest.floor(world,floor,20);
        SeekRaidGameTest.whenArenaReady(ctx,feet,20,()->{
            var state=RtsState.get(world.getServer());
            var selected=new RtsState.Settlement();
            selected.dimension=parzival.cataclysm.character.build.power.illagerrts.rts.RtsEngine.dimension(world);
            selected.min=floor.add(3,0,3);selected.max=floor.add(5,0,4);state.areas.add(selected);
            var unbreakable=floor.add(-4,0,7);world.setBlockState(unbreakable,Blocks.BEDROCK.getDefaultState(),Block.NOTIFY_ALL);
            // A genuine gap exposes no surface inside the vertical sampling window.
            var pit=floor.add(0,0,-6);for(int dy=0;dy>=-4;dy--)world.setBlockState(pit.add(0,dy,0),Blocks.AIR.getDefaultState(),Block.NOTIFY_ALL);
            var sources=new ArrayList<WarbeastEntity>();
            int[][] locations={{-4,0},{0,0},{4,0},{0,-4},{0,4}};
            long clusterStart=world.getTime();
            for(int[] source:locations){
                var mount=BeastTamer.WARBEAST.create(world);
                // The production factory marks the mount persistent. Raw test mounts otherwise
                // despawn as soon as the suite has a real player more than 128 blocks away.
                mount.setPersistent();
                mount.setPosition(Vec3d.ofBottomCenter(feet.add(source[0],0,source[1])));mount.setAiDisabled(true);
                ctx.assertTrue(world.spawnEntity(mount),"The overlapping wave source should spawn");
                sources.add(mount);mount.beginBellow(world);
            }
            after(ctx,30,()->{
                try{
                    ctx.assertTrue(sources.stream().allMatch(m->m.isAlive() && world.getEntity(m.getUuid())==m),
                            "All five wave sources must remain present while their fronts reach the rim");
                    int count=0;
                    for(int x=-18;x<=18;x++)for(int z=-18;z<=18;z++){
                        var at=floor.add(x,0,z);double closest=Double.POSITIVE_INFINITY;
                        for(var loc:locations)closest=Math.min(closest,Math.hypot(x-loc[0],z-loc[1]));
                        boolean exempt=(x>=3&&x<=5&&z>=3&&z<=4)||at.equals(unbreakable)||at.equals(pit);
                        var be=world.getBlockEntity(at);boolean dented=be instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity;
                        ctx.assertTrue(dented==(closest<=13 && !exempt),"Coverage of five simultaneous disks must match their entire union except protected, empty and unbreakable cells: "+at+" floor="+floor+" relative="+x+","+z+" distance="+closest+" dented="+dented+" state="+world.getBlockState(at)+" top="+world.getBlockState(at.up())+" protected="+parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.contains(world,at)+" now="+world.getTime()+" start="+clusterStart);
                        if(dented){
                            count++;var dent=(parzival.cataclysm.combat.kinetic.CrookedBlockEntity)be;
                            double depth=.035+.965*Math.pow(1-closest/13,1.55);
                            ctx.assertTrue(dent.isRoarDent()&&Math.abs(dent.offset().y+depth)<.00001
                                && dent.original().isOf(Blocks.STONE),"Overlaps share the strongest local depression without adding depths at "+at);
                        }
                    }
                    var center=(parzival.cataclysm.combat.kinetic.CrookedBlockEntity)world.getBlockEntity(floor);
                    ctx.assertTrue(center.until()>clusterStart+14+200+12,"A cluster exceeding the world tick budget must hold from its actual delayed completion");
                    ctx.assertTrue(count>800,"Concurrent pressure fronts must not disappear when the per-tick work budget is full");
                }finally{state.areas.remove(selected);sources.forEach(Entity::discard);}
                after(ctx,179,()->{
                    for(int[] loc:locations)ctx.assertTrue(collisionHeight(world,floor.add(loc[0],0,loc[1]))==0,
                        "All overlapping epicentres must remain fully sunk after many seconds");
                });
                after(ctx,230,()->{
                    for(int x=-18;x<=18;x++)for(int z=-18;z<=18;z++){
                        var at=floor.add(x,0,z);
                        ctx.assertTrue(world.getBlockState(at).isOf(at.equals(unbreakable)?Blocks.BEDROCK:at.equals(pit)?Blocks.AIR:Blocks.STONE),
                            "Overlapping depressions must restore once, preserving holes, protected cells and the original surface: "+at+" offset="+x+","+z+" block="+world.getBlockState(at)+" now="+world.getTime()+" deadline="+(world.getBlockEntity(at) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity why?why.until():0));
                    }
                    ctx.complete();
                });
            });
        });
    }

    /** Independent timed runners keep callbacks stable while the Minecraft test is already ticking others. */
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_ravager_stagger",tickLimit=360)
    public void chargeStoneStunsBothMountsAndRecovers(TestContext ctx){
        var w=ctx.getWorld();var p=ctx.getAbsolutePos(new BlockPos(2,89,2));var base=Vec3d.ofBottomCenter(p);
        SeekRaidGameTest.floor(w,p.down(),15);
        SeekRaidGameTest.whenArenaReady(ctx,p,12,()->{
            var spawned=new ArrayList<Entity>();
            var owner=SeekRaidGameTest.player(w,java.util.UUID.randomUUID(),"StaggerRider",p);
            // A passenger object alone is invisible to vanilla's nearest-player despawn check.
            ctx.assertTrue(w.spawnEntity(owner),"The test rider must be present in the arena world");
            SeekRaidGameTest.equipBook(owner);spawned.add(owner);
            var mounted=mob(w,EntityType.RAVAGER,base,spawned);mounted.setPersistent();mounted.setAiDisabled(false);
            ctx.assertTrue(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding.tryMount(owner,mounted),"A real book rider must control the mount before hitting the wall");
            var normal=(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl)(Object)mounted;
            var east=new Vec3d(1,0,0);
            for(int y=0;y<4;y++)for(int z=-1;z<=1;z++)w.setBlockState(p.add(2,y,z),Blocks.OAK_LOG.getDefaultState(),Block.NOTIFY_LISTENERS);
            buildDashWall(w,p.east(5),Blocks.STONE_BRICKS);
            for(int i=0;i<8;i++)if(!parzival.cataclysm.character.build.power.illagerrts.ability.RavagerCharge.move(mounted,east,.95,true))break;
            ctx.assertTrue(normal.cataclysm$stoneStunned() && mounted.getStunTick()==40 && mounted.hasStatusEffect(RavagerStun.EFFECT)
                    && w.getBlockState(p.east(2)).isAir(),"The ridden rush must pass through logs and stagger when it actually reaches stone bricks");
            var impacted=new LinkedHashMap<BlockPos,BlockState>();
            long riderRestores=checkDashWall(ctx,p.east(5),Blocks.STONE_BRICKS,impacted);
            ctx.assertTrue(!normal.cataclysm$beginRoar() && !normal.cataclysm$bite(null) && !((net.minecraft.entity.JumpingMount)mounted).canJump()
                    && mounted.getControllingPassenger()==null && mounted.hasPassenger(owner),"Impact must lock rider input without dismounting");
            var nonStone=mob(w,EntityType.RAVAGER,base.add(0,0,8),spawned);
            w.setBlockState(p.add(2,0,8),Blocks.DIRT.getDefaultState(),Block.NOTIFY_LISTENERS);
            for(int i=0;i<4;i++)if(!parzival.cataclysm.character.build.power.illagerrts.ability.RavagerCharge.move(nonStone,east,.95,true))break;
            ctx.assertTrue(!((parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl)(Object)nonStone).cataclysm$stoneStunned(),"A dirt obstruction must not cause stone stagger");
            var tamer=BeastTamer.create(w,base.add(0,0,-8));ctx.assertTrue(tamer!=null,"The warbeast fixture must fit");spawned.add(tamer);
            var beast=BeastTamer.mount(tamer);spawned.add(beast);var special=(parzival.cataclysm.character.build.power.illagerrts.ability.RavagerMountControl)(Object)beast;
            var victim=mob(w,EntityType.VILLAGER,base.add(3,0,-8),spawned);
            var ally=mob(w,EntityType.PILLAGER,base.add(2,0,-10),spawned);beast.ordinaryRoar(w);
            ctx.assertTrue(victim.hasStatusEffect(RavagerStun.EFFECT)&&!ally.hasStatusEffect(RavagerStun.EFFECT),"Ordinary captain roar must stagger enemies and spare friendly pillagers");
            ctx.assertTrue(ally.hasStatusEffect(StatusEffects.STRENGTH) && ally.hasStatusEffect(StatusEffects.RESISTANCE),
                    "The captain's ordinary roar must also rally nearby friendly pillagers");
            victim.setPosition(base.add(9,0,-8));beast.setTarget(victim);tamer.setTarget(victim);
            buildDashWall(w,p.add(5,0,-8),Blocks.COBBLESTONE);
            beast.beginDash(victim,true);for(int i=0;i<33 && !special.cataclysm$stoneStunned();i++)beast.tickAbilities(w);
            ctx.assertTrue(special.cataclysm$stoneStunned() && beast.chargeTicksLeft()==0 && beast.getStunTick()==40,"The larger warbeast must also stagger against an actual cobblestone wall");
            long captainRestores=checkDashWall(ctx,p.add(5,0,-8),Blocks.COBBLESTONE,impacted);
            beast.beginDash(victim,true);beast.tickAbilities(w);ctx.assertTrue(beast.chargeTicksLeft()==0,"The Beast Tamer cannot resume a dash while staggered");
            long start=w.getTime();Vec3d spot=mounted.getPos();owner.forwardSpeed=1;mounted.setVelocity(1,0,.4);
            mounted.travel(east);ctx.assertTrue(mounted.getPos().subtract(spot).horizontalLengthSquared()<.00001,"A rider or leftover dash velocity cannot move a stunned mount");
            ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(w.getTime()>=start+39,"Waiting for penultimate stun tick"))
                .createAndAddReported(()->ctx.assertTrue(w.getTime()==start+39 && normal.cataclysm$stoneStunned()&&special.cataclysm$stoneStunned(),"The stone lock must last through the 39th tick"))
                .createAndAdd(()->ctx.assertTrue(w.getTime()>=start+40,"Waiting for recovery"))
                .createAndAddReported(()->{
                    ctx.assertTrue(w.getTime()==start+40 && !normal.cataclysm$stoneStunned()&&!special.cataclysm$stoneStunned() && mounted.getControllingPassenger()==owner,"Both mounts must return control after precisely 40 world ticks: elapsed="+(w.getTime()-start)
                                    +" present="+(w.getEntity(mounted.getUuid())==mounted)+" rider="+mounted.hasPassenger(owner)
                                    +" normalStunned="+normal.cataclysm$stoneStunned()+" warbeastStunned="+special.cataclysm$stoneStunned());
                    mounted.tickMovement();beast.tickMovement();
                    ctx.assertTrue(mounted.getRoarTick()==0 && beast.getRoarTick()==0 && ((net.minecraft.entity.JumpingMount)mounted).canJump(),"Stone recovery must not trigger the vanilla shield roar");
                    owner.stopRiding();spawned.forEach(Entity::discard);
                    int remaining=(int)Math.max(1,Math.max(captainRestores,riderRestores)+4-w.getTime());
                    after(ctx,remaining,()->{
                        for(var entry:impacted.entrySet())ctx.assertTrue(w.getBlockState(entry.getKey())==entry.getValue(),
                            "Every stone dent from either charge must recover in place: "+entry.getKey());
                        ctx.complete();
                    });
                });
        });
    }

    private static void buildDashWall(ServerWorld world,BlockPos face,Block material){
        for(var pos:BlockPos.iterate(face.add(0,0,-3),face.add(1,4,3)))
            world.setBlockState(pos,material.getDefaultState(),Block.NOTIFY_LISTENERS);
    }

    private static long checkDashWall(TestContext ctx,BlockPos face,Block material,LinkedHashMap<BlockPos,BlockState> impacted){
        var world=ctx.getWorld();var original=material.getDefaultState();
        int count=0;double strongest=0;long last=0;
        var byColumn=new double[7];
        for(int z=-3;z<=3;z++)for(int y=0;y<=4;y++){
            var pos=face.add(0,y,z);
            ctx.assertTrue(world.getBlockState(pos.east())==original,"A charge must leave the stones behind the impact face untouched");
            if(!(world.getBlockEntity(pos) instanceof CrookedBlockEntity dent))continue;
            ctx.assertTrue(dent.isWallImpact() && dent.original()==original && dent.offset().x>.001
                            && Math.abs(dent.offset().y)<.00001 && Math.abs(dent.offset().z)<.00001 && dent.until()>world.getTime(),
                    "A charge hitting a west face must push the stone east into the wall, with no sinking: "+pos+" "+dent.offset());
            if(count==0){
                var copy=new CrookedBlockEntity(pos,dent.getCachedState());copy.readNbt(dent.toInitialChunkDataNbt());
                ctx.assertTrue(copy.isWallImpact() && copy.original()==original && copy.offset().equals(dent.offset())
                            && copy.until()==dent.until(),"The direction and expiry of the charge dent must survive a chunk reload");
            }
            impacted.put(pos,original);count++;last=Math.max(last,dent.until());
            strongest=Math.max(strongest,dent.offset().x);
            byColumn[z+3]=Math.max(byColumn[z+3],dent.offset().x);
        }
        double near=Math.max(byColumn[2],Math.max(byColumn[3],byColumn[4]));
        boolean weakerNeighbour=false;
        for(double depth:byColumn)if(depth>0 && depth<strongest-.001)weakerNeighbour=true;
        ctx.assertTrue(count>=3 && near==strongest && weakerNeighbour,
            "The contact area needs several displaced stones with a shallower dent on its flanks: "+java.util.Arrays.toString(byColumn));
        return last;
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_captain_roar_building",tickLimit=340)
    public void beastTamerBellowTiltsAndRestoresBuilding(TestContext ctx){
        testBuildingRoar(ctx,true);
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cataclysm_ridden_roar_building",tickLimit=260)
    public void bookMountedRoarTiltsAndRestoresBuilding(TestContext ctx){
        testBuildingRoar(ctx,false);
    }

    private static void testBuildingRoar(TestContext ctx,boolean captain){
        var world=ctx.getWorld();
        var feet=ctx.getAbsolutePos(new BlockPos(2,captain?62:87,2));
        SeekRaidGameTest.floor(world,feet.down(),14);
        SeekRaidGameTest.whenArenaReady(ctx,feet,14,()->{
            var wall=feet.add(4,2,0);
            var opposite=feet.add(-5,2,0);
            var parapet=feet.south(4);
            var interior=wall.east();
            var roof=feet.add(-2,5,0);
            var ledge=roof.north();
            var protectedWall=wall.south(2);
            var barrel=wall.north(2);
            var farRoof=feet.add(-8,13,0);
            var wood=Blocks.OAK_LOG.getDefaultState().with(PillarBlock.AXIS,Direction.Axis.X);
            var stairs=Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING,Direction.WEST);
            var slab=Blocks.SPRUCE_SLAB.getDefaultState().with(SlabBlock.TYPE,SlabType.TOP);
            var bricks=Blocks.STONE_BRICKS.getDefaultState();
            var before=new LinkedHashMap<BlockPos,BlockState>();
            java.util.function.BiConsumer<BlockPos,BlockState> place=(pos,block)->{
                before.putIfAbsent(pos.toImmutable(),world.getBlockState(pos));
                world.setBlockState(pos,block,Block.NOTIFY_LISTENERS);
            };
            for(var pos:BlockPos.iterate(wall.add(0,-2,-2),wall.add(2,2,2)))
                place.accept(pos,bricks);
            for(var pos:BlockPos.iterate(opposite.add(0,-2,-1),opposite.add(0,1,1)))
                place.accept(pos,bricks);
            place.accept(parapet,bricks);place.accept(wall,wood);place.accept(roof,stairs);place.accept(ledge,slab);
            place.accept(farRoof,stairs);place.accept(barrel,Blocks.BARREL.getDefaultState());
            var store=(BarrelBlockEntity)world.getBlockEntity(barrel);
            store.setStack(0,new ItemStack(Items.EMERALD,7));
            var settlement=new RtsState.Settlement();
            settlement.dimension=parzival.cataclysm.character.build.power.illagerrts.rts.RtsEngine.dimension(world);
            settlement.min=protectedWall;settlement.max=protectedWall;
            var state=RtsState.get(world.getServer());
            state.areas.add(settlement);
            var actors=new ArrayList<Entity>();
            Runnable cleanup=()->{
                actors.forEach(Entity::discard);state.areas.remove(settlement);store.clear();
                before.forEach((at,block)->world.setBlockState(at,block,Block.NOTIFY_LISTENERS|Block.FORCE_STATE));
            };
            try{
                if(captain){
                    var rider=BeastTamer.create(world,Vec3d.ofBottomCenter(feet));
                    ctx.assertTrue(rider!=null,"The captain needs room beside the test building");
                    var beast=BeastTamer.mount(rider);
                    actors.add(rider);actors.add(beast);
                    rider.setAiDisabled(true);beast.setAiDisabled(true);
                    beast.beginBellow(world);
                }else{
                    var wearer=SeekRaidGameTest.player(world,java.util.UUID.randomUUID(),"RoofRoar",feet);
                    SeekRaidGameTest.equipBook(wearer);actors.add(wearer);world.spawnEntity(wearer);
                    var beast=EntityType.RAVAGER.create(world);beast.setPersistent();
                    beast.setPosition(Vec3d.ofBottomCenter(feet));actors.add(beast);world.spawnEntity(beast);
                    ctx.assertTrue(RavagerRiding.tryMount(wearer,beast)&&RavagerRiding.useAbility(wearer,RavagerRiding.ROAR),
                        "A book wearer must cast the actual mounted roar");
                }
                ctx.assertTrue(world.getBlockState(wall)==wood,"The wall must wait for the pressure front");
            }catch(Throwable failure){cleanup.run();throw failure;}
            after(ctx,32,()->{
                try{
                    for(var entry:java.util.Map.of(wall,wood,opposite,bricks,roof,stairs,ledge,slab).entrySet()){
                        var at=entry.getKey();var expected=entry.getValue();
                        ctx.assertTrue(world.getBlockEntity(at) instanceof CrookedBlockEntity,
                            "An exposed wall or roof must tilt, including partial roof blocks: "+at+" original="+expected);
                        var moved=(CrookedBlockEntity)world.getBlockEntity(at);
                        ctx.assertTrue(moved.isRoarStructure() && moved.original()==expected
                                && Math.abs(moved.tiltX())+Math.abs(moved.tiltY())+Math.abs(moved.tiltZ())>0.1,
                            "The building block needs a visible lean with its original orientation: "+at);
                        if(at.equals(wall)||at.equals(opposite)){
                            double inward=at.equals(wall)?moved.offset().x:-moved.offset().x;
                            ctx.assertTrue(inward>.001 && Math.abs(moved.offset().y)<.00001 && Math.abs(moved.offset().z)<.00001,
                                "The two facing walls must dent in opposite directions, away from the caster: "+at+" offset="+moved.offset());
                        }else{
                            ctx.assertTrue(moved.offset().y>.001,
                                "Pressure reaching the roof from underneath must push its stair and top slab upward: "+moved.offset());
                        }
                        ctx.assertTrue(expected.getCollisionShape(world,at).getBoundingBoxes().equals(
                                world.getBlockState(at).getCollisionShape(world,at).getBoundingBoxes()),
                            "Tilted walls, stairs and top slabs must keep their original collision: "+at);
                        var copy=new CrookedBlockEntity(at,moved.getCachedState());copy.readNbt(moved.toInitialChunkDataNbt());
                        ctx.assertTrue(copy.isRoarStructure() && copy.original()==expected && copy.until()==moved.until() && copy.offset().equals(moved.offset())
                                && copy.tiltX()==moved.tiltX() && copy.tiltY()==moved.tiltY() && copy.tiltZ()==moved.tiltZ(),
                            "Joining or reloading mid-roar must preserve the building deformation");
                    }
                    ctx.assertTrue(world.getBlockEntity(parapet) instanceof CrookedBlockEntity lowWall && lowWall.isRoarStructure()
                            && lowWall.offset().z>.001 && lowWall.offset().y==0,
                        "A supported one-block wall hit on the side must dent into the wall");
                    ctx.assertTrue(world.getBlockState(interior)==bricks && world.getBlockState(protectedWall)==bricks
                            && world.getBlockState(farRoof)==stairs && world.getBlockEntity(barrel)==store && store.getStack(0).getCount()==7,
                        "The interior, protected wall, distant roof and stored inventory must remain untouched");
                    int remaining=(int)(((CrookedBlockEntity)world.getBlockEntity(wall)).until()-world.getTime());
                    ctx.assertTrue(remaining>50,"Wall and roof must hold their lean after the pressure wave");
                    after(ctx,remaining+4,()->{
                        try{
                            ctx.assertTrue(world.getBlockState(wall)==wood && world.getBlockState(roof)==stairs
                                    && world.getBlockState(ledge)==slab && world.getBlockState(opposite)==bricks && world.getBlockState(parapet)==bricks && world.getBlockState(farRoof)==stairs,
                                "The original log axis, stair facing and upper slab must return after the roar");
                            ctx.assertTrue(world.getBlockEntity(barrel)==store && store.getStack(0).isOf(Items.EMERALD)
                                    && store.getStack(0).getCount()==7,"Recovery must preserve the barrel's inventory");
                            ctx.complete();
                        }finally{cleanup.run();}
                    });
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        });
    }

    private static void after(TestContext ctx,int ticks,Runnable action){
        long due=ctx.getWorld().getTime()+ticks;
        ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(ctx.getWorld().getTime()>=due,"Waiting for terrain phase: due="+due+" now="+ctx.getWorld().getTime()+" testTick="+ctx.getTick()))
            .createAndAddReported(action);
    }
    private static double collisionHeight(ServerWorld world,BlockPos pos){
        var shape=world.getBlockState(pos).getCollisionShape(world,pos);
        return shape.isEmpty()?0:shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
    }
    private static void assertHold(TestContext ctx,BlockPos surface,long until){
        var world=ctx.getWorld();double previous=-1;
        for(int dx:new int[]{0,5,9}){
            var at=surface.east(dx);
            ctx.assertTrue(world.getBlockEntity(at) instanceof parzival.cataclysm.combat.kinetic.CrookedBlockEntity,
                "Centre, middle and rim must all still be displaced after several seconds");
            var dent=(parzival.cataclysm.combat.kinetic.CrookedBlockEntity)world.getBlockEntity(at);
            double collision=collisionHeight(world,at);
            ctx.assertTrue(dent.until()==until && dent.roarFraction(world.getTime())==1 && Math.abs(1+dent.offset().y-collision)<.003,
                "All depths must share the exact final-front deadline and match their physical surface. Expected "+until+" got "+dent.until());
            ctx.assertTrue(dx==0 ? collision==0 : collision>previous,"The walkable surface must rise consistently toward the perimeter");
            previous=collision;
        }
    }

    private static <T extends MobEntity>T mob(ServerWorld w,EntityType<T> type,Vec3d at,ArrayList<Entity> spawned){
        T mob=type.create(w);mob.setPosition(at);mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(50);mob.setHealth(50);
        mob.setAiDisabled(true);spawned.add(mob);w.spawnEntity(mob);return mob;
    }
}
