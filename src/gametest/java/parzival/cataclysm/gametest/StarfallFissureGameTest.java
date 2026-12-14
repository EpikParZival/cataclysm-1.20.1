package parzival.cataclysm.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry.PillagerPlusState;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures.Path;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures.Vent;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsState;

public final class StarfallFissureGameTest implements FabricGameTest {
    /** Use the ticking chunks above the template. Restore every block and entity created by the fixture. */
    private static final class Scene implements AutoCloseable {
        final ServerWorld world;
        final List<Entity> entities = new ArrayList<>();
        final List<ChunkPos> extraTickets = new ArrayList<>();
        final Map<BlockPos, BlockState> original = new LinkedHashMap<>();

        Scene(ServerWorld world) { this.world = world; }

        void block(BlockPos pos, BlockState state) {
            original.putIfAbsent(pos.toImmutable(), world.getBlockState(pos));
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
        }

        void floor(BlockPos feet, int minX, int maxX, int halfWidth) {
            for (int x = (feet.getX() + minX - 1) >> 4; x <= (feet.getX() + maxX + 1) >> 4; x++)
                for (int z = (feet.getZ() - halfWidth - 1) >> 4; z <= (feet.getZ() + halfWidth + 1) >> 4; z++) {
                    if (!world.getForcedChunks().contains(ChunkPos.toLong(x, z)) && world.setChunkForced(x, z, true))
                        extraTickets.add(new ChunkPos(x, z));
                    world.getChunk(x, z);
                }
            for (int x = minX; x <= maxX; x++) for (int z = -halfWidth; z <= halfWidth; z++)
                block(feet.add(x, -1, z), Blocks.STONE_BRICKS.getDefaultState());
        }

        <T extends MobEntity> T mob(EntityType<T> type, Vec3d pos) {
            T mob = type.create(world);
            mob.setPosition(pos);
            mob.setNoGravity(true);
            mob.setAiDisabled(true);
            mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(100);
            mob.setHealth(100);
            entities.add(mob);
            if (!world.spawnEntity(mob)) throw new IllegalStateException("Could not place fissure test mob " + type);
            return mob;
        }

        ServerPlayerEntity player(String name, Vec3d pos) {
            var player = SeekRaidGameTest.player(world, UUID.randomUUID(), name, BlockPos.ofFloored(pos));
            player.setPosition(pos);
            entities.add(player);
            if (!world.spawnEntity(player)) throw new IllegalStateException("Could not place fissure test player " + name);
            return player;
        }

