package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.*;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsNetwork;

public final class RoyalDismissalGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "royal_guard_dismissal", tickLimit = 520)
    public void dismissOnlyOwnedGuardsWhoWalkAwayWithoutDrops(TestContext ctx) {
        var world=ctx.getWorld();var ground=ctx.getAbsolutePos(new BlockPos(3400,184,-3100));
        SeekRaidGameTest.floor(world,ground,37);
        Runnable[] onWorldTick={()->{}};
        ctx.runAtEveryTick(()->onWorldTick[0].run());
        SeekRaidGameTest.whenArenaReady(ctx,ground,36,()->{
            var at=ground.up();
            var owner=SeekRaidGameTest.player(world,UUID.randomUUID(),"DismissOwner",at);
            var stranger=SeekRaidGameTest.player(world,UUID.randomUUID(),"OtherCommander",at.south(22));
            var area=new Box(at).expand(48,12,48);
            List<Entity> clean=new ArrayList<>(List.of(owner,stranger));
            try {
                ctx.assertTrue(world.spawnEntity(owner)&&world.spawnEntity(stranger),"Both commanders must be in the arena world");
                SeekRaidGameTest.equipBook(owner);SeekRaidGameTest.equipBook(stranger);
                ctx.assertTrue(RtsNetwork.dismissRoyalGuards(owner)==0,"Dismissing an empty escort must not create one");
                ctx.assertTrue(RtsNetwork.summonRoyalGuards(owner,CaptainKind.BEAST_TAMER.ordinal())==7 &&
                        RtsNetwork.summonRoyalGuards(stranger,CaptainKind.ILLUSIONER.ordinal())==7,"Both owners need independent escorts");
                var all=world.getEntitiesByClass(RaiderEntity.class,area,RoyalGuards::isEscortMember);clean.addAll(all);
                var ours=all.stream().filter(r->owner.getUuid().equals(RoyalGuards.ownerId(r))).toList();
                var others=all.stream().filter(r->stranger.getUuid().equals(RoyalGuards.ownerId(r))).toList();
                var regular=mob(world,EntityType.PILLAGER,at.north(3),clean);
                ctx.assertTrue(ours.size()==8 && others.size()==7,"A Beast Tamer squad includes its separate warbeast");
                var book=dev.emi.trinkets.api.TrinketsApi.getTrinketComponent(owner).orElseThrow().getInventory().get("spell").get("book");
                book.removeStack(0);
                ctx.assertTrue(RtsNetwork.dismissRoyalGuards(owner)==0 && ours.stream().allMatch(Entity::isAlive),
                        "An owner with a real, active squad cannot dismiss it without the equipped character book");
                SeekRaidGameTest.equipBook(owner);

                var soldiers=ours.stream().filter(e->e instanceof PillagerEntity && !BeastTamer.isCaptain(e)).toList();
                var fallen=soldiers.get(0);fallen.discard();
                var gone=soldiers.get(1);var saved=gone.writeNbt(new NbtCompound());gone.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                var home=soldiers.get(2);home.setPosition(Vec3d.ofBottomCenter(at.north()));
                var distant=soldiers.get(3);distant.setPosition(Vec3d.ofBottomCenter(at.west(12)));
                var earlier=soldiers.get(4);
                var earlyNbt=earlier.writeNbt(new NbtCompound());earlier.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                var rider=(PillagerEntity)ours.stream().filter(BeastTamer::isCaptain).findFirst().orElseThrow();
                var mount=BeastTamer.mount(rider);
                var enemy=mob(world,EntityType.HUSK,at.north(18),clean);enemy.setInvulnerable(true);
                distant.setTarget(enemy);
                var first=new HashMap<RaiderEntity,Vec3d>();
                for(var e:ours)if(e!=gone && e!=fallen && e!=earlier)first.put(e,e.getPos());
                var furthest=new HashMap<RaiderEntity,Double>();
                var fromOwner=new HashMap<RaiderEntity,Double>();
                for(var e:first.keySet())fromOwner.put(e,Math.sqrt(horizontal(e.getPos(),owner.getPos())));
                ctx.assertTrue(RtsNetwork.dismissRoyalGuards(owner)>0,"The command-table handler must accept the owner's dismissal");
                ctx.assertTrue(RtsNetwork.dismissRoyalGuards(owner)==0,"Repeated clicks cannot start a second departure");
                for(var e:first.keySet())ctx.assertTrue(e.isAlive() && e.getPos().squaredDistanceTo(first.get(e))<.001,
                        "Dismissing guards already at home or farther away must not teleport or immediately remove them");
                ctx.assertTrue(world.getEntity(fallen.getUuid())==null && world.getEntity(gone.getUuid())==null,
                        "A dismissed squad must not recreate absent guards or recall them into the owner's chunk");

                // Load one saved guard while the commander still has no replacement. A stale-UUID
                // check against a newer squad alone cannot cover this case.
                var reloadedBeforeReplacement=EntityType.PILLAGER.create(world);
                reloadedBeforeReplacement.readNbt(earlyNbt);clean.add(reloadedBeforeReplacement);
                var restoredAt=reloadedBeforeReplacement.getPos();
                ctx.assertTrue(world.spawnEntity(reloadedBeforeReplacement) && reloadedBeforeReplacement.isAlive()
                                && reloadedBeforeReplacement.getUuid().equals(earlier.getUuid()),
                        "A returning old guard must start its visible departure when no replacement exists");
                first.put(reloadedBeforeReplacement,restoredAt);
                var previous=new HashMap<>(first);
                long start=world.getTime();
                boolean[] done={false};
                Runnable[] checkLateLoad={null};
                onWorldTick[0]=()->{
                    if(done[0])return;
                    if(checkLateLoad[0]!=null){checkLateLoad[0].run();return;}
                    try{
                        long elapsed=world.getTime()-start;
                        for(var e:first.keySet()) {
                            if(!e.isRemoved()){
                                var pos=e.getPos();
                                ctx.assertTrue(horizontal(pos,previous.put(e,pos))<=2.25*2.25,
                                        "Departure may walk or sprint but cannot teleport between ticks: "+e.getType()+" "+elapsed);
                                furthest.merge(e,horizontal(pos,first.get(e)),Math::max);
                                ctx.assertTrue(elapsed==0 || e.getTarget()==null,"An outgoing guard must stop fighting during departure");
                                if(e==rider && !mount.isRemoved())ctx.assertTrue(rider.getVehicle()==mount,
                                        "The Beast Tamer must leave as a rider with its original mount");
                            }
                        }
                        ctx.assertTrue(others.stream().allMatch(r->r.isAlive()&&world.getEntity(r.getUuid())==r)
                                && regular.isAlive(),"The other commander's actual guards and an ordinary pillager must remain");
                        if(first.keySet().stream().allMatch(Entity::isRemoved)){
                            for(var e:first.keySet()){
                                ctx.assertTrue(e.getRemovalReason()==Entity.RemovalReason.DISCARDED && furthest.getOrDefault(e,0D)>.75*.75,
                                        "Each loaded guard, including the mounted pair, must move visibly before discarding: "+e.getType());
                            }
                            ctx.assertTrue(Math.sqrt(horizontal(home.getPos(),owner.getPos()))>fromOwner.get(home)+.5
                                    && Math.sqrt(horizontal(distant.getPos(),owner.getPos()))>fromOwner.get(distant)+.5,
                                    "Nearby and distant guards must depart away from the commander");
                            ctx.assertTrue(world.getEntitiesByClass(ItemEntity.class,area,e->true).isEmpty()
                                    && world.getEntitiesByClass(ExperienceOrbEntity.class,area,e->true).isEmpty(),
                                    "Dismissal must yield neither dropped equipment nor experience");
                            checkLateLoad[0]=checkReloadedMember(ctx,world,owner,others,gone,saved,area,clean);
                        } else ctx.assertTrue(elapsed<260,"All loaded guards must finish leaving within the bounded departure");
                    }catch(Throwable failure){done[0]=true;clean.forEach(Entity::discard);throw failure;}
                };
            }catch(Throwable ex){clean.forEach(Entity::discard);throw ex;}
        });
    }

    private static double horizontal(Vec3d a,Vec3d b){double x=a.x-b.x,z=a.z-b.z;return x*x+z*z;}

    private static Runnable checkReloadedMember(TestContext ctx,ServerWorld world,net.minecraft.server.network.ServerPlayerEntity owner,
                                             List<RaiderEntity> others,RaiderEntity gone,NbtCompound saved,Box area,List<Entity> clean){
        ctx.assertTrue(RtsNetwork.dismissRoyalGuards(owner)==0,"After dismissal the old squad must not be selectable");
        ctx.assertTrue(RtsNetwork.summonRoyalGuards(owner,CaptainKind.ILLUSIONER.ordinal())==7,
                "The old dismissed captain must not prevent a new guard detail from being selected");
        var fresh=world.getEntitiesByClass(RaiderEntity.class,area,e->owner.getUuid().equals(RoyalGuards.ownerId(e)));clean.addAll(fresh);
        ctx.assertTrue(fresh.size()==7,"The replacement squad must contain fresh members only");
        var restored=EntityType.PILLAGER.create(world);restored.readNbt(saved);clean.add(restored);
        ctx.assertTrue(restored.getUuid().equals(gone.getUuid()),"A chunk reload must preserve the identity of the old member");
        var near=restored.getPos();
        boolean spawned=world.spawnEntity(restored);
        ctx.assertTrue(spawned || restored.isRemoved(),"The simulated chunk reload must be evaluated by the dismissal lifecycle");
        long start=world.getTime();boolean[] done={false};Vec3d[] last={near};
        return ()->{
            if(done[0])return;
            try {
                ctx.assertTrue(fresh.stream().allMatch(Entity::isAlive)&&others.stream().allMatch(Entity::isAlive),
                        "Reloading an old squad must not dismiss its replacement or another commander's escort");
                if(restored.isRemoved()){
                    ctx.assertTrue(world.getEntity(gone.getUuid())==null && restored.getRemovalReason()==Entity.RemovalReason.DISCARDED,
                            "The member that was unloaded when dismissed must never return as a combat guard");
                    done[0]=true;clean.forEach(Entity::discard);ctx.complete();return;
                }
                ctx.assertTrue(horizontal(restored.getPos(),last[0])<2.25*2.25 && restored.getTarget()==null,
                        "An old member must not teleport to the current commander or resume attacking after reload");
                last[0]=restored.getPos();
                ctx.assertTrue(world.getTime()-start<210,"The dismissed member must not survive its original order");
            }catch(Throwable ex){done[0]=true;clean.forEach(Entity::discard);throw ex;}
        };
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "royal_guard_threats", tickLimit = 160)
    public void escortProactivelyFindsHostileAndNeutralMobsAndSparesAllies(TestContext ctx){
        var world=ctx.getWorld();var ground=ctx.getAbsolutePos(new BlockPos(3360,175,-3200));
        SeekRaidGameTest.floor(world,ground,12);
        SeekRaidGameTest.whenArenaReady(ctx,ground,12,()->{
            var home=ground.up();var owner=SeekRaidGameTest.player(world,UUID.randomUUID(),"RoyalCommander",home);
            var ally=SeekRaidGameTest.player(world,UUID.randomUUID(),"PillagerFriend",home.south(2));
            List<Entity> clean=new ArrayList<>(List.of(owner,ally));
            try{
                SeekRaidGameTest.equipBook(owner);SeekRaidGameTest.equipBook(ally);world.spawnEntity(owner);world.spawnEntity(ally);
                var guard=mob(world,EntityType.PILLAGER,home.east(1),clean);
                guard.addCommandTag(RoyalGuards.TAG);guard.addCommandTag("cataclysm_royal_owner_"+owner.getUuid());guard.addCommandTag(SeekHornRaid.RAIDER_TAG);
                var ai=new SeekRaidTargetGoal(guard);
                for(var type:List.of(EntityType.SPIDER,EntityType.ENDERMAN,EntityType.PIGLIN,EntityType.SLIME,EntityType.VILLAGER,EntityType.IRON_GOLEM)){
                    var monster=mob(world,type,home.west(3),clean);ai.start();
                    ctx.assertTrue(guard.getTarget()==monster && SeekHornRaid.validTarget(guard,monster),
                            "A neutral or hostile "+type+" must be acquired before it damages anybody");
                    monster.discard();guard.setTarget(null);
                }
                var wolf=mob(world,EntityType.WOLF,home.east(3),clean);wolf.setOwner(owner);
                var cow=mob(world,EntityType.COW,home.west(3),clean);var wildWolf=mob(world,EntityType.WOLF,home.south(3),clean);
                var friendly=mob(world,EntityType.PILLAGER,home.north(4),clean);
                var teamMob=mob(world,EntityType.HUSK,home.north(3),clean);
                var board=world.getScoreboard();var team=board.addTeam("royal_test_ally");
                try{
                    board.addPlayerToTeam(owner.getEntityName(),team);board.addPlayerToTeam(teamMob.getEntityName(),team);
                    for(var friend:List.of(owner,ally,wolf,cow,wildWolf,friendly,teamMob)){
                        guard.setAttacker(friend);ai.start();
                        ctx.assertTrue(!SeekHornRaid.validTarget(guard,friend)&&guard.getTarget()==null,
                                "A friendly player, teammate, companion or passive animal must be protected even on retaliation: "+friend);
                    }
                }finally{board.removeTeam(team);}
                ctx.complete();
            }finally{clean.forEach(Entity::discard);}
        });
    }

    private static <T extends MobEntity> T mob(ServerWorld w,EntityType<T> type,BlockPos feet,List<Entity> clean){
        T mob=type.create(w);mob.setAiDisabled(true);mob.setPersistent();mob.setPosition(Vec3d.ofBottomCenter(feet));
        if(!w.spawnEntity(mob))throw new AssertionError("Could not place "+type);
        clean.add(mob);return mob;
    }
}
