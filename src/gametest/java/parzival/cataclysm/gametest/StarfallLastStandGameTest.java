package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallGravity;

public final class StarfallLastStandGameTest implements FabricGameTest {
    private static final Map<UUID, Deaths> WATCHED = new HashMap<>();

    private static final class Deaths {
        int count;
        Entity killer;
    }

    static {
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
            var record = WATCHED.get(victim.getUuid());
            if (record != null) {
                record.count++;
                record.killer = source.getAttacker();
            }
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_last_stand", tickLimit = StarfallLastStand.DEATH + 180)
    public void lethalHitBeginsOneLastStandAndRetainsKillCredit(TestContext test) {
        var world = test.getWorld();
        var center = test.getAbsolutePos(new BlockPos(4, 95, 8140));
        // Elevated, separate platforms keep other GameTest entities out of the spell and allow the
        // damage bounds to be exercised without changing thousands of unrelated terrain blocks.
        var positions = List.of(center, center.east(34), center.east(45), center.west(10), center.north(9));
        for (var pad : positions) SeekRaidGameTest.floor(world, pad.down(), 3);
        test.createTimedTaskRunner().createAndAdd(() -> {
            for (var pad : positions) test.assertTrue(world.shouldTickEntity(pad), "Waiting for a last-stand fixture chunk");
        }).createAndAddReported(() -> exercise(test, center));
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_last_stand", tickLimit = StarfallLastStand.DEATH + 180)
    public void commandStartsSameRitualAndWorldSaveResumesBeforeImpact(TestContext test) {
        var world = test.getWorld();
        var center = test.getAbsolutePos(new BlockPos(4, 95, 8470));
        SeekRaidGameTest.floor(world, center.down(), 8);
        SeekRaidGameTest.whenArenaReady(test, center, 8, () -> {
            List<Entity> actors = new ArrayList<>();
            var boss = mob(world, EntityType.ILLUSIONER, center, actors);
            boss.setAiDisabled(false);
            boss.addCommandTag(IllusionerCaptain.TAG);
            var victim = mob(world, EntityType.VILLAGER, center.east(3), actors);
            var source = world.getServer().getCommandSource().withWorld(world)
                    .withLevel(2).withPosition(Vec3d.ofBottomCenter(center));
            var dispatcher = world.getServer().getCommandManager().getDispatcher();
            String command = "illagerrts captain_event illusioner last_stand";
            Runnable cleanup = () -> actors.forEach(Entity::discard);
            try {
                test.assertTrue(dispatcher.execute(command, source) == 1 && StarfallLastStand.active(boss),
                        "The operator event must start the lethal ritual on the nearby captain");
                test.assertTrue(dispatcher.execute(command, source) == 0,
                        "Running the event again must not restart it or create a second dying captain");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                cleanup.run();
                throw new AssertionError(ex);
            } catch (RuntimeException | AssertionError failure) {
                cleanup.run();
                throw failure;
            }
            later(test, StarfallLastStand.STACK + 3, cleanup, () -> {
                var saved = boss.writeNbt(new net.minecraft.nbt.NbtCompound());
                var restored = EntityType.ILLUSIONER.create(world);
                boss.discard();
                restored.readNbt(saved);
                actors.add(restored);
                test.assertTrue(world.spawnEntity(restored) && StarfallLastStand.active(restored),
                        "An entity restored from a world save must still be performing its last stand");
                float before = victim.getHealth();
                int remaining = StarfallLastStand.IMPACT - (StarfallLastStand.STACK + 3);
                later(test, remaining + 3, cleanup, () ->
                        test.assertTrue(restored.isAlive() && before - victim.getHealth() >= 10,
                                "The restored captain must fire on the original schedule without replaying the barrage"));
                later(test, StarfallLastStand.DEATH - (StarfallLastStand.STACK + 3) + 4, cleanup, () -> {
                    try {
                        test.assertTrue(!restored.isAlive(), "The restored ritual must still complete its vanilla death");
                        test.complete();
                    } finally { cleanup.run(); }
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_last_stand", tickLimit = 200)
    public void gravityBelongsOnlyToLivingDeathCirclesAndNeverStacks(TestContext test) {
        var world = test.getWorld();
        var center = test.getAbsolutePos(new BlockPos(4, 95, 8850));
        SeekRaidGameTest.floor(world, center.down(), 8);
        SeekRaidGameTest.floor(world, center.east(41).down(), 2);
        SeekRaidGameTest.whenArenaReady(test, center, 8, () -> {
            List<Entity> actors = new ArrayList<>();
            Runnable cleanup = () -> actors.forEach(Entity::discard);
            var boss = mob(world, EntityType.ILLUSIONER, center, actors);
            boss.addCommandTag(IllusionerCaptain.TAG);
            boss.setAiDisabled(false);
            var animal = mob(world, EntityType.COW, center.east(5), actors);
            var zombie = mob(world, EntityType.HUSK, center.south(6), actors);
            var golem = mob(world, EntityType.IRON_GOLEM, center.north(3), actors);
            var friendly = mob(world, EntityType.PILLAGER, center.north(6), actors);
            final double zombieSpeed = zombie.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            var savedHostile = new net.minecraft.nbt.NbtCompound();

            var traveler = player(world, "StarfallWalker", center.west(6), GameMode.SURVIVAL, actors);
            var observer = player(world, "StarfallObserver", center.west(3), GameMode.SPECTATOR, actors);
            var director = player(world, "StarfallDirector", center.south(4), GameMode.CREATIVE, actors);
            var second = mob(world, EntityType.ILLUSIONER, center.west(7), actors);
            second.addCommandTag(IllusionerCaptain.TAG);
            traveler.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 1000, 0));
            double normal = traveler.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            var origin = Vec3d.ofBottomCenter(center);
            var source = world.getServer().getCommandSource().withWorld(world).withPosition(origin).withLevel(2);
            try {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT)
                        && world.getServer().getCommandManager().getDispatcher()
                        .execute("illagerrts captain_event illusioner domain", source) == 1,
                        "The normal captain domain must be started for the comparison");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                cleanup.run();
                throw new AssertionError(ex);
            } catch (RuntimeException | AssertionError failure) {
                cleanup.run();
                throw failure;
            }
            int open = IllusionerCaptain.OPEN + 5;
            int expanded = open + StarfallLastStand.BARRAGE + 7;
            Vec3d[] seal = { origin };
            later(test, open, cleanup, () -> {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(traveler, normal)
                                && !StarfallGravity.pulled(zombie) && !StarfallGravity.pulled(traveler),
                        "The ordinary, fully open Starfall Domain must leave movement unchanged");
                boss.damage(world.getDamageSources().magic(), 1000);
                seal[0] = boss.getPos();
                traveler.setPosition(seal[0].add(36, 0, 0));
            });
            later(test, open + 4, cleanup, () -> {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(traveler, normal),
                        "A player inside the final radius must remain unaffected until the growing ground seal reaches them");
            });
            later(test, open + StarfallLastStand.BARRAGE - 6, cleanup, () -> {
                test.assertTrue(traveler.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(traveler, normal * .70)
                                && !director.hasStatusEffect(StarfallGravity.EFFECT)
                                && !observer.hasStatusEffect(StarfallGravity.EFFECT) && !animal.hasStatusEffect(StarfallGravity.EFFECT),
                        "Survival player drag must compose with Speed; passive animals, creative and spectator remain unaffected");
                test.assertTrue(StarfallGravity.pulled(traveler) && StarfallGravity.pulled(zombie) && StarfallGravity.pulled(golem)
                                && zombie.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(zombie, zombieSpeed * .70),
                        "Players, hostile mobs and enemy golems must carry the synchronized pull mark and its drag");
                test.assertTrue(!StarfallGravity.pulled(friendly) && !friendly.hasStatusEffect(StarfallGravity.EFFECT)
                                && !StarfallGravity.pulled(boss) && !StarfallGravity.pulled(animal)
                                && !StarfallGravity.pulled(observer) && !StarfallGravity.pulled(director),
                        "A passive animal, allied illager, caster, spectator or creative player must not sink");
                zombie.writeNbt(savedHostile);
                zombie.setPosition(seal[0].add(44,0,0));
                traveler.setPosition(seal[0].add(40.5, 0, 0));
            });
            later(test, open + StarfallLastStand.BARRAGE - 1, cleanup, () -> {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT),
                        "The outermost rim must still be clear a few ticks before the seal finishes expanding");
            });
            later(test, expanded, cleanup, () -> {
                test.assertTrue(traveler.hasStatusEffect(StarfallGravity.EFFECT), "The ground circle must include its rim");
                test.assertTrue(!StarfallGravity.pulled(zombie) && !zombie.hasStatusEffect(StarfallGravity.EFFECT)
                                && atSpeed(zombie, zombieSpeed),
                        "An enemy leaving the runes must lose the observer marker and regain normal movement");
                zombie.setPosition(second.getPos().add(0, 0, 0));
                traveler.setPosition(seal[0].add(40.75, 0, 0));
            });
            later(test, expanded + 4, cleanup, () -> {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(traveler, normal),
                        "Walking past the rim must restore normal speed without clearing the unrelated Speed effect");
                traveler.setPosition(seal[0].add(0, 13, 0));
            });
            later(test, expanded + 8, cleanup, () -> {
                test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT),
                        "A player above the death circle's vertical reach must not receive gravity");
                traveler.setPosition(second.getPos().add(0, 10, 0));
            });
            later(test, expanded + 12, cleanup, () -> {
                test.assertTrue(traveler.hasStatusEffect(StarfallGravity.EFFECT), "Re-entering the circle must restore gravity");
                second.damage(world.getDamageSources().magic(), 1000);
            });
            later(test, expanded + 16, cleanup, () -> {
                test.assertTrue(StarfallLastStand.active(second) && atSpeed(traveler, normal * .70),
                        "Two overlapping death circles must still slow movement by exactly 30%");
                boss.discard();
            });
            later(test, expanded + 20, cleanup, () -> {
                test.assertTrue(traveler.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(traveler, normal * .70),
                        "The surviving circle must retain its gravity after the other captain is removed");
                test.assertTrue(StarfallGravity.pulled(zombie) && atSpeed(zombie, zombieSpeed*.70),
                        "An overlapping circle must keep the hostile mob marked once the first caster is gone");
                second.discard();
            });
            later(test, expanded + 24, cleanup, () -> {
                try {
                    test.assertTrue(!traveler.hasStatusEffect(StarfallGravity.EFFECT) && traveler.hasStatusEffect(StatusEffects.SPEED)
                                    && atSpeed(traveler, normal),
                            "Removing the last circle must clear only its own movement effect");
                    test.assertTrue(!StarfallGravity.pulled(traveler) && !StarfallGravity.pulled(zombie)
                                    && !zombie.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(zombie, zombieSpeed),
                            "Removing the last circle must clear visual pull markers and movement modifiers");
                    var restored = EntityType.HUSK.create(world);
                    restored.readNbt(savedHostile);
                    restored.setUuid(UUID.randomUUID());
                    actors.add(restored);
                    test.assertTrue(world.spawnEntity(restored) && !StarfallGravity.pulled(restored)
                                    && !restored.hasStatusEffect(StarfallGravity.EFFECT) && atSpeed(restored, zombieSpeed),
                            "Loading a mob saved inside a vanished death field must not restore its drag");
                    test.complete();
                } finally { cleanup.run(); }
            });
        });
    }

    private static boolean atSpeed(net.minecraft.entity.LivingEntity player, double expected) {
        return Math.abs(player.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) - expected) < .000001;
    }

    private static void exercise(TestContext test, BlockPos center) {
        var world = test.getWorld();
        List<Entity> actors = new ArrayList<>();
        var boss = mob(world, EntityType.ILLUSIONER, center, actors);
        boss.addCommandTag(IllusionerCaptain.TAG);
        var record = new Deaths();
        WATCHED.put(boss.getUuid(), record);
        Runnable cleanup = () -> {
            WATCHED.remove(boss.getUuid());
            actors.forEach(Entity::discard);
        };
        try {
            var director = player(world, "LastStandKiller", center.north(2), GameMode.CREATIVE, actors);
            var unmarked = mob(world, EntityType.ILLUSIONER, center.south(2), actors);
            var lethal = world.getDamageSources().playerAttack(director);
            unmarked.damage(lethal, 1000);
            test.assertTrue(!unmarked.isAlive() && !StarfallLastStand.active(unmarked),
                    "An ordinary Illusioner must still die to the first lethal hit");

            var core = mob(world, EntityType.VILLAGER, center.east(2), actors);
            var pillager = mob(world, EntityType.PILLAGER, center.west(10), actors);
            var outer = mob(world, EntityType.VILLAGER, center.east(34), actors);
            var beyond = mob(world, EntityType.VILLAGER, center.east(45), actors);
            // Both levitate far above the small rays. Only the first is inside the 27-block-radius final column.
            var highInner = mob(world, EntityType.VILLAGER, center.east(26).up(86), actors);
            var highOuter = mob(world, EntityType.VILLAGER, center.east(28).up(86), actors);
            var player = player(world, "LastStandTarget", center.north(9), GameMode.SURVIVAL, actors);
            var spectator = player(world, "LastStandWatch", center.west(2), GameMode.SPECTATOR, actors);
            float playerHp = player.getHealth(), directorHp = director.getHealth(), spectatorHp = spectator.getHealth();
            boss.damage(lethal, 1000);
            test.assertTrue(StarfallLastStand.RADIUS == IllusionerCaptain.RADIUS * 1.5 && StarfallLastStand.FINISH_RADIUS == IllusionerCaptain.RADIUS
                            && boss.isAlive() && StarfallLastStand.active(boss) && record.count == 0,
                    "The captain's lethal hit must open the larger ritual without reporting a death yet");
            float[] coreAfterBarrage = new float[1], outerAfterBarrage = new float[1];

            later(test, StarfallLastStand.BARRAGE - 4, cleanup, () -> {
                boss.timeUntilRegen = 0;
                boss.damage(world.getDamageSources().magic(), 1000);
                test.assertTrue(boss.isAlive() && record.count == 0 && core.getHealth() == 100
                                && outer.getHealth() == 100 && pillager.getHealth() == 100,
                        "A second lethal hit cannot interrupt the kneel or fire the barrage before the warning finishes");
            });

            later(test, StarfallLastStand.STACK + 6, cleanup, () -> {
                coreAfterBarrage[0] = core.getHealth();
                outerAfterBarrage[0] = outer.getHealth();
                test.assertTrue(core.getHealth() < 100 && core.getHealth() >= 100 - (StarfallLastStand.STACK - StarfallLastStand.BARRAGE + 9) / 10
                                && pillager.getHealth() == 100 && outer.getHealth() < 100
                                && player.getHealth() < playerHp && player.isAlive(),
                        "The barrage must hit enemies throughout the domain and spare allied pillagers");
                test.assertTrue(beyond.getHealth() == 100 && highInner.getHealth() == 100 && highOuter.getHealth() == 100
                                && director.getHealth() == directorHp
                                && spectator.getHealth() == spectatorHp && record.count == 0,
                        "The first stage must spare out-of-range, creative and spectator targets");
                player.setPosition(Vec3d.ofBottomCenter(center.west(35)));
            });

            double[] outwardSpeed = {0};
            later(test, StarfallLastStand.IMPACT - 3, cleanup, () -> {
                outer.setPosition(Vec3d.ofBottomCenter(center.east(34)));
                outer.setVelocity(Vec3d.ZERO);
                outer.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(0);
            });
            test.runAtEveryTick(() -> outwardSpeed[0] = Math.max(outwardSpeed[0], outer.getVelocity().x));
            later(test, StarfallLastStand.IMPACT + 6, cleanup, () -> {
                test.assertTrue(pillager.getHealth() == 100 && coreAfterBarrage[0] - core.getHealth() >= 75 && outer.getHealth() == outerAfterBarrage[0],
                        "The descending beam must hit the central column much harder and leave the outer ring alone");
                test.assertTrue(highInner.getHealth() <= 20 && highOuter.getHealth() == 100,
                        "At 86 blocks up, the final column must hit a target 26 blocks from the axis and spare one 28 blocks out");
                test.assertTrue(boss.isAlive() && record.count == 0 && beyond.getHealth() == 100,
                        "The caster must live long enough to fire the final shot at its full radius");
                test.assertTrue(player.isAlive() && player.hasStatusEffect(StarfallGravity.EFFECT),
                        "A player outside the central beam but still inside the death seal must stay slowed through the strike");
            });

            later(test, StarfallLastStand.SACRIFICE + 3, cleanup, () -> {
                test.assertTrue(!boss.isAlive() && !StarfallLastStand.active(boss)
                                && record.count == 1 && record.killer == director,
                        "The original attacker must receive one real vanilla death while the full beam is still firing");
            });
            later(test, StarfallLastStand.IMPACT + 28, cleanup, () -> {
                test.assertTrue(outwardSpeed[0] > .7 && outer.getHealth()==outerAfterBarrage[0],
                        "The pressure wave must push the villager outward beyond the damaging column: speed=" + outwardSpeed[0] + ", hp=" + outer.getHealth() + ", position=" + outer.getPos());
            });

            later(test, StarfallLastStand.SACRIFICE + 26, cleanup, () -> {
                test.assertTrue(boss.isRemoved() && highOuter.getHealth() == 100,
                        "The captain's vanilla death animation must have finished before testing the detached beam");
                highOuter.setPosition(Vec3d.ofBottomCenter(center.east(2).up(86)));
            });
            later(test, StarfallLastStand.IMPACT + 45, cleanup, () ->
                    test.assertTrue(highOuter.getHealth() <= 60 && record.count == 1,
                            "A fresh arrival in the detached beam must take damage after its caster is removed"));
            // New entrants test the visible slivers and blackouts after the old beam would have ended.
            var probes=new MobEntity[5];
            later(test, StarfallLastStand.IMPACT + 106, cleanup, () -> {
                probes[0]=mob(world,EntityType.VILLAGER,center.up(20),actors); // lower section
                probes[1]=mob(world,EntityType.VILLAGER,center.up(55),actors); // middle section
                probes[2]=mob(world,EntityType.VILLAGER,center.up(41),actors); // lower fracture
                probes[3]=mob(world,EntityType.VILLAGER,center.east(2).up(55),actors); // outside the thin shaft
            });
            later(test, StarfallLastStand.IMPACT + 114, cleanup, () ->
                    test.assertTrue(probes[0].getHealth()==100 && probes[1].getHealth()==60
                                    && probes[2].getHealth()==100 && probes[3].getHealth()==100,
                            "The thin beam must damage its bright middle, sparing the black lower section, gap and outside"));
            later(test, StarfallLastStand.IMPACT + 124, cleanup, () -> {
                test.assertTrue(probes[0].getHealth()==60 && probes[1].getHealth()==60 && probes[2].getHealth()==100,
                        "The lower section relights while the middle blackens and the fracture stays harmless");
                probes[4]=mob(world,EntityType.VILLAGER,center.up(96),actors);
            });
            later(test, StarfallLastStand.IMPACT + 134, cleanup, () ->
                    test.assertTrue(probes[4].getHealth()==100,
                            "The final upper blackout must spare a target in the beam's bright counterpart"));
            later(test, StarfallLastStand.DEATH + 2, cleanup, () ->
                    beyond.setPosition(Vec3d.ofBottomCenter(center.up(53))));
            later(test, StarfallLastStand.DEATH + 30, cleanup, () -> {
                try {
                    test.assertTrue(!boss.isAlive() && boss.isRemoved() && record.count == 1 && record.killer == director,
                            "One credited vanilla death must complete the finale even after a second, unattributed lethal hit");
                    test.assertTrue(beyond.getHealth() == 100, "The spent beam must stop dealing damage");
                    test.assertTrue(director.getHealth() == directorHp && spectator.getHealth() == spectatorHp,
                            "The final column must also spare creative and spectator players");
                    test.assertTrue(player.isAlive() && !player.hasStatusEffect(StarfallGravity.EFFECT),
                            "A surviving player must lose Starfall Gravity when the captain dies");
                    test.complete();
                } finally { cleanup.run(); }
            });
        } catch (RuntimeException | AssertionError failure) {
            cleanup.run();
            throw failure;
        }
    }

    private static void later(TestContext test, int delay, Runnable cleanup, Runnable assertion) {
        test.waitAndRun(delay, () -> {
            try { assertion.run(); }
            catch (RuntimeException | AssertionError failure) { cleanup.run(); throw failure; }
        });
    }

    private static <T extends MobEntity> T mob(ServerWorld world, EntityType<T> type, BlockPos pos, List<Entity> actors) {
        T entity = type.create(world);
        entity.setPosition(Vec3d.ofBottomCenter(pos));
        entity.setAiDisabled(true);
        entity.setNoGravity(true);
        entity.setPersistent();
        entity.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
        entity.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
        entity.setHealth(100);
        if (!world.spawnEntity(entity)) throw new IllegalStateException("Could not spawn last-stand test mob");
        actors.add(entity);
        return entity;
    }

    private static ServerPlayerEntity player(ServerWorld world, String name, BlockPos pos, GameMode mode, List<Entity> actors) {
        var p = SeekRaidGameTest.player(world, UUID.randomUUID(), name, pos);
        p.changeGameMode(mode);
        p.setNoGravity(true);
        p.getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE).setBaseValue(1);
        p.getHungerManager().setFoodLevel(10);
        if (!world.spawnEntity(p)) throw new IllegalStateException("Could not spawn last-stand test player");
        actors.add(p);
        return p;
    }
}
