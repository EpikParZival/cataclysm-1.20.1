package parzival.cataclysm.character.build.power.illagerrts.raid;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;
import dev.emi.trinkets.api.TrinketsApi;

public final class WardTotemGameTest implements FabricGameTest {
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_physical_totem",tickLimit=180)
    public void crownTakesThreeDirectHitsWithMeleeOrArrows(TestContext ctx){
        var world=ctx.getWorld();var center=ctx.getAbsolutePos(new BlockPos(2,56,2));var feet=Vec3d.ofBottomCenter(center);
        // Keep all entities in the normal test ticket, high above the template and its parked mobs.
        ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(world.shouldTickEntity(center),"Waiting for the local test chunk"))
        .createAndAddReported(()->{
            var cleanup=new ArrayList<Entity>();
            var player=new ServerPlayerEntity(world.getServer(),world,new GameProfile(UUID.randomUUID(),"TotemTester"));
            player.networkHandler=new ServerPlayNetworkHandler(world.getServer(),new ClientConnection(NetworkSide.SERVERBOUND),player);
            player.setPosition(feet.add(2,14,0));player.setNoGravity(true);player.changeGameMode(GameMode.SURVIVAL);
            ctx.assertTrue(world.spawnEntity(player),"The real attack fixture needs a tracked player");cleanup.add(player);
            try{
                var caster=spawn(world,feet,cleanup);var top=feet.add(0,16.15,0);
                DuskbinderWard.open(world,caster,false);var target=find(world,caster,top,ctx);
                ctx.assertTrue(target.getBoundingBox().getCenter().squaredDistanceTo(top)<.00001
                    && target.canHit()&&target.canBeHitByProjectile()&&!target.isCollidable()&&!target.isPushable(),
                    "A ward totem must be a non-solid physical target at the top of its own dome");
                DuskbinderWard.open(world,caster,false);ctx.assertTrue(find(world,caster,top,ctx)==target,"Ward resync cannot duplicate a hitbox");
                var closeCaster=spawn(world,feet.add(2,0,0),cleanup);DuskbinderWard.open(world,closeCaster,false);
                var other=find(world,closeCaster,top.add(2,0,0),ctx);
                var ally=EntityType.PILLAGER.create(world);ally.setAiDisabled(true);ally.setPosition(top.add(0,0,1.4));world.spawnEntity(ally);cleanup.add(ally);
                var allyArrow=new ArrowEntity(world,ally);allyArrow.setPosition(top);allyArrow.setVelocity(1,0,0);
                var source=world.getDamageSources();
                ctx.assertTrue(!target.damage(source.arrow(allyArrow,ally),2)&&!target.damage(source.mobAttack(ally),2)
                    &&!target.damage(source.explosion(player,player),30)&&!target.damage(source.indirectMagic(player,player),9)
                    &&!target.damage(source.generic(),100),"Ally AI, explosions, generic damage and indirect bonuses must not remove the ward");
                var stray=new ArrowEntity(world,player);stray.setPosition(top.add(12,0,0));stray.prevX=stray.getX();stray.prevY=stray.getY();stray.prevZ=stray.getZ();stray.setVelocity(1,0,0);
                ctx.assertTrue(!target.damage(source.arrow(stray,player),2),"An unrelated distant projectile cannot break the ward via another damage bonus");
                var noOwner=new ArrowEntity(world,top.x,top.y,top.z);
                ctx.assertTrue(!target.damage(source.arrow(noOwner,null),2),"An ownerless stray arrow is not a deliberate attack");
                player.changeGameMode(GameMode.SPECTATOR);
                ctx.assertTrue(!target.damage(source.playerAttack(player),5),"Spectators cannot damage the ward");
                player.changeGameMode(GameMode.SURVIVAL);
                equipBook(player);
                ctx.assertTrue(SeekHornRaid.isProtected(player),"The test player must actually wear the allied Arch-Illager book");
                player.setPosition(top.add(-2.2,-1.62,0));Duskbinder.giveWardLife(world,caster,player);
                ctx.assertTrue(Duskbinder.hasWardLife(player),"The caster must grant a protection charge before the test strike");
                player.attack(target); // Uses Minecraft's actual held-weapon attack pipeline.
                ctx.assertTrue(!target.isRemoved() && target.getHitStage()==1 && Duskbinder.wardTotemEnabled(caster) && Duskbinder.hasWardLife(player),
                    "A direct melee strike cracks the crown once without taking the sponsored rescue");
                player.attack(target);
                ctx.assertTrue(target.getHitStage()==2 && target.canHit() && Duskbinder.hasWardLife(player),
                    "The second direct strike leaves the crown targetable and preserves its ward life");
                var nbt=new net.minecraft.nbt.NbtCompound();caster.writeNbt(nbt);
                var restored=EntityType.EVOKER.create(world);restored.readNbt(nbt);
                ctx.assertTrue(Duskbinder.wardTotemHits(restored)==2 && Duskbinder.wardTotemEnabled(restored),
                    "The damaged crown must survive saving and loading the captain");
                DuskbinderWard.close(world,caster);DuskbinderWard.open(world,caster,false);
                var replacement=find(world,caster,top,ctx);
                ctx.assertTrue(replacement!=target && replacement.getHitStage()==2,"Recasting must rebuild a crown at its previous damage stage");
                player.attack(replacement);
                ctx.assertTrue(replacement.isRemoved() && !Duskbinder.wardTotemEnabled(caster) && !Duskbinder.hasWardLife(player)
                    && !replacement.damage(source.playerAttack(player),10) && !other.isRemoved() && other.getHitStage()==0 && Duskbinder.wardTotemEnabled(closeCaster),
                    "Only the third direct melee hit may revoke this caster's rescue; a neighboring crown is unaffected");
                DuskbinderWard.close(world,caster);DuskbinderWard.open(world,caster,true);
                ctx.assertTrue(nearby(world,caster,top)==0,"The same captain must never revive a broken ward totem");
                // The second ward upgrades from normal radius 14 to radius 16 and repositions the existing target.
                var high=feet.add(2,18.15,0);DuskbinderWard.phase(world,closeCaster);
                ctx.assertTrue(find(world,closeCaster,high,ctx)==other && other.getBoundingBox().getCenter().squaredDistanceTo(high)<.00001,
                    "Phase II must move one hitbox to the enlarged dome's highest point");
                player.changeGameMode(GameMode.CREATIVE);
                player.setPosition(high.add(0,-1.62,-8));
                for(int hit=1;hit<=3;hit++){
                    var arrow=new ArrowEntity(world,player);arrow.setNoGravity(true);arrow.setPosition(high.add(0,0,-6));arrow.setVelocity(0,0,1.5);
                    ctx.assertTrue(world.spawnEntity(arrow),"A real arrow must enter the world");cleanup.add(arrow);
                    for(int i=0;i<8 && !arrow.isRemoved() && Duskbinder.wardTotemHits(closeCaster)<hit;i++)world.tickEntity(arrow);
                    ctx.assertTrue(!arrow.isRemoved() && arrow.getVelocity().z<0,"Each arrow must reflect from the real crown, including the final hit");
                    ctx.assertTrue(Duskbinder.wardTotemHits(closeCaster)==hit && other.isRemoved()==(hit==3)
                        && Duskbinder.wardTotemEnabled(closeCaster)==(hit<3),"Three distinct projectiles must move the crown through three stages, now at "+hit);
                    if(hit==1){
                        // This second object simulates the saved projectile returning after a recast.
                        var duplicate=new ArrowEntity(world,player);duplicate.setUuid(arrow.getUuid());
                        duplicate.setPosition(high);duplicate.setVelocity(0,0,1.5);
                        ctx.assertTrue(!other.damage(source.arrow(duplicate,player),30) && other.getHitStage()==1,
                            "The same projectile identity must not add another crack");
                        DuskbinderWard.close(world,closeCaster);DuskbinderWard.open(world,closeCaster,true);
                        other=find(world,closeCaster,high,ctx);
                        ctx.assertTrue(!other.damage(source.arrow(duplicate,player),30)&&other.getHitStage()==1,
                            "Recreating the physical target must not let the same projectile hit twice");
                    }
                }
                var closed=spawn(world,feet.add(0,0,2),cleanup);DuskbinderWard.open(world,closed,false);
                var temporary=find(world,closed,top.add(0,0,2),ctx);DuskbinderWard.close(world,closed);
                ctx.assertTrue(temporary.isRemoved()&&Duskbinder.wardTotemEnabled(closed),"Closing a ward removes its target without breaking the captain's protection");
                DuskbinderWard.open(world,closed,false);temporary=find(world,closed,top.add(0,0,2),ctx);
                closed.addCommandTag(RaidAftermath.TAG);temporary.age=4;temporary.tick();
                ctx.assertTrue(temporary.isRemoved(),"Retreat must discard the target even if no close event arrives");
                var dying=spawn(world,feet.add(0,0,-2),cleanup);DuskbinderWard.open(world,dying,false);
                var orphan=find(world,dying,top.add(0,0,-2),ctx);dying.discard();orphan.age=4;orphan.tick();
                ctx.assertTrue(orphan.isRemoved(),"Removing the caster must also remove its totem");
                ctx.assertTrue(world.getEntitiesByClass(ItemEntity.class,Box.of(top,16,10,16),e->true).isEmpty(),
                    "Ward targets must never drop an item");
                ctx.complete();
            }finally{
                for(var e:cleanup)if(e instanceof EvokerEntity c)DuskbinderWard.close(world,c);
                cleanup.forEach(Entity::discard);
            }
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_follow",tickLimit=400)
    public void openedWardFollowsTheCasterAndStaysUpWithoutCombat(TestContext ctx){
        var w=ctx.getWorld();var cell=ctx.getAbsolutePos(new BlockPos(2,70,2));
        var feet=Vec3d.ofBottomCenter(cell);var destination=feet.add(4,36,-2);
        ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(w.shouldTickEntity(cell),"Waiting for the local test chunk"))
        .createAndAddReported(()->{
            var all=new ArrayList<Entity>();var boss=spawn(w,feet,all);
            var departing=EntityType.PILLAGER.create(w);var arriving=EntityType.PILLAGER.create(w);
            for(var ally:java.util.List.of(departing,arriving)){
                ally.setPosition((ally==departing?feet:destination).add(3,0,0));ally.setNoGravity(true);ally.setAiDisabled(true);
                ctx.assertTrue(w.spawnEntity(ally),"Both ward witnesses must spawn");all.add(ally);
            }
            ctx.assertTrue(Duskbinder.activeWard(boss)==null,"An idle captain must wait until the first cast");
            ctx.assertTrue(Duskbinder.commandWard(w,boss),"The captain must raise his ward");
            var cast=Duskbinder.activeWard(boss);var firstCrown=find(w,boss,cast.center().add(0,cast.radius()+1.25,0),ctx);
            ctx.assertTrue(WardTotemEntity.playHits(w,boss,false)&&firstCrown.getHitStage()==1,"The crown must start with one recorded hit");
            long started=ctx.getTick();boolean[] done={false};
            Runnable cleanup=()->{done[0]=true;all.forEach(Entity::discard);};
            ctx.runAtEveryTick(()->{
                if(done[0])return;
                try{
                    int age=(int)(ctx.getTick()-started);
                    var zone=Duskbinder.activeWard(boss);
                    ctx.assertTrue(zone!=null&&zone.opening()==cast.opening(),"The first cast must stay continuously active without a combat target (tick "+age+")");
                    if(age==20){
                        ctx.assertTrue(departing.getArmor()==4&&arriving.getArmor()==0,"Only the pillager near the initial cast is protected");
                        boss.setPosition(destination);
                    }else if(age==21){
                        var moved=boss.getPos().add(0,.9,0);
                        ctx.assertTrue(zone.center().squaredDistanceTo(moved)<.00001,"The shell must follow horizontal and vertical movement");
                        var top=moved.add(0,zone.radius()+1.25,0);var crown=find(w,boss,top,ctx);
                        ctx.assertTrue(crown==firstCrown&&crown.getHitStage()==1&&crown.getBoundingBox().getCenter().squaredDistanceTo(top)<.00001
                                &&nearby(w,boss,cast.center().add(0,zone.radius()+1.25,0))==0,
                                "The original cracked crown follows in one tick and leaves no old hitbox");
                        ctx.assertTrue(arriving.getArmor()==4&&departing.getArmor()==0,"Moving the shell must transfer the armor bonus to its new occupants");
                        var contact=Duskbinder.wardBeamContact(w,moved.add(20,0,0),moved);
                        ctx.assertTrue(contact!=null&&contact.caster()==boss&&contact.hit().squaredDistanceTo(moved.add(zone.radius(),0,0))<.00001
                                &&Duskbinder.wardBeamContact(w,cast.center().add(20,0,0),cast.center())==null,
                                "Beam collision must use the current surface and leave the old cast position clear");
                        Duskbinder.commandWard(w,boss);
                    }else if(age==260){
                        // No online commander: guard AI idles, but the raised shield must stay with this living captain.
                        boss.addCommandTag(RoyalGuards.TAG);
                    }else if(age>=280){
                        ctx.assertTrue(find(w,boss,zone.center().add(0,zone.radius()+1.25,0),ctx)==firstCrown
                                &&firstCrown.getHitStage()==1&&arriving.getArmor()==4,
                                "The crown and protection must survive both a repeated command and the former expiry time");
                        cleanup.run();ctx.complete();
                    }
                }catch(Throwable failure){cleanup.run();throw failure;}
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_missiles",tickLimit=180)
    public void shellStopsIncomingFastProjectilesAndSlowsOnlyEnemies(TestContext ctx){
        var w=ctx.getWorld();var block=ctx.getAbsolutePos(new BlockPos(2,61,2));var feet=Vec3d.ofBottomCenter(block);
        ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(w.shouldTickEntity(block),"Waiting for ward arena")).createAndAddReported(()->{
            var all=new ArrayList<Entity>();var c=spawn(w,feet,all);
            try {
                DuskbinderWard.open(w,c,false);var zone=Duskbinder.activeWard(c);
                var edge=zone.center().add(14,0,0);
                var hostile=EntityType.HUSK.create(w);hostile.setPosition(edge.add(-2,-.8,0));hostile.setAiDisabled(true);
                hostile.setNoGravity(true);w.spawnEntity(hostile);all.add(hostile);
                var friendly=EntityType.PILLAGER.create(w);friendly.setPosition(feet.add(-4,0,0));friendly.setNoGravity(true);
                friendly.setAiDisabled(true);w.spawnEntity(friendly);all.add(friendly);
                DuskbinderWard.tick(w,c);
                var slow=hostile.getStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS);
                ctx.assertTrue(slow!=null&&slow.getAmplifier()>=5&&!friendly.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SLOWNESS),"Enemies inside should be heavily slowed and friendly guards unaffected");
                var start=edge.add(7,0,0);
                var arrow=new ArrowEntity(w,start.x,start.y,start.z);arrow.setVelocity(-34,0,0);w.spawnEntity(arrow);all.add(arrow);
                w.tickEntity(arrow);
                ctx.assertTrue(arrow.getX()>edge.x && arrow.getVelocity().x>0 && hostile.getHealth()==hostile.getMaxHealth(),
                        "A fast recoverable arrow must bounce before crossing the front wall or damaging the inner target");
                var snow=new net.minecraft.entity.projectile.thrown.SnowballEntity(w,start.x,start.y,start.z);
                snow.setVelocity(-32,0,0);w.spawnEntity(snow);all.add(snow);w.tickEntity(snow);
                ctx.assertTrue(!snow.isRemoved() && snow.getVelocity().x>0 && snow.getX()>edge.x,"A fast snowball must rebound on the first boundary without being consumed");
                var out=new ArrowEntity(w,edge.x-3,edge.y+2,edge.z);out.setVelocity(8,0,0);w.spawnEntity(out);all.add(out);w.tickEntity(out);
                ctx.assertTrue(out.getX()>edge.x+2,"A projectile fired from inside must be able to leave");
                Duskbinder.shatterWard(c,edge);
                var golem=EntityType.IRON_GOLEM.create(w);golem.setPosition(feet.add(-3,0,0));golem.setAiDisabled(true);w.spawnEntity(golem);all.add(golem);
                ctx.assertTrue(Duskbinder.wardShattered(c)&&Duskbinder.commandCorruption(w,c,golem)&&Duskbinder.isBoundGolem(golem)&&Duskbinder.activeWard(c)==null,
                        "After shatter the captain must still corrupt a golem without recreating the shell");
                var through=new ArrowEntity(w,edge.x+3,edge.y+2,edge.z);through.setVelocity(-8,0,0);w.spawnEntity(through);all.add(through);w.tickEntity(through);
                ctx.assertTrue(through.getX()<edge.x-2,"The shattered shell must not continue blocking arrows");
                ctx.complete();
            }finally{DuskbinderWard.close(w,c);all.forEach(Entity::discard);}
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="dusk_ward_bounce_angles",tickLimit=180)
    public void projectilesReflectFromSphereAndCrownWithOriginalVelocityAndItems(TestContext ctx){
        var w=ctx.getWorld();var cell=ctx.getAbsolutePos(new BlockPos(2,89,2));var feet=Vec3d.ofBottomCenter(cell);
        ctx.createTimedTaskRunner().createAndAdd(()->ctx.assertTrue(w.shouldTickEntity(cell),"Waiting for projectile angle arena"))
            .createAndAddReported(()->{
            var all=new ArrayList<Entity>();var boss=spawn(w,feet,all);
            var player=new ServerPlayerEntity(w.getServer(),w,new GameProfile(UUID.randomUUID(),"WardArcher"));
            player.networkHandler=new ServerPlayNetworkHandler(w.getServer(),new ClientConnection(NetworkSide.SERVERBOUND),player);
            player.changeGameMode(GameMode.SURVIVAL);player.setNoGravity(true);player.setPosition(feet.add(4,4,0));
            ctx.assertTrue(w.spawnEntity(player),"The projectile owner must exist");all.add(player);
            try {
                DuskbinderWard.open(w,boss,false);var zone=Duskbinder.activeWard(boss);
                Vec3d normal=new Vec3d(.8,0,.6),edge=zone.center().add(normal.multiply(zone.radius()));
                Vec3d tangent=new Vec3d(-.6,.24,.8);
                Vec3d incoming=normal.multiply(-7).add(tangent.multiply(2.2));
                Vec3d from=edge.subtract(incoming.multiply(.74));
                var arrow=new ArrowEntity(w,player);
                arrow.setDamage(4.5);arrow.setCritical(true);arrow.pickupType=net.minecraft.entity.projectile.PersistentProjectileEntity.PickupPermission.CREATIVE_ONLY;
                arrow.setPosition(from);arrow.setVelocity(incoming);arrow.setNoGravity(true);w.spawnEntity(arrow);all.add(arrow);
                var id=arrow.getUuid();w.tickEntity(arrow);
                expectReflection(ctx,arrow,incoming,normal,"The arrow should retain its oblique angle on a spherical surface");
                ctx.assertTrue(w.getEntity(id)==arrow&&arrow.getOwner()==player&&arrow.isCritical()&&arrow.getDamage()==4.5
                    &&arrow.pickupType==net.minecraft.entity.projectile.PersistentProjectileEntity.PickupPermission.CREATIVE_ONLY,
                    "The live arrow and its owner, pickup rule, critical flag and damage must survive");
                arrow.discard();

                var top=zone.center().add(0,zone.radius()+1.25,0);
                var crown=find(w,boss,top,ctx);
                var snow=new net.minecraft.entity.projectile.thrown.SnowballEntity(w,player);
                var snowStack=new ItemStack(net.minecraft.item.Items.SNOWBALL);
                snowStack.setCustomName(net.minecraft.text.Text.literal("Marked Snowball"));snow.setItem(snowStack);
                Vec3d crownFace=new Vec3d(crown.getBoundingBox().maxX,top.y,top.z);
                incoming=new Vec3d(-5,.22,1.05);from=crownFace.subtract(incoming.multiply(.75));
                snow.setPosition(from);snow.setVelocity(incoming);snow.setNoGravity(true);w.spawnEntity(snow);all.add(snow);
                w.tickEntity(snow);
                expectReflection(ctx,snow,incoming,new Vec3d(1,0,0),"Snowballs must rebound from the approached crown face");
                ctx.assertTrue(crown.getHitStage()==1&&snow.getOwner()==player&&snow.getStack().getName().getString().equals("Marked Snowball"),
                    "A thrown-item crown hit must count once and retain the original snowball and its stack");
                snow.setPosition(from);snow.setVelocity(incoming);w.tickEntity(snow);
                ctx.assertTrue(crown.getHitStage()==1,"A second contact from the very same snowball cannot advance the crown");
                snow.discard();

                var pearl=new net.minecraft.entity.projectile.thrown.EnderPearlEntity(w,player);
                var pearlStack=new ItemStack(net.minecraft.item.Items.ENDER_PEARL);
                pearlStack.getOrCreateNbt().putString("WardTest","keep");pearl.setItem(pearlStack);
                Vec3d pearlVelocity=normal.multiply(-8).add(tangent);from=edge.subtract(pearlVelocity.multiply(.58));
                pearl.setPosition(from);pearl.setVelocity(pearlVelocity);pearl.setNoGravity(true);w.spawnEntity(pearl);all.add(pearl);
                var ownerPos=player.getPos();w.tickEntity(pearl);
                expectReflection(ctx,pearl,pearlVelocity,normal,"A pearl should rebound without triggering its vanilla collision");
                ctx.assertTrue(pearl.getOwner()==player&&pearl.getStack().getOrCreateNbt().getString("WardTest").equals("keep")
                    &&player.getPos().squaredDistanceTo(ownerPos)<1.0E-9,"An intact pearl must preserve stack, owner and owner position");
                pearl.discard();

                var wall=BlockPos.ofFloored(edge.add(normal.multiply(2.8)));var original=w.getBlockState(wall);
                try {
                    w.setBlockState(wall,Blocks.STONE.getDefaultState(),Block.NOTIFY_ALL);
                    var blocked=new net.minecraft.entity.projectile.thrown.SnowballEntity(w,player);
                    var direction=zone.center().subtract(wall.toCenterPos()).normalize();
                    blocked.setPosition(wall.toCenterPos().subtract(direction.multiply(2)));blocked.setVelocity(direction.multiply(9));
                    w.spawnEntity(blocked);all.add(blocked);w.tickEntity(blocked);
                    ctx.assertTrue(blocked.isRemoved(),"A solid wall before the sphere must still consume the snowball normally");
                }finally{w.setBlockState(wall,original,Block.NOTIFY_ALL);}
                var outgoing=new net.minecraft.entity.projectile.thrown.SnowballEntity(w,player);
                outgoing.setPosition(edge.subtract(normal.multiply(2.6)));outgoing.setVelocity(normal.multiply(5.5));outgoing.setNoGravity(true);
                w.spawnEntity(outgoing);all.add(outgoing);w.tickEntity(outgoing);
                ctx.assertTrue(!outgoing.isRemoved()&&outgoing.getPos().squaredDistanceTo(zone.center())>zone.radius()*zone.radius()
                    &&outgoing.getVelocity().dotProduct(normal)>0,"Shots launched inside the bubble may leave in their original direction");
                ctx.complete();
            }finally{DuskbinderWard.close(w,boss);all.forEach(Entity::discard);}
        });
    }
    private static void expectReflection(TestContext ctx,net.minecraft.entity.projectile.ProjectileEntity bolt,Vec3d before,Vec3d normal,String message){
        Vec3d expected=before.subtract(normal.multiply(2*before.dotProduct(normal))).multiply(.8);
        ctx.assertTrue(!bolt.isRemoved()&&bolt.getVelocity().squaredDistanceTo(expected)<.00001,
            message+"; expected "+expected+", actual "+bolt.getVelocity()+", removed "+bolt.isRemoved());
    }

    private static EvokerEntity spawn(ServerWorld w,Vec3d pos,ArrayList<Entity> all){
        var e=EntityType.EVOKER.create(w);e.setPosition(pos);e.setNoGravity(true);e.setAiDisabled(true);Duskbinder.equip(e);
        if(!w.spawnEntity(e))throw new IllegalStateException("Could not spawn ward caster");
        all.add(e);return e;
    }
    private static int nearby(ServerWorld w,EvokerEntity c,Vec3d point){return w.getEntitiesByClass(WardTotemEntity.class,Box.of(point,14,12,14),e->c.getUuid().equals(e.casterId())).size();}
    private static WardTotemEntity find(ServerWorld w,EvokerEntity c,Vec3d point,TestContext ctx){
        var candidates=w.getEntitiesByClass(WardTotemEntity.class,Box.of(point,14,12,14),e->c.getUuid().equals(e.casterId()));
        ctx.assertTrue(candidates.size()==1,"Expected a single physical target belonging to the captain; got "+candidates.size());
        return candidates.get(0);
    }
    private static void equipBook(ServerPlayerEntity owner){
        var book=new ItemStack(Registries.ITEM.get(new Identifier("cataclysm","character/illager_spell_book")));
        book.getOrCreateNbt().putBoolean("CataclysmAssignedSpellBook",true);book.getOrCreateNbt().putString("CataclysmSpellBookKey","Illager");
        book.getOrCreateNbt().putUuid("CataclysmBoundOwner",owner.getUuid());
        var slot=TrinketsApi.getTrinketComponent(owner).orElseThrow().getInventory().get("spell").get("book");
        CharacterSpellBookAssigner.runInternalBookMutation(()->slot.setStack(0,book));
    }
}