        @Override public void close() {
            entities.forEach(Entity::discard);
            original.forEach((pos, state) -> world.setBlockState(pos, state, Block.NOTIFY_LISTENERS));
            for (ChunkPos chunk : extraTickets) world.setChunkForced(chunk.x, chunk.z, false);
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_fissure_damage")
    public void warningBeamLateEntrantsAndAllies(TestContext test) {
        ServerWorld world = test.getWorld();
        BlockPos feet = test.getAbsolutePos(new BlockPos(2, 60, 2));
        Vec3d vent = Vec3d.ofBottomCenter(feet).add(0, 0.025, 0);
        var manager = world.getServer().getOverworld().getPersistentStateManager();
        var roster = manager.getOrCreate(PillagerPlusState::fromNbt, PillagerPlusState::new, "cataclysm_pillager_plus");
        NbtCompound previousRoster = roster.writeNbt(new NbtCompound());
        // Old settlement bounds from another test can cover the same X/Z at every height.
        RtsState previousState = RtsState.get(world.getServer());
        RtsState isolated = new RtsState();
        int materials = isolated.materials = 243;
        manager.set("cataclysm_illager_rts", isolated);
        try (var scene = new Scene(world)) {
            scene.floor(feet, -3, 5, 2);
            IllusionerEntity caster = scene.mob(EntityType.ILLUSIONER, vent.add(-3, 0, 0));
            caster.addCommandTag(IllusionerCaptain.TAG);
            var first = scene.mob(EntityType.VILLAGER, vent);
            var late = scene.mob(EntityType.VILLAGER, vent.add(0, 0, 3));
            var after = scene.mob(EntityType.VILLAGER, vent.add(0, 0, -3));
            var high = scene.mob(EntityType.VILLAGER, vent.add(0, 9, 0));
            var ally = scene.mob(EntityType.PILLAGER, vent.add(0.1, 0, -0.1));
            var book = scene.player("FissureBook", vent.add(-0.15, 0, 0));
            var member = scene.player("FissureMember", vent.add(0.15, 0, 0));
            SeekRaidGameTest.equipBook(book);
            roster.setMembers(Set.of(member.getUuid()));
            float bookHp = book.getHealth(), memberHp = member.getHealth();

            Vec3d roofVent = vent.add(4, 0, 0);
            var covered = scene.mob(EntityType.VILLAGER, roofVent.add(0, 4, 0));
            var belowRoof = scene.mob(EntityType.VILLAGER, roofVent);
            var edge = scene.mob(EntityType.SILVERFISH, vent.add(1, 0, 0));
            double graze = StarfallFissures.VENT_RADIUS + edge.getWidth() * 0.5;
            edge.setPosition(vent.add(1, 0, graze - 0.035));
            var outside = scene.mob(EntityType.SILVERFISH, vent.add(1, 0, graze + 0.12));
            var junction = vent.add(2, 0, 0);
            double radiusSq = StarfallFissures.VENT_RADIUS * StarfallFissures.VENT_RADIUS;
            test.assertTrue(edge.getBoundingBox().squaredMagnitude(vent) > radiusSq
                    && edge.getBoundingBox().squaredMagnitude(junction) > radiusSq,
                    "The grazing silverfish must be clear of both sample points and touch only the connecting curtain");
            // Explicitly use a lower ceiling for the cover and above-beam controls in this fixture.
            var path = new Path(8, List.of(new Vent(vent, 7), new Vent(junction, 7), new Vent(roofVent, 7)));
            test.assertTrue(path.erupt() == path.warning() + 24 && path.ends() == path.erupt() + 20,
                    "The warning must last 24 ticks and the damaging beam must last 20 ticks");
            var attack = new StarfallFissures(List.of(path));
            for (int age = 0; age < path.erupt(); age++) attack.tick(caster, age);
            test.assertTrue(first.getHealth() == 100 && belowRoof.getHealth() == 100,
                    "The visible fissure warning must not deal damage");
            // Insert a solid roof after the warning to verify damage still checks real cover.
            BlockPos roof = feet.east(4).up(3);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                scene.block(roof.add(dx, 0, dz), Blocks.DEEPSLATE_TILES.getDefaultState());

            int middle = (path.erupt() + path.ends()) / 2;
            for (int age = path.erupt(); age < middle; age++) attack.tick(caster, age);
            float firstHit = first.getHealth();
            test.assertTrue(firstHit < 100 && belowRoof.getHealth() < 100 && late.getHealth() == 100,
                    "The beam must hit exposed creatures at the floor and spare those still outside");
            test.assertTrue(edge.getHealth() < 100 && outside.getHealth() == 100,
                    "The curtain must hit the edge of a hitbox between samples and spare a creature just beyond its width");
            var source = first.getRecentDamageSource();
            test.assertTrue(firstHit == 90 && source != null && source.getAttacker() == caster
                    && source.isOf(DamageTypes.INDIRECT_MAGIC),
                    "An unarmored target must take exactly 10 indirect magic damage from the captain");
            late.setPosition(vent);
            float lateHit = 100;
            for (int age = middle; age < path.ends(); age++) {
                // Do not let vanilla hurt cooldown conceal an erroneous repeat hit in overlapping vents.
                first.timeUntilRegen = late.timeUntilRegen = 0;
                attack.tick(caster, age);
                if (lateHit == 100 && late.getHealth() < 100) lateHit = late.getHealth();
                test.assertTrue(first.getHealth() == firstHit && late.getHealth() == lateHit,
                        "Each entity may take damage only once from this fissure");
            }
            test.assertTrue(lateHit < 100, "Walking into the beam after eruption must still deal damage");
            after.setPosition(vent);
            for (int age = path.ends(); age <= path.ends() + 3; age++) attack.tick(caster, age);
            test.assertTrue(after.getHealth() == 100, "An expired beam must no longer damage a new entrant");
            test.assertTrue(high.getHealth() == 100 && covered.getHealth() == 100,
                    "The beam must not reach above its height or through newly placed cover");
            test.assertTrue(ally.getHealth() == 100 && book.getHealth() == bookHp && member.getHealth() == memberHp,
                    "Allied Illagers, the book wearer and Pillager Plus must be safe while standing in a fissure");
            test.assertTrue(world.getBlockState(feet.down()).isOf(Blocks.STONE_BRICKS)
                    && world.getBlockState(roof).isOf(Blocks.DEEPSLATE_TILES)
                    && world.getBlockState(feet).isAir() && RtsState.get(world.getServer()).materials == materials,
                    "The fissure must preserve floor, ceiling, air and RTS materials");
        } finally {
            manager.set("cataclysm_illager_rts", previousState);
            manager.set("cataclysm_pillager_plus", PillagerPlusState.fromNbt(previousRoster));
        }
        test.complete();
    }

    private static void runBeam(StarfallFissures attack, IllusionerEntity caster, Path path) {
        for (int age = path.warning(); age < path.ends(); age++) attack.tick(caster, age);
    }

    /** The warning and curtain shown by the client must preserve the server's gaps. */
    private static void checkWireGeometry(TestContext test, Path path, Vec3d origin) {
        var buffer = PacketByteBufs.create();
        try {
            new StarfallFissures(List.of(path)).writeSnapshot(buffer, origin, true);
            List<Path> read = StarfallFissures.readSnapshot(buffer, origin);
            test.assertTrue(read != null && read.size() == 1, "The client must receive one complete fissure");
            var copy = read.get(0);
            test.assertTrue(copy.warning() == path.warning() && copy.vents().size() == path.vents().size(),
                    "The warning timing and all positions must survive the packet round trip");
            for (int i = 0; i < path.vents().size(); i++) {
                Vent a = path.vents().get(i), b = copy.vents().get(i);
                test.assertTrue(a.foot().squaredDistanceTo(b.foot()) < 1E-8 && Math.abs(a.height() - b.height()) < 1E-4,
                        "The client must see the same surface positions and ceiling heights as the server");
                if (i + 1 < path.vents().size()) test.assertTrue(path.connects(i) == copy.connects(i),
                        "The client must not draw a curtain across a server-side gap");
            }
        } finally {
            buffer.release();
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "starfall_fissure_terrain")
    public void edgeToEdgeCurtainResumesPastObstacles(TestContext test) {
        ServerWorld world = test.getWorld();
        BlockPos feet = test.getAbsolutePos(new BlockPos(1, 84, 1));
        Vec3d start = Vec3d.ofBottomCenter(feet);
        var manager = world.getServer().getOverworld().getPersistentStateManager();
        var previousState = RtsState.get(world.getServer());
        manager.set("cataclysm_illager_rts", new RtsState());
        try (var scene = new Scene(world)) {
            int radius = IllusionerCaptain.RADIUS;
            scene.floor(feet, -radius - 2, radius + 2, 6);
            for (int x = -radius - 1; x <= radius + 1; x++)
                for (int z = -2; z <= 2; z++) for (int y = 0; y <= 10; y++) {
                    BlockPos pos = feet.add(x, y, z);
                    if (!world.getBlockState(pos).isAir()) scene.block(pos, Blocks.AIR.getDefaultState());
                }
            var caster = scene.mob(EntityType.ILLUSIONER, start);
            caster.addCommandTag(IllusionerCaptain.TAG);
            Vec3d east = new Vec3d(1, 0, 0);
            long seed = 127L;
            var open = StarfallFissures.trace(caster, start, east, 0, seed);
            test.assertTrue(open != null && open.vents().size() > 2, "Open ground must yield a continuous diameter");
            var nodes = open.vents();
            test.assertTrue(nodes.stream().allMatch(v -> v.height() >= 8 && v.height() <= 10),
                    "Every open-sky section must rise between eight and ten blocks at full strength");
            Vent west = nodes.get(0), last = nodes.get(nodes.size()-1);
            test.assertTrue(west.foot().x <= start.x - radius + 1.25 && last.foot().x >= start.x + radius - 1.25
                    && last.foot().x - west.foot().x >= 2 * radius - 2.0,
                    "The crack must reach the two opposite edges of the 54-block domain");
            for (int i = 0; i + 1 < nodes.size(); i++)
                test.assertTrue(open.connects(i), "The warning cannot have unexplained gaps on an open flat floor");
            var left = scene.mob(EntityType.VILLAGER, west.foot());
            var middle = scene.mob(EntityType.VILLAGER, nodes.get(nodes.size()/2).foot());
            var right = scene.mob(EntityType.VILLAGER, last.foot());
            runBeam(new StarfallFissures(List.of(open)), caster, open);
            test.assertTrue(left.getHealth() < 100 && middle.getHealth() < 100 && right.getHealth() < 100,
                    "The same eruption must deal damage at both ends and the middle of the domain");

            // Use separate obstructions so skipping the floor gap cannot hide a beam that crosses the wall.
            for (int z = -6; z <= 6; z++) {
                for (int y = 0; y < 5; y++) scene.block(feet.add(5, y, z), Blocks.STONE_BRICKS.getDefaultState());
                // Terrain sampling can reacquire a floor ten blocks lower or a raised platform above it.
                // Clear that entire search column so this remains a real chasm in reused GameTest worlds.
                for (int x = 13; x <= 17; x++) for (int y = -12; y <= 11; y++) {
                    BlockPos pos = feet.add(x, y, z);
                    if (!world.getBlockState(pos).isAir()) scene.block(pos, Blocks.AIR.getDefaultState());
                }
                for (int x = -10; x <= -6; x++) scene.block(feet.add(x, 3, z), Blocks.DEEPSLATE_TILES.getDefaultState());
            }
            var clipped = StarfallFissures.trace(caster, start, east, 0, seed);
            test.assertTrue(clipped != null && !clipped.vents().isEmpty(), "A wall may interrupt only the obstructed section");
            boolean wallBreak = false, pitBreak = false;
            for (int i = 0; i + 1 < clipped.vents().size(); i++) {
                Vec3d a = clipped.vents().get(i).foot(), b = clipped.vents().get(i+1).foot();
                double min = Math.min(a.x, b.x), max = Math.max(a.x, b.x);
                if (min < start.x + 5 && max > start.x + 5) {
                    test.assertTrue(!clipped.connects(i), "The curtain must split at solid walls");
                    wallBreak = true;
                }
                if (min < start.x + 15 && max > start.x + 15) {
                    test.assertTrue(!clipped.connects(i), "A missing floor must split the visible and damaging curtain"
                            + " (offsets " + a.subtract(start) + " to " + b.subtract(start) + ")");
                    pitBreak = true;
                }
            }
            var afterWall = clipped.vents().stream().filter(v -> v.foot().x > start.x + 7
                    && v.foot().x < start.x + 11).findFirst();
            test.assertTrue(wallBreak && pitBreak && afterWall.isPresent(),
                    "Sampling must resume on the far side of the wall, before reaching the separate pit");
            var underRoof = clipped.vents().stream().filter(v -> {
                int dx = BlockPos.ofFloored(v.foot()).getX() - feet.getX();
                return dx >= -10 && dx <= -6;
            }).toList();
            test.assertTrue(!underRoof.isEmpty() && underRoof.stream().allMatch(v ->
                    v.height() > 0 && v.foot().y + v.height() <= feet.getY() + 3.05),
                    "Open space beneath a roof must retain beams clipped at the roof's underside");
            Vent far = clipped.vents().get(clipped.vents().size() - 1);
            test.assertTrue(far.foot().x >= start.x + radius - 1.25,
                    "Beyond the wall the warning and beam must continue to the domain edge");
            var resumed = scene.mob(EntityType.VILLAGER, far.foot());
            var behindWall = scene.mob(EntityType.VILLAGER, afterWall.orElseThrow().foot());
            var gap = scene.mob(EntityType.SILVERFISH, start.add(15, 0, 0));
            var roofTop = scene.mob(EntityType.VILLAGER, underRoof.get(underRoof.size()/2).foot().add(0, 4, 0));
            runBeam(new StarfallFissures(List.of(clipped)), caster, clipped);
            test.assertTrue(resumed.getHealth() < 100 && behindWall.getHealth() < 100
                    && gap.getHealth() == 100 && roofTop.getHealth() == 100,
                    "The far section must hit a creature while the missing floor and the roof protect the others");
            checkWireGeometry(test, clipped, start);
        } finally {
            manager.set("cataclysm_illager_rts", previousState);
        }
        test.complete();
    }
}
