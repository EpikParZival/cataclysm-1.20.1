package parzival.cataclysm.character.build.power.illagerrts.raid;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class DuskSerpentGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_body", tickLimit = 40)
    public void animatedBodyJoinsBothFangsAndBurrowOnEverySurface(TestContext ctx) {
        var root = new Vec3d(-17.75, 4.5, 23.125);
        for (Direction face : Direction.values()) {
            var normal = Vec3d.of(face.getVector());
            var forward = face.getAxis() == Direction.Axis.X ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
            var lateral = normal.crossProduct(forward).normalize();
            var hinge = root.add(normal.multiply(1.3)).add(forward.multiply(3.2));
            double largestSway = 0;
            for (double phase : new double[]{0, .8, 2.7, 4.6}) {
                var base = FangBodyCurve.center(root, normal, hinge, forward, lateral, 0, phase);
                var jaw = FangBodyCurve.center(root, normal, hinge, forward, lateral, 1, phase);
                ctx.assertTrue(base.squaredDistanceTo(root) < 1E-12 && jaw.squaredDistanceTo(hinge) < 1E-12,
                        "The animated body must attach to its burrow and jaw hinge on " + face);
                var tailTangent = FangBodyCurve.center(root, normal, hinge, forward, lateral, .001, phase).subtract(base).normalize();
                var jawTangent = jaw.subtract(FangBodyCurve.center(root, normal, hinge, forward, lateral, .999, phase)).normalize();
                ctx.assertTrue(tailTangent.dotProduct(normal) > .99 && jawTangent.dotProduct(forward) > .99,
                        "The tail must emerge along the surface normal and join the jaw along its axis on " + face);
                var previous = base;
                for (int i = 1; i <= 48; ++i) {
                    double t = i / 48.0;
                    var point = FangBodyCurve.center(root, normal, hinge, forward, lateral, t, phase);
                    var resting = FangBodyCurve.center(root, normal, hinge, forward, lateral, t, 0);
                    ctx.assertTrue(point.squaredDistanceTo(previous) < .25,
                            "Neighbouring body sections must remain continuous on " + face);
                    largestSway = Math.max(largestSway, Math.abs(point.subtract(resting).dotProduct(lateral)));
                    previous = point;
                }
            }
            ctx.assertTrue(largestSway > .02, "The middle of the body must visibly undulate with time on " + face);
            for (double span : new double[]{0, .0001, .05}) {
                var closeJaw = root.add(normal.multiply(span));
                for (int i = 0; i <= 16; ++i) {
                    var p = FangBodyCurve.center(root, normal, closeJaw, forward, lateral, i / 16.0, 1.5);
                    ctx.assertTrue(p.squaredDistanceTo(root) < 1,
                            "A nearly retracted worm must remain finite and close to its burrow");
                }
            }
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_contact_pose", tickLimit = 40)
    public void fangsCloseOnTheMovingContactAndBothNeckLinksEnterTheJaw(TestContext ctx) {
        var root = new Vec3d(20.5, 65.1, -24.25);
        final double width = .6;
        for (var face : Direction.values()) {
            var normal = Vec3d.of(face.getVector());
            var along = face.getAxis() == Direction.Axis.X ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
            var lateral = normal.crossProduct(along).normalize();
            for (double span : new double[]{3, 4.5, 6}) {
                Vec3d previous = null;
                double open = 0;
                for (int step = 0; step <= 16; ++step) {
                    double t = step / 16.0;
                    var contact = root.add(along.multiply(span + .4 * t)).add(normal.multiply(.9 - .65 * t))
                            .add(lateral.multiply(.32 * t));
                    var pose = FangBitePose.solve(root, normal, along, contact, 1, width, t);
                    ctx.assertTrue(pose.mouth().squaredDistanceTo(contact) < 1E-8,
                            "The opening between the teeth must stay on the translated contact as the jaws close on " + face);
                    ctx.assertTrue(Math.abs(1 - pose.forward().lengthSquared()) < 1E-5 &&
                                    (previous == null || previous.dotProduct(pose.forward()) > .9),
                            "The jaw must not flip across consecutive poses during a moving bite on " + face);
                    previous = pose.forward();
                    if (step == 0) open = pose.gap();
                    if (step == 16) {
                        ctx.assertTrue(Math.abs(pose.gap() - .88 * width) < .035 && open > pose.gap(),
                                "The closing teeth must visibly grip the target's width");
                        // The renderer builds seven links. Test both full joints, not only the mathematical endpoint tangent.
                        for (double phase : new double[]{-.8, 0, 1.7, 3.2, 4.8}) {
                            var p = FangBodyCurve.center(root, normal, pose.socket(), pose.forward(), lateral, 5 / 7.0, phase);
                            for (int joint = 6; joint <= 7; ++joint) {
                                var q = FangBodyCurve.center(root, normal, pose.socket(), pose.forward(), lateral, joint / 7.0, phase);
                                ctx.assertTrue(q.subtract(p).normalize().dotProduct(pose.forward()) > .87,
                                        "Both final neck links must feed into the back of the jaw on " + face + " (link " + joint + ")");
                                p = q;
                            }
                            ctx.assertTrue(p.squaredDistanceTo(pose.socket()) < 1E-10,
                                    "The neck mesh must end inside the jaw socket");
                        }
                    }
                }
            }
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_phase", tickLimit = 120)
    public void brokenCrownOrShatteredShellUnlockTheAmbush(TestContext ctx) {
        arena(ctx, a -> {
            try {
                var caster = a.captain(a.base);
                ctx.assertTrue(!DuskSerpents.enabled(caster), "An intact crown and shield must keep the original giant fang");
                ctx.assertTrue(Duskbinder.saveFromDeath(caster, a.world.getDamageSources().generic())
                        && Duskbinder.isPhaseTwo(caster) && !DuskSerpents.enabled(caster),
                        "A personal resurrection with an intact crown must not unlock snakes");
                ctx.assertTrue(Duskbinder.breakWardTotem(a.world, caster) && DuskSerpents.enabled(caster),
                        "Breaking the crown alone unlocks snakes");
                var other = a.captain(a.base.up(34));
                ctx.assertTrue(Duskbinder.commandWard(a.world, other), "An independent intact ward must open");
                Duskbinder.shatterWard(other, Duskbinder.activeWard(other).center().add(16, 0, 0));
                ctx.assertTrue(other.isAlive() && Duskbinder.wardShattered(other) && DuskSerpents.enabled(other),
                        "A captain who survives the shell's detonation must retain the snake phase");
                ctx.assertTrue(!DuskSerpents.enabled(a.mob(EntityType.EVOKER, a.base.north(3))),
                        "Ordinary evokers must not gain the captain's ambush");
                ctx.complete();
            } finally { a.close(); }
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_surfaces", tickLimit = 120)
    public void fangsCanEmergeFromFloorWallAndRoof(TestContext ctx) {
        arena(ctx, a -> {
            try {
                for (BlockPos p : BlockPos.iterate(a.base.add(-3, -1, -3), a.base.add(3, 3, 3))) {
                    int dx = Math.abs(p.getX() - a.base.getX()), dz = Math.abs(p.getZ() - a.base.getZ());
                    boolean solid = p.getY() == a.base.getY() - 1 || p.getY() == a.base.getY() + 3 || dx == 3 || dz == 3;
                    a.block(p, solid ? Blocks.STONE : Blocks.AIR);
                }
                var prey = a.mob(EntityType.VILLAGER, a.base);
                for (int variation = 0; variation < 3; variation++) {
                    var anchor = DuskSerpentTerrain.find(a.world, prey, variation);
                    ctx.assertTrue(anchor != null, "A sealed stone chamber provides a surface for each approach");
                    var face = anchor.face();
                    ctx.assertTrue(switch (variation) {
                        case 0 -> face == Direction.UP;
                        case 1 -> face.getAxis().isHorizontal();
                        default -> face == Direction.DOWN;
                    }, "Unexpected anchor face for approach " + variation + ": " + face);
                    var normal = Vec3d.of(face.getVector());
                    var inward = BlockPos.ofFloored(anchor.point().subtract(normal.multiply(.12)));
                    var outward = BlockPos.ofFloored(anchor.point().add(normal.multiply(.12)));
                    ctx.assertTrue(a.world.getBlockState(inward).isOf(Blocks.STONE) && a.world.getBlockState(outward).isAir(),
                            "The actual mesh origin must sit on an exposed stone/air interface");
                }
                a.floor(8);
                var launch = DuskSerpentTerrain.find(a.world, prey, 0);
                ctx.assertTrue(launch!=null && launch.point().distanceTo(prey.getPos()) >= 4.5,
                        "On open ground the jaws must leap from a visible distance");
                var caster = a.captain(a.base.west(2));
                Duskbinder.breakWardTotem(a.world,caster);
                var distant = a.mob(EntityType.HUSK, a.base.east(19));
                a.block(distant.getBlockPos().down(),Blocks.STONE);
                ctx.assertTrue(Duskbinder.commandFang(a.world,caster,distant),
                        "Broken-crown fangs must be able to ambush an enemy 21 blocks from the captain");
                prey.setPosition(Vec3d.ofBottomCenter(a.base.up(25)));
                ctx.assertTrue(DuskSerpentTerrain.find(a.world, prey, 0) == null,
                        "A target floating high in open air has no physical surface for a fang");
                ctx.complete();
            } finally { a.close(); }
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_ambush", tickLimit = 430)
    public void huntingWakesOnApproachAndDealsVanillaSuffocation(TestContext ctx) {
        // The global test world also hosts unrelated raid captains and spells. Use the same
        // ticket as the template but put this encounter high above the other combat arenas.
        arena(ctx, 286, a -> {
            a.floor(10);
            var boss = a.captain(a.base.west(3));
            var ally = a.mob(EntityType.PILLAGER, a.base);
            var player = a.player(a.base.up(28));
            // Vanilla TestServer leaves PvP disabled. Commanded captains follow the server's PvP policy.
            boolean oldPvp = a.world.getServer().isPvpEnabled();
            a.world.getServer().setPvpEnabled(true);
            a.onClose.add(() -> a.world.getServer().setPvpEnabled(oldPvp));
            ctx.assertTrue(RaidCaptains.canAttack(boss, player), "The test player must be an eligible enemy before approaching");
            ctx.assertTrue(Duskbinder.breakWardTotem(a.world, boss), "The captain must enter the broken-crown phase");
            ctx.assertTrue(!Duskbinder.commandFang(a.world, boss, ally) && !Duskbinder.commandFang(a.world, boss, player),
                    "A friendly pillager and a player beyond range must both be refused");
            var feet = Vec3d.ofBottomCenter(a.base.east(3));
            long start = ctx.getTick();
            boolean[] seen = new boolean[3]; // grabbed, eye inside a block, vanilla suffocation
            boolean[] done = {false};
            ctx.runAtEveryTick(() -> {
                if (done[0]) return;
                try {
                    // Royal vexes have their own vanilla combat AI. Exercise the captain's
                    // natural ambush in isolation, leaving the server snake AI, player
                    // locomotion, damage handling and terrain collisions untouched.
                    for (var vex : a.world.getEntitiesByClass(net.minecraft.entity.mob.VexEntity.class,
                            boss.getBoundingBox().expand(35), v -> v.getOwner() == boss && !v.isAiDisabled()))
                        vex.setAiDisabled(true);
                    // Simulate the real player's connection ticking its body on the dedicated server.
                    player.playerTick();
                    int age = (int)(ctx.getTick() - start);
                    if (age <= 80) {
                        ctx.assertTrue(!DuskSerpentBurial.active(player) && player.getHealth() == player.getMaxHealth()
                                && ally.getHealth() == ally.getMaxHealth(), "Dormant snakes cannot bite distant players or allies");
                        if (age == 80) {
                            player.requestTeleport(feet.x, feet.y, feet.z);
                            player.setVelocity(Vec3d.ZERO);
                            player.setNoGravity(false);
                            player.setOnGround(true);
                            player.fallDistance = 0;
                        }
                        return;
                    }
                    ctx.assertTrue(player.isAlive(), "The player must survive the first ambush: health=" + player.getHealth()
                            + ", pos=" + player.getPos() + ", source=" + player.getRecentDamageSource() + ", entry=" + feet);
                    seen[0] |= DuskSerpentBurial.active(player);
                    seen[1] |= player.isInsideWall() && player.getEyeY() < feet.y;
                    var damage = player.getRecentDamageSource();
                    seen[2] |= damage != null && damage.isOf(DamageTypes.IN_WALL) && player.getHealth() < player.getMaxHealth();
                    if (seen[0] && !DuskSerpentBurial.active(player)) {
                        ctx.assertTrue(seen[1] && seen[2], "A real survival player must be pulled down far enough for vanilla in-wall damage");
                        ctx.assertTrue(!player.isInsideWall() && a.world.isSpaceEmpty(player) && player.getY() >= feet.y - .1,
                                "A living player must return to an unobstructed surface on release");
                        ctx.assertTrue(ally.getHealth() == ally.getMaxHealth() && !DuskSerpentBurial.active(ally),
                                "Allied pillagers remain unharmed throughout the ambush");
                        done[0] = true; a.close(); ctx.complete();
                    } else ctx.assertTrue(age < 350, "The captain did not ambush and release the nearby player: pos=" + player.getPos()
                            + ", allowed=" + RaidCaptains.canAttack(boss, player) + ", health=" + player.getHealth()
                            + ", grab=" + seen[0] + ", wall=" + seen[1] + ", suffocation=" + seen[2]);
                } catch (Throwable ex) { done[0] = true; a.close(); throw ex; }
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_dodge", tickLimit = 305)
    public void dodgingTheWarningAvoidsTheBiteAndTheBroodCanHuntAgain(TestContext ctx) {
        arena(ctx, a -> {
            a.floor(6);
            var boss = a.captain(a.base.west(3));
            var prey = a.mob(EntityType.VILLAGER, a.base.east(3));
            Duskbinder.breakWardTotem(a.world, boss);
            ctx.assertTrue(Duskbinder.commandFang(a.world, boss, prey), "A grounded villager must trigger a telegraphed attack");
            long start = ctx.getTick();
            boolean[] done = {false};
            ctx.runAtEveryTick(() -> {
                if (done[0]) return;
                try {
                    long age = ctx.getTick() - start;
                    if (age == 8) prey.setPosition(Vec3d.ofBottomCenter(a.base.east(3).south(3)));
                    if (age <= DuskSerpentFx.END) {
                        ctx.assertTrue(prey.getHealth() == prey.getMaxHealth() && !DuskSerpentBurial.active(prey),
                                "The first serpent must miss when its target steps away during the warning");
                    } else if (DuskSerpentBurial.active(prey)) {
                        var hit = prey.getRecentDamageSource();
                        ctx.assertTrue(hit != null && hit.isOf(DamageTypes.INDIRECT_MAGIC) && hit.getAttacker() == boss,
                                "A later ambush must reacquire the target at its new position and credit the caster");
                        done[0] = true; a.close(); ctx.complete();
                    } else ctx.assertTrue(age < 255, "After the missed strike the hunters must eventually attack again");
                } catch (Throwable ex) { done[0] = true; a.close(); throw ex; }
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_moving_bite", tickLimit = 135)
    public void movingWithinReachIsBittenAtTheNewPositionButTheOtherPreyEscapes(TestContext ctx) {
        arena(ctx, a -> {
            a.floor(7);
            var boss = a.captain(a.base.west(4));
            var caught = a.mob(EntityType.VILLAGER, a.base.north(3));
            var escaped = a.mob(EntityType.VILLAGER, a.base.south(3));
            var near = caught.getPos().add(1.0, 0, .45);
            var far = escaped.getPos().add(3.0, 0, .45);
            Duskbinder.breakWardTotem(a.world, boss);
            ctx.assertTrue(Duskbinder.commandFang(a.world, boss, caught) && Duskbinder.commandFang(a.world, boss, escaped),
                    "Two hunters must warn their targets independently");
            long start = ctx.getTick();
            boolean[] done = {false};
            ctx.runAtEveryTick(() -> {
                if (done[0]) return;
                try {
                    long age = ctx.getTick() - start;
                    if (age == DuskSerpentFx.BITE - 7) {
                        caught.setPosition(near);
                        escaped.setPosition(far);
                        // Probe the same impact routine the server uses before damage/burial move the body.
                        var box = caught.getBoundingBox();
                        var center = caught.getPos().add(0, Math.min(.55, caught.getHeight() * .28), 0);
                        for (var face : Direction.values()) {
                            var approach = Vec3d.of(face.getVector());
                            var contact = DuskSerpents.contactPoint(center.add(approach.multiply(5)), caught);
                            var offset = contact.subtract(center);
                            ctx.assertTrue(box.expand(.00001).contains(contact) && contact.y < near.y + caught.getHeight() / 2
                                    && offset.dotProduct(approach) > .04 && offset.crossProduct(approach).lengthSquared() < 1E-8,
                                    "The jaw must first meet the near side of the current calf hitbox from " + face);
                            if (face.getAxis().isHorizontal()) {
                                double half = (face.getAxis() == Direction.Axis.X ? box.getXLength() : box.getZLength()) / 2;
                                ctx.assertTrue(Math.abs(offset.dotProduct(approach) - half) < 1E-5,
                                        "A lateral bite must meet the surface of the moving calf");
                            }
                        }
                    }
                    ctx.assertTrue(!DuskSerpentBurial.active(escaped) && escaped.getHealth() == escaped.getMaxHealth(),
                            "A jaw must not follow the second target beyond its original strike radius");
                    if (DuskSerpentBurial.active(caught)) {
                        var hit = caught.getRecentDamageSource();
                        ctx.assertTrue(age >= DuskSerpentFx.BITE - 1 && age <= DuskSerpentFx.BITE + 4
                                && hit != null && hit.isOf(DamageTypes.INDIRECT_MAGIC) && hit.getAttacker() == boss,
                                "The first jaw must hit the moving target during its original snap");
                        ctx.assertTrue(Math.abs(near.x - caught.getX()) < .02 && Math.abs(near.z - caught.getZ()) < .02,
                                "The bite must seize the victim where it now stands, not where the warning was issued");
                        done[0] = true; a.close(); ctx.complete();
                    } else ctx.assertTrue(age < DuskSerpentFx.BITE + 5, "A nearby moving target must be caught by the first attack");
                } catch (Throwable ex) { done[0] = true; a.close(); throw ex; }
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "serpent_release", tickLimit = 175)
    public void losingTheCasterReleasesBuriedPrey(TestContext ctx) {
        arena(ctx, a -> {
            a.floor(5);
            var boss = a.captain(a.base.west(3));
            var villager = a.mob(EntityType.VILLAGER, a.base.east(2));
            Duskbinder.breakWardTotem(a.world, boss);
            ctx.assertTrue(DuskSerpentBurial.begin(a.world, boss, villager), "A hostile villager on deep stone can be caught");
            long start = ctx.getTick();
            boolean[] removed = {false}, done = {false};
            ctx.runAtEveryTick(() -> {
                if (done[0]) return;
                try {
                    long age = ctx.getTick() - start;
                    if (!removed[0] && villager.isInsideWall()) {
                        ctx.assertTrue(DuskSerpentBurial.active(villager), "Victim must really be underground when the caster is removed");
                        boss.discard(); removed[0] = true;
                    } else if (removed[0] && !DuskSerpentBurial.active(villager)) {
                        ctx.assertTrue(!villager.isInsideWall() && a.world.isSpaceEmpty(villager) && villager.getY() >= a.base.getY() - .1,
                                "Removing the captain must release the buried victim above the intact solid floor");
                        ctx.assertTrue(a.world.getBlockState(a.base.east(2).down()).isOf(Blocks.STONE),
                                "The ambush must not excavate the victim's floor");
                        done[0] = true; a.close(); ctx.complete();
                    } else ctx.assertTrue(age < 60, "A missing caster must not leave the victim buried");
                } catch (Throwable ex) { done[0] = true; a.close(); throw ex; }
            });
        });
    }

    private static void arena(TestContext ctx, Consumer<Arena> test) {
        arena(ctx, 70, test);
    }
    private static void arena(TestContext ctx, int relativeHeight, Consumer<Arena> test) {
        var world = ctx.getWorld();
        var base = ctx.getAbsolutePos(new BlockPos(2, relativeHeight, 2));
        ctx.createTimedTaskRunner().createAndAdd(() ->
                ctx.assertTrue(world.shouldTickEntity(base), "Waiting for the local test ticket"))
                .createAndAddReported(() -> {
                    var a = new Arena(world, base);
                    try { test.accept(a); } catch (Throwable ex) { a.close(); throw ex; }
                });
    }

    private static final class Arena {
        final ServerWorld world;
        final BlockPos base;
        final Map<BlockPos, BlockState> original = new HashMap<>();
        final List<Entity> entities = new ArrayList<>();
        final List<Runnable> onClose = new ArrayList<>();
        Arena(ServerWorld world, BlockPos base) { this.world = world; this.base = base; }
        void block(BlockPos pos, Block block) {
            original.putIfAbsent(pos.toImmutable(), world.getBlockState(pos));
            world.setBlockState(pos, block.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        void floor(int radius) {
            for (var p : BlockPos.iterate(base.add(-radius, -3, -radius), base.add(radius, 3, radius)))
                block(p, p.getY() < base.getY() ? Blocks.STONE : Blocks.AIR);
        }
        EvokerEntity captain(BlockPos pos) {
            var e = Duskbinder.create(world, Vec3d.ofBottomCenter(pos));
            if (e == null) throw new AssertionError("Could not place a Duskbinder at " + pos);
            e.setAiDisabled(true); e.setNoGravity(true); entities.add(e); return e;
        }
        <T extends MobEntity> T mob(EntityType<T> type, BlockPos pos) {
            var e = type.create(world);
            e.setPosition(Vec3d.ofBottomCenter(pos)); e.setAiDisabled(true); e.setNoGravity(true);
            if (!world.spawnEntity(e)) throw new AssertionError("Could not place the test creature");
            entities.add(e); return e;
        }
        ServerPlayerEntity player(BlockPos pos) {
            var p = new ServerPlayerEntity(world.getServer(), world, new GameProfile(UUID.randomUUID(), "FangPrey"));
            p.networkHandler = new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.SERVERBOUND), p);
            p.changeGameMode(GameMode.SURVIVAL); p.setNoGravity(true); p.setPosition(Vec3d.ofBottomCenter(pos));
            if (!world.spawnEntity(p)) throw new AssertionError("Could not place the test player");
            entities.add(p); return p;
        }
        void close() {
            onClose.forEach(Runnable::run);
            for (var e : entities) if (!e.isRemoved()) e.discard();
            original.forEach((p, state) -> world.setBlockState(p, state, Block.NOTIFY_LISTENERS));
        }
    }
}
