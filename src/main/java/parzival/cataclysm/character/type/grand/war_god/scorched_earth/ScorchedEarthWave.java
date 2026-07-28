package parzival.cataclysm.character.type.grand.war_god.scorched_earth;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.world.explosion.ExplosionBehavior;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The expanding blast for {@link ScorchedEarth} — a downscaled nuke rather than a single
 * bang. The front sweeps out from {@value #START_RADIUS} to {@value #END_RADIUS} blocks over
 * {@value #DURATION_TICKS} ticks, wrecking each ring as it passes.
 *
 * <h2>The platform</h2>
 * <p>Everything within {@value #PLATFORM_RADIUS} blocks of the epicentre is left standing, so
 * Grand ends up on an island in the middle of a donut of ruin.</p>
 *
 * <p>Placing the explosions outside that radius is <b>not</b> enough — a power-6 blast still
 * reaches several blocks inward and would eat the floor out from under him. So every
 * explosion is given a {@link PlatformSparingBehavior}, which vetoes block destruction inside
 * the platform at the explosion's own level. That is the only way to get a hard edge;
 * anything else leaves the platform half-chewed depending on where the ring landed.</p>
 *
 * <h2>Cost control</h2>
 * <p>Two things would make this unshippable if done naively:</p>
 * <ul>
 *   <li><b>Explosion count.</b> One per tick for three seconds is 60 explosions. They fire
 *       every {@value #EXPLOSION_INTERVAL_TICKS} ticks instead, a handful per volley around
 *       the current ring.</li>
 *   <li><b>Scorch volume.</b> A 30-block sphere is over 226,000 blocks. The scorch pass walks
 *       the thin 2D annulus the front crossed this tick and uses the heightmap to touch only
 *       the surface column, so cost scales with circumference, not volume.</li>
 * </ul>
 */
public final class ScorchedEarthWave {

    /** Where the front starts. */
    private static final double START_RADIUS = 10.0D;

    /** Where it finishes. */
    private static final double END_RADIUS = 30.0D;

    /** Time for the front to travel. 60 ticks = 3 seconds. */
    private static final int DURATION_TICKS = 60;

    /** Untouched ground around the caster — just enough to stand on. */
    private static final double PLATFORM_RADIUS = 2.5D;

    /** Explosions fire in volleys rather than every tick — see the class javadoc. */
    private static final int EXPLOSION_INTERVAL_TICKS = 5;
    private static final int EXPLOSIONS_PER_VOLLEY = 3;

    /** Explosion power at the start of the sweep, tapering as the front weakens. */
    private static final float EXPLOSION_POWER_MAX = 6.0F;
    private static final float EXPLOSION_POWER_MIN = 2.5F;

    /** Damage at the front, applied to anything the ring sweeps over. */
    private static final float RING_DAMAGE = 28.0F;

    /** Blocks dug out of the column at the very centre, feathering to 0 at the rim. */
    private static final int CRATER_MAX_DEPTH = 5;

    /**
     * Headroom cleared above the floor, feathering to 0 at the rim. Mostly hits air on the
     * surface; underground it is what turns the blast into a chamber rather than a scrape.
     */
    private static final int CEILING_MAX_HEIGHT = 7;

    /** How far to hunt for the floor around the caster's own level. */
    private static final int FLOOR_SCAN_UP = 3;
    private static final int FLOOR_SCAN_DOWN = 12;

    /** Sentinel for "this column has no floor in range" — an open shaft or a void drop. */
    private static final int NO_FLOOR = Integer.MIN_VALUE;

    private static final float BLAST_RESISTANCE_LIMIT = 100.0F;

    /**
     * Near-total coverage. At 0.8 the survivors clumped into visible patches of untouched
     * ground; the crater should look scoured, not speckled.
     */
    private static final float SCORCH_CHANCE = 0.97F;
    private static final float FIRE_CHANCE = 0.08F;

    private static final List<Wave> WAVES = new ArrayList<>();

    private ScorchedEarthWave() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(ScorchedEarthWave::tick);
    }

    /** Kicks off a wave at the caster's feet. */
    public static void start(ServerWorld world, ServerPlayerEntity caster, Vec3d centre) {
        WAVES.add(new Wave(world.getRegistryKey().getValue(), caster.getUuid(), centre));

        world.playSound(null, BlockPos.ofFloored(centre), SoundEvents.ENTITY_GENERIC_EXPLODE,
                SoundCategory.PLAYERS, 6.0F, 0.4F);
        world.playSound(null, BlockPos.ofFloored(centre), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER,
                SoundCategory.PLAYERS, 5.0F, 0.5F);

        // Opening crater. Without this the inner disc is only repainted by the scorch pass,
        // never actually blown out, so the middle looks flat next to the cratered ring.
        world.createExplosion(caster, null, new PlatformSparingBehavior(centre),
                centre.x, centre.y, centre.z,
                EXPLOSION_POWER_MAX, true, World.ExplosionSourceType.MOB);
    }

    private static void tick(MinecraftServer server) {
        if (WAVES.isEmpty()) return;

        Iterator<Wave> iterator = WAVES.iterator();
        while (iterator.hasNext()) {
            Wave wave = iterator.next();
            ServerWorld world = worldFor(server, wave.worldId);
            if (world == null) {
                iterator.remove();
                continue;
            }

            wave.tick++;
            double progress = MathHelper.clamp(wave.tick / (double) DURATION_TICKS, 0.0D, 1.0D);

            // Fast off the mark then easing out, the way a real shock front decelerates.
            double eased = Math.pow(progress, 0.55D);
            double radius = START_RADIUS + (END_RADIUS - START_RADIUS) * eased;

            advance(world, wave, radius, progress);
            wave.lastRadius = radius;

            if (wave.tick >= DURATION_TICKS) iterator.remove();
        }
    }

    private static void advance(ServerWorld world, Wave wave, double radius, double progress) {
        Random random = world.getRandom();
        ServerPlayerEntity caster = world.getServer().getPlayerManager().getPlayer(wave.casterId);

        // Volley of real explosions around the current ring, for craters and knockback.
        if (wave.tick % EXPLOSION_INTERVAL_TICKS == 0) {
            float power = MathHelper.lerp((float) progress, EXPLOSION_POWER_MAX, EXPLOSION_POWER_MIN);
            ExplosionBehavior behavior = new PlatformSparingBehavior(wave.centre);

            for (int i = 0; i < EXPLOSIONS_PER_VOLLEY; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double x = wave.centre.x + Math.cos(angle) * radius;
                double z = wave.centre.z + Math.sin(angle) * radius;
                double y = surfaceY(world, x, z, wave.centre.y);

                world.createExplosion(caster, null, behavior, x, y, z,
                        power, true, World.ExplosionSourceType.MOB);
            }
        }

        damageRing(world, wave, caster, radius, progress);
        scorchAnnulus(world, wave, radius, random);
    }

    /** Anything the front sweeps over this tick takes a hit and gets thrown outward. */
    private static void damageRing(ServerWorld world, Wave wave, ServerPlayerEntity caster,
                                   double radius, double progress) {
        double inner = wave.lastRadius;
        if (radius <= inner) return;

        Box box = Box.of(wave.centre, radius * 2.0D, 24.0D, radius * 2.0D);
        List<Entity> nearby = world.getOtherEntities(caster, box, e -> e instanceof LivingEntity);

        for (Entity entity : nearby) {
            double dx = entity.getX() - wave.centre.x;
            double dz = entity.getZ() - wave.centre.z;
            double distance = Math.sqrt(dx * dx + dz * dz);

            // Only the band the front crossed this tick, so nothing is hit twice.
            if (distance < inner || distance > radius) continue;
            if (distance < PLATFORM_RADIUS) continue;

            float falloff = 1.0F - (float) progress * 0.6F;
            entity.damage(world.getDamageSources().explosion(caster, caster), RING_DAMAGE * falloff);
            entity.setOnFireFor(8);

            Vec3d push = new Vec3d(dx, 0.0D, dz);
            if (push.lengthSquared() < 1.0E-4D) push = new Vec3d(0.0D, 1.0D, 0.0D);
            push = push.normalize().multiply(1.6D * falloff);
            entity.addVelocity(push.x, 0.55D, push.z);
            entity.velocityModified = true;
        }
    }

    /**
     * Burns the surface of the ring the front just crossed.
     *
     * <p>Walks the 2D annulus and uses the heightmap for each column, so this costs
     * circumference rather than volume — a full-radius sphere pass would be a quarter of a
     * million block lookups.</p>
     */
    private static void scorchAnnulus(ServerWorld world, Wave wave, double radius, Random random) {
        double inner = Math.max(PLATFORM_RADIUS, wave.lastRadius);
        if (radius <= inner) return;

        int min = MathHelper.floor(-radius);
        int max = MathHelper.ceil(radius);
        BlockPos origin = BlockPos.ofFloored(wave.centre);

        for (int dx = min; dx <= max; dx++) {
            for (int dz = min; dz <= max; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance < inner || distance > radius) continue;
                if (distance < PLATFORM_RADIUS) continue;
                if (random.nextFloat() > SCORCH_CHANCE) continue;

                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;

                // Floor local to the caster, NOT the world surface. Using the heightmap here
                // meant a cast in a cave tore up the ground hundreds of blocks overhead and
                // left the cave itself untouched. Scanning down from his own feet works the
                // same on open ground and underground.
                int top = localFloorY(world, x, z, origin.getY());
                if (top == NO_FLOOR) continue;

                // Dig a bowl: deep at the middle, feathering to nothing at the rim, with a
                // little jitter so the lip isn't a machined edge.
                double falloff = 1.0D - MathHelper.clamp(distance / END_RADIUS, 0.0D, 1.0D);
                int depth = (int) (CRATER_MAX_DEPTH * falloff * (0.65D + random.nextDouble() * 0.35D));

                // Explosions alone cannot cover this. A volley of three has to span a
                // circumference reaching 188 blocks, which leaves obvious untouched arcs, and
                // scaling the count up far enough to close them would mean hundreds of
                // explosions. Carving the column directly is complete and far cheaper —
                // explosions are left to handle knockback and the visual pop.
                // `continue`, never `break`. Bailing out of the column the moment one block
                // resists left whole columns untouched — a surface of leaves, a log, or one
                // block of water was enough to abort the dig, and those cluster, so the
                // survivors formed arcs of standing land rather than scattered specks.
                for (int i = 0; i < depth; i++) {
                    BlockPos dig = new BlockPos(x, top - 1 - i, z);
                    if (!isDiggable(world, dig)) continue;
                    world.setBlockState(dig, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                }

                // Clear headroom above the floor too. On the surface this is mostly air and
                // costs nothing; underground it blows the ceiling out, so the blast hollows a
                // chamber instead of only scraping the cave floor.
                int headroom = (int) (CEILING_MAX_HEIGHT * falloff * (0.6D + random.nextDouble() * 0.4D));
                for (int i = 0; i < headroom; i++) {
                    BlockPos dig = new BlockPos(x, top + i, z);
                    if (!isDiggable(world, dig)) continue;
                    world.setBlockState(dig, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                }

                // Find the first solid block under the dig rather than assuming it sits
                // exactly at top-depth; overhangs and plants make that assumption wrong.
                BlockPos surface = firstSolidBelow(world, x, top - depth, z);
                if (surface == null || !isScorchable(world, surface)) continue;

                world.setBlockState(surface, scorchedState(distance, random), Block.NOTIFY_LISTENERS);

                BlockPos above = surface.up();
                if (random.nextFloat() < FIRE_CHANCE && world.getBlockState(above).isAir()) {
                    world.setBlockState(above, Blocks.FIRE.getDefaultState(), Block.NOTIFY_LISTENERS);
                }
            }
        }
    }

    /** Molten near the middle, charred at the edge. */
    private static BlockState scorchedState(double distance, Random random) {
        double t = MathHelper.clamp(distance / END_RADIUS, 0.0D, 1.0D);
        float roll = random.nextFloat();

        if (t < 0.28D) {
            if (roll < 0.40F) return Blocks.LAVA.getDefaultState();
            if (roll < 0.78F) return Blocks.MAGMA_BLOCK.getDefaultState();
            return Blocks.COAL_BLOCK.getDefaultState();
        }
        if (t < 0.60D) {
            if (roll < 0.38F) return Blocks.MAGMA_BLOCK.getDefaultState();
            if (roll < 0.62F) return Blocks.COAL_BLOCK.getDefaultState();
            return Blocks.BLACKSTONE.getDefaultState();
        }
        if (roll < 0.55F) return Blocks.BLACKSTONE.getDefaultState();
        if (roll < 0.82F) return Blocks.BASALT.getDefaultState();
        return Blocks.MAGMA_BLOCK.getDefaultState();
    }

    /**
     * Whether a block can be dug out. Looser than {@link #isScorchable} — fluids count,
     * because a pond surface should not shield the ground beneath it from the blast.
     */
    private static boolean isDiggable(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;
        return state.getBlock().getBlastResistance() <= BLAST_RESISTANCE_LIMIT;
    }

    /**
     * The floor beneath the blast for one column, found by scanning down from the caster's
     * own level rather than from the sky.
     *
     * <p>{@code Heightmap.MOTION_BLOCKING} answers "where is the world surface", which is the
     * wrong question underground — it would carve the terrain above a cave and leave the cave
     * intact. Scanning a band around the epicentre gives the floor he is actually standing on,
     * which is the same answer on open ground.</p>
     *
     * <p>Scans a little upward first so a blast set off waist-deep in a slope or against a
     * step still finds ground rather than reporting none.</p>
     */
    private static int localFloorY(ServerWorld world, int x, int z, int centreY) {
        int from = centreY + FLOOR_SCAN_UP;
        int to = Math.max(world.getBottomY() + 1, centreY - FLOOR_SCAN_DOWN);

        for (int y = from; y >= to; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (world.getBlockState(pos).isAir()) continue;
            if (!world.getFluidState(pos).isEmpty()) continue;
            return y + 1;   // the open block directly above the floor
        }
        return NO_FLOOR;
    }

    /** First solid, non-fluid block at or below {@code startY}, or null within 6 blocks. */
    private static BlockPos firstSolidBelow(ServerWorld world, int x, int startY, int z) {
        for (int y = startY; y > startY - 6; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = world.getBlockState(pos);
            if (!state.isAir() && world.getFluidState(pos).isEmpty()) return pos;
        }
        return null;
    }

    private static boolean isScorchable(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return false;
        if (!world.getFluidState(pos).isEmpty()) return false;
        return state.getBlock().getBlastResistance() <= BLAST_RESISTANCE_LIMIT;
    }

    /**
     * Where to place a ring explosion, level with the caster rather than with the sky.
     *
     * <p>This used the world heightmap, which put every explosion on the surface — so a cast
     * underground carved a chamber down in the cave while the explosions went off in daylight
     * far overhead. Falls back to the epicentre's own level when the column has no floor.</p>
     */
    private static double surfaceY(ServerWorld world, double x, double z, double fallback) {
        int floor = localFloorY(world, MathHelper.floor(x), MathHelper.floor(z),
                MathHelper.floor(fallback));
        return floor == NO_FLOOR ? fallback : floor;
    }

    private static ServerWorld worldFor(MinecraftServer server, Identifier worldId) {
        for (ServerWorld world : server.getWorlds()) {
            if (world.getRegistryKey().getValue().equals(worldId)) return world;
        }
        return null;
    }

    /**
     * Refuses to let an explosion break anything inside the platform.
     *
     * <p>Enforced at the explosion's own block-selection step rather than by keeping the
     * blasts far away, because even a distant power-6 explosion reaches inward far enough to
     * take the floor out from under Grand.</p>
     */
    private static final class PlatformSparingBehavior extends ExplosionBehavior {
        private final Vec3d centre;
        private final double platformRadiusSq;

        private PlatformSparingBehavior(Vec3d centre) {
            this.centre = centre;
            this.platformRadiusSq = PLATFORM_RADIUS * PLATFORM_RADIUS;
        }

        @Override
        public boolean canDestroyBlock(net.minecraft.world.explosion.Explosion explosion,
                                       net.minecraft.world.BlockView world,
                                       BlockPos pos, BlockState state, float power) {
            double dx = (pos.getX() + 0.5D) - centre.x;
            double dz = (pos.getZ() + 0.5D) - centre.z;
            if (dx * dx + dz * dz <= platformRadiusSq) return false;
            return super.canDestroyBlock(explosion, world, pos, state, power);
        }
    }

    /** One expanding front. Mutable: ticked in place. */
    private static final class Wave {
        private final Identifier worldId;
        private final UUID casterId;
        private final Vec3d centre;
        private int tick;
        // Starts at the platform edge, not at START_RADIUS. Seeding it with START_RADIUS
        // meant the first annulus processed was 10 -> 12, so the whole disc from the
        // platform out to 10 blocks was never touched and the hole read as 10 blocks wide
        // regardless of PLATFORM_RADIUS. Starting here makes the first tick fill the disc.
        private double lastRadius = PLATFORM_RADIUS;

        private Wave(Identifier worldId, UUID casterId, Vec3d centre) {
            this.worldId = worldId;
            this.casterId = casterId;
            this.centre = centre;
        }
    }
}
