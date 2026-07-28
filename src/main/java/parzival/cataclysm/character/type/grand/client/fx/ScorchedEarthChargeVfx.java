package parzival.cataclysm.character.type.grand.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCasterEntity;
import parzival.cataclysm.character.type.grand.war_god.scorched_earth.ScorchedEarth;
import parzival.cataclysm.client.fx.CataclysmParticleHooks;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.easing.Easing;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.data.spin.SpinParticleData;
import team.lodestar.lodestone.systems.particle.world.behaviors.components.ExtrudingSparkBehaviorComponent;
import team.lodestar.lodestone.systems.particle.world.options.LodestoneTerrainParticleOptions;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The charge-up and release for {@link ScorchedEarth}: fire dragged inward from every
 * direction, then flung back out with the ground it tore up.
 *
 * <h2>Why this reads cast state directly instead of using the cast event</h2>
 * <p>{@code CombatEvents.SPELL_CAST} only ever fires {@code RELEASE} on the server — logging
 * every event during a real cast produced {@code action=RELEASE} and nothing else, so there
 * is no per-tick progress to hang a charge effect on, and Lodestone's builders are
 * client-only regardless.</p>
 *
 * <p>Spell Engine mixes {@link SpellCasterEntity} into every player, so the client reads
 * {@code getSpellCastProcess()} straight off any player it can see — the caster and everyone
 * watching. No packet needed.</p>
 *
 * <h2>What Lodestone is doing here</h2>
 * <ul>
 *   <li>{@code EXTRUDING_SPARK_PARTICLE} with an {@link ExtrudingSparkBehaviorComponent}
 *       stretches each spark along its own velocity, so fast movement reads as a streak
 *       rather than a dot travelling quickly. This is what sells the intake speed.</li>
 *   <li>{@code TERRAIN_PARTICLE} via {@link LodestoneTerrainParticleOptions} renders with a
 *       real block texture, so debris is literally fragments of the ground being stood on —
 *       the actual block below the caster, mixed with the molten palette the blast leaves.</li>
 *   <li>{@code spawnLine} draws a continuous run of particles between two points, used for
 *       the shard lines converging on the chest and the radial cracks on release, instead of
 *       hand-placing points along a vector.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class ScorchedEarthChargeVfx {

    /** Radius the intake starts from at full charge. */
    private static final double MAX_INTAKE_RADIUS = 6.0D;

    /** Particles per tick at full charge, budgeted so a long cast can't melt the frame rate. */
    private static final int MAX_PER_TICK = 260;

    /** Fixed ray directions per caster, so the spikes hold still instead of crawling. */
    private static final int RAY_COUNT = 26;
    private static final int MAX_CACHE = 64;

    /** Charge must reach this before a vanished cast counts as a real release. */
    private static final float RELEASE_RATIO_THRESHOLD = 0.92F;

    private static final int BURST_DEBRIS = 320;
    private static final int BURST_CRACKS = 22;

    private static final Color EMBER = new Color(255, 140, 30);
    private static final Color DEEP = new Color(150, 25, 0);
    private static final Color ASH = new Color(40, 12, 6);
    private static final Color CORE = new Color(255, 245, 210);

    /**
     * TEMPORARY: set false to switch off the nuclear sequence — the expanding shock ring, the
     * dome, and the mushroom stem and cap.
     *
     * <p>Only that sequence. The charge-up and the release burst (debris, sparks, ground
     * cracks, smoke, flash) are untouched, so a cast still reads as an explosion.</p>
     *
     * <p>Flip back to true to restore it; nothing else needs changing. Gating the queue rather
     * than deleting the code keeps {@link #shockRing}, {@link #dome} and {@link #mushroom}
     * intact and compiling.</p>
     */
    private static final boolean NUCLEAR_SEQUENCE_ENABLED = false;

    /** Mirrors ScorchedEarthWave's sweep so the particles ride the real damage edge. */
    private static final double WAVE_START = 10.0D;
    private static final double WAVE_END = 30.0D;
    private static final int WAVE_TICKS = 60;

    /** The cloud outlives the shock front. */
    private static final int STEM_TICKS = 110;
    private static final double STEM_MAX_HEIGHT = 26.0D;
    private static final double CAP_MAX_RADIUS = 13.0D;

    private static final Map<UUID, Vec3d[]> RAY_CACHE = new HashMap<>();
    private static final Map<UUID, Float> LAST_RATIO = new HashMap<>();
    private static final List<Detonation> DETONATIONS = new ArrayList<>();

    /** One running nuclear sequence. Mutable: ticked in place. */
    private static final class Detonation {
        private final Vec3d centre;
        private final BlockState ground;
        private int tick;

        private Detonation(Vec3d centre, BlockState ground) {
            this.centre = centre;
            this.ground = ground;
        }
    }

    private ScorchedEarthChargeVfx() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(ScorchedEarthChargeVfx::tick);
    }

    private static void tick(MinecraftClient client) {
        if (client.world == null || client.isPaused()) {
            RAY_CACHE.clear();
            LAST_RATIO.clear();
            DETONATIONS.clear();
            return;
        }
        if (RAY_CACHE.size() > MAX_CACHE) RAY_CACHE.clear();
        if (LAST_RATIO.size() > MAX_CACHE) LAST_RATIO.clear();

        ClientWorld world = client.world;
        for (PlayerEntity player : world.getPlayers()) {
            UUID id = player.getUuid();
            float ratio = chargeRatio(player, world);

            if (ratio > 0.0F) {
                LAST_RATIO.put(id, ratio);
                emit(world, player, ratio);
                continue;
            }

            // The cast process vanishing is the client's only signal that the spell went
            // off — the server fires the blast and sends nothing back for VFX. Only burst
            // if the charge had filled, so a cancelled cast stays quiet.
            Float previous = LAST_RATIO.remove(id);
            if (previous != null && previous >= RELEASE_RATIO_THRESHOLD) {
                burst(world, player);
                if (NUCLEAR_SEQUENCE_ENABLED) {
                    DETONATIONS.add(new Detonation(
                            new Vec3d(player.getX(), player.getY(), player.getZ()), groundState(world, player)));
                }
            }
        }

        tickDetonations(world);
    }

    /**
     * Drives the nuclear sequence after a release — expanding shock ring, rising stem and
     * blooming cap, matched to the server wave's three-second sweep.
     *
     * <p>Client-timed off the same release the burst uses. The server sends nothing back, so
     * the two run on independent clocks that happen to share a duration; they stay in step
     * because both start from the same event.</p>
     */
    private static void tickDetonations(ClientWorld world) {
        if (DETONATIONS.isEmpty()) return;

        Iterator<Detonation> iterator = DETONATIONS.iterator();
        while (iterator.hasNext()) {
            Detonation blast = iterator.next();
            blast.tick++;
            float t = MathHelper.clamp(blast.tick / (float) WAVE_TICKS, 0.0F, 1.0F);

            // Same easing as the server's front, so particles sit on the real damage edge.
            double radius = WAVE_START + (WAVE_END - WAVE_START) * Math.pow(t, 0.55D);

            shockRing(world, blast, radius, t);
            dome(world, blast, radius, t);
            mushroom(world, blast, t);

            if (blast.tick >= STEM_TICKS) iterator.remove();
        }
    }

    /** The ground-hugging front, drawn on the same circle the server is wrecking. */
    private static void shockRing(ClientWorld world, Detonation blast, double radius, float t) {
        if (t >= 1.0F) return;

        int points = 64;
        for (int i = 0; i < points; i++) {
            double ang = (Math.PI * 2.0D / points) * i + world.random.nextDouble() * 0.12D;
            double x = blast.centre.x + Math.cos(ang) * radius;
            double z = blast.centre.z + Math.sin(ang) * radius;
            double y = blast.centre.y + 0.2D + world.random.nextDouble() * 1.2D;

            Vec3d out = new Vec3d(Math.cos(ang), 0.0D, Math.sin(ang));

            WorldParticleBuilder.create(LodestoneParticleRegistry.EXTRUDING_SPARK_PARTICLE,
                            new ExtrudingSparkBehaviorComponent(
                                    GenericParticleData.create(1.6F, 0.0F).setEasing(Easing.QUARTIC_OUT).build()))
                    .setScaleData(GenericParticleData.create(0.40F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                    .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.SINE_IN).build())
                    .setColorData(ColorParticleData.create(CORE, EMBER).setCoefficient(1.9F).setEasing(Easing.SINE_IN_OUT).build())
                    .setLifetime(12)
                    .addMotion(out.x * 0.55D, 0.06D, out.z * 0.55D)
                    .enableNoClip()
                    .spawn(world, x, y, z);

            // Dust wall dragged along behind the front.
            if (world.random.nextFloat() < 0.55F) {
                WorldParticleBuilder.create(
                                new LodestoneTerrainParticleOptions(LodestoneParticleRegistry.TERRAIN_PARTICLE, blast.ground))
                        .setScaleData(GenericParticleData.create(0.3F + world.random.nextFloat() * 0.4F, 0.0F).setEasing(Easing.QUARTIC_OUT).build())
                        .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setSpinData(SpinParticleData.create(0.2F, 1.0F).setEasing(Easing.SINE_IN_OUT).build())
                        .multiplyGravity(0.8F)
                        .setLifetime(30 + world.random.nextInt(25))
                        .addMotion(out.x * 0.35D, 0.28D, out.z * 0.35D)
                        .spawn(world, x, y, z);
            }
        }
    }

    /**
     * The blast dome — a hemisphere of smoke inflating over the ground, rather than a flat
     * ring of particles skidding outward.
     *
     * <p>Points are sampled on the upper half of a sphere (azimuth free, elevation 0..90°) at
     * the current front radius, each moving out along its own normal. The radius grows every
     * tick and each shell keeps travelling, so it reads as one inflating dome rather than a
     * stack of rings.</p>
     */
    private static void dome(ClientWorld world, Detonation blast, double radius, float t) {
        if (t >= 1.0F) return;

        int shells = 40;
        for (int i = 0; i < shells; i++) {
            double azimuth = world.random.nextDouble() * Math.PI * 2.0D;

            // sqrt biases samples toward the horizon, giving the dome a heavy skirt and a
            // thinner crown. Sampling elevation uniformly piles everything at the top and
            // reads as a ball rather than a blast front.
            double elevation = Math.asin(Math.sqrt(world.random.nextDouble())) * 0.85D;

            double horizontal = Math.cos(elevation);
            double nx = Math.cos(azimuth) * horizontal;
            double ny = Math.sin(elevation);
            double nz = Math.sin(azimuth) * horizontal;

            double r = radius * (0.9D + world.random.nextDouble() * 0.12D);
            double speed = 0.35D + world.random.nextDouble() * 0.3D;

            WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                    .setScaleData(GenericParticleData.create(1.6F, 3.4F).setEasing(Easing.SINE_IN_OUT).build())
                    .setTransparencyData(GenericParticleData.create(0.75F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                    .setColorData(ColorParticleData.create(ny < 0.35D ? EMBER : ASH, DEEP)
                            .setCoefficient(1.1F).setEasing(Easing.SINE_IN_OUT).build())
                    .setSpinData(SpinParticleData.create(0.05F, 0.6F).setEasing(Easing.SINE_IN_OUT).build())
                    .setLifetime(55 + world.random.nextInt(45))
                    .addMotion(nx * speed, ny * speed * 0.7D + 0.04D, nz * speed)
                    .enableNoClip()
                    .spawn(world,
                            blast.centre.x + nx * r,
                            blast.centre.y + ny * r * 0.75D,
                            blast.centre.z + nz * r);
        }
    }

    /** Stem climbing out of the epicentre, then the cap rolling over at the top. */
    private static void mushroom(ClientWorld world, Detonation blast, float t) {
        double stemHeight = STEM_MAX_HEIGHT * Math.min(1.0D, blast.tick / (double) STEM_TICKS * 1.4D);

        int stemCount = 22;
        for (int i = 0; i < stemCount; i++) {
            double h = world.random.nextDouble() * stemHeight;
            double taper = 1.0D - (h / Math.max(1.0D, STEM_MAX_HEIGHT)) * 0.45D;
            double rr = (1.2D + world.random.nextDouble() * 2.2D) * taper;
            double ang = world.random.nextDouble() * Math.PI * 2.0D;

            // Swirl: a tangential push around the column plus a height-dependent rise, so the
            // stem rotates and shears as it climbs. Without it every particle takes the same
            // straight vertical path and the column reads as a static decal.
            double swirl = 0.16D + world.random.nextDouble() * 0.14D;
            double tangentX = -Math.sin(ang) * swirl;
            double tangentZ = Math.cos(ang) * swirl;
            double rise = 0.30D + (1.0D - h / Math.max(1.0D, STEM_MAX_HEIGHT)) * 0.25D
                    + world.random.nextDouble() * 0.14D;

            WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                    .setScaleData(GenericParticleData.create(1.6F + world.random.nextFloat() * 0.9F,
                            3.6F + world.random.nextFloat() * 1.4F).setEasing(Easing.SINE_IN_OUT).build())
                    .setTransparencyData(GenericParticleData.create(0.85F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                    .setColorData(ColorParticleData.create(h < 5.0D ? EMBER : ASH, DEEP)
                            .setCoefficient(1.15F).setEasing(Easing.SINE_IN_OUT).build())
                    .setSpinData(SpinParticleData.create(0.10F + world.random.nextFloat() * 0.2F, 1.0F)
                            .setEasing(Easing.SINE_IN_OUT).build())
                    .setLifetime(70 + world.random.nextInt(60))
                    .addMotion(tangentX, rise, tangentZ)
                    .enableNoClip()
                    .spawn(world, blast.centre.x + Math.cos(ang) * rr, blast.centre.y + h,
                            blast.centre.z + Math.sin(ang) * rr);
        }

        // Cap — only once the stem is tall.
        if (stemHeight >= STEM_MAX_HEIGHT * 0.6D) {
            double capRadius = 3.0D + (blast.tick / (double) STEM_TICKS) * CAP_MAX_RADIUS;
            int capCount = 26;
            for (int i = 0; i < capCount; i++) {
                double ang = world.random.nextDouble() * Math.PI * 2.0D;
                double rr = capRadius * (0.55D + world.random.nextDouble() * 0.45D);
                double y = blast.centre.y + stemHeight + world.random.nextDouble() * 3.0D;

                WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                        .setScaleData(GenericParticleData.create(2.2F, 4.5F).setEasing(Easing.SINE_IN_OUT).build())
                        .setTransparencyData(GenericParticleData.create(0.8F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(ASH, DEEP).setCoefficient(1.0F).setEasing(Easing.SINE_IN_OUT).build())
                        .setSpinData(SpinParticleData.create(0.04F, 0.4F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(120 + world.random.nextInt(80))
                        // Inner cap still rising while the outer rim already falls. That
                        // opposition is what makes it roll over instead of spreading into a
                        // flat disc.
                        .addMotion(Math.cos(ang) * (0.22D + world.random.nextDouble() * 0.16D),
                                rr < capRadius * 0.55D ? 0.16D : -0.05D,
                                Math.sin(ang) * (0.22D + world.random.nextDouble() * 0.16D))
                        .multiplyGravity(0.5F)
                        .enableNoClip()
                        .spawn(world, blast.centre.x + Math.cos(ang) * rr, y,
                                blast.centre.z + Math.sin(ang) * rr);
            }
        }
    }

    /** 0 when this player isn't charging Scorched Earth, else 0..1 through the cast. */
    private static float chargeRatio(PlayerEntity player, ClientWorld world) {
        if (!(player instanceof SpellCasterEntity caster)) return 0.0F;

        SpellCast.Process process = caster.getSpellCastProcess();
        if (process == null) return 0.0F;
        if (!ScorchedEarth.SPELL_ID.equals(process.id())) return 0.0F;

        SpellCast.Progress progress = process.progress(world.getTime());
        if (progress == null) return 0.0F;
        return MathHelper.clamp(progress.ratio(), 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------
    // CHARGE
    // ------------------------------------------------------------------

    private static void emit(ClientWorld world, PlayerEntity player, float ratio) {
        // Eased so it stays sparse early and piles up at the end, rather than sitting at a
        // constant density for five seconds.
        float ease = ratio * ratio;

        double cx = player.getX();
        double cy = player.getY() + player.getHeight() * 0.55D;
        double cz = player.getZ();
        Vec3d centre = new Vec3d(cx, cy, cz);

        double radius = MAX_INTAKE_RADIUS * (1.0D - 0.45D * ease);
        double pullSpeed = 0.18D + 1.05D * ease;
        int budget = Math.max(6, (int) (MAX_PER_TICK * (0.18F + 0.82F * ease)));
        int used = 0;

        CataclysmParticleHooks.pushForceLongDistance();
        try {
            // 1) Intake streaks from the whole sphere. Extruding sparks stretch along their
            //    velocity, so the faster they travel the longer they read.
            int intake = (int) (budget * 0.55F);
            for (int i = 0; i < intake && used < budget; i++, used++) {
                Vec3d dir = randomUnit(world);
                double dist = radius * (0.55D + world.random.nextDouble() * 0.45D);
                Vec3d spawn = centre.add(dir.multiply(dist));
                Vec3d motion = centre.subtract(spawn).normalize()
                        .multiply(pullSpeed * (0.7D + world.random.nextDouble() * 0.6D));

                float streak = 0.35F + ease * 1.1F;

                WorldParticleBuilder.create(LodestoneParticleRegistry.EXTRUDING_SPARK_PARTICLE,
                                new ExtrudingSparkBehaviorComponent(
                                        GenericParticleData.create(streak, 0.0F).setEasing(Easing.QUARTIC_IN).build()))
                        .setScaleData(GenericParticleData.create(0.16F + ease * 0.16F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(EMBER, DEEP).setCoefficient(1.4F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(9 + world.random.nextInt(7))
                        .addMotion(motion.x, motion.y, motion.z)
                        .enableNoClip()
                        .spawn(world, spawn.x, spawn.y, spawn.z);
            }

            // 2) Shard lines drawn as continuous runs from each ray tip into the chest,
            //    rather than scattered points that only imply a line.
            Vec3d[] rays = RAY_CACHE.computeIfAbsent(player.getUuid(), ScorchedEarthChargeVfx::generateRays);
            int lines = 1 + (int) (ease * 3.0F);
            for (int i = 0; i < lines; i++) {
                Vec3d dir = rays[world.random.nextInt(rays.length)];
                Vec3d tip = centre.add(dir.multiply(radius * (0.6D + world.random.nextDouble() * 0.4D)));

                WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.07F + ease * 0.11F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.85F + ease * 0.15F, 0.0F).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(CORE, EMBER).setCoefficient(1.6F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(7 + (int) (ease * 6))
                        .addMotion(dir.x * -pullSpeed * 0.5D, dir.y * -pullSpeed * 0.5D, dir.z * -pullSpeed * 0.5D)
                        .enableNoClip()
                        .spawnLine(world, tip, centre);
                used += 6;
            }

            // 3) Ground being torn up and drawn in — real block fragments of whatever he is
            //    standing on, so the charge looks like it is eating the terrain.
            if (ease > 0.25F) {
                BlockState ground = groundState(world, player);
                int lifted = 2 + (int) (ease * 5.0F);
                for (int i = 0; i < lifted && used < budget; i++, used++) {
                    double ang = world.random.nextDouble() * Math.PI * 2.0D;
                    double rr = 1.5D + world.random.nextDouble() * (radius * 0.55D);
                    double sx = cx + Math.cos(ang) * rr;
                    double sz = cz + Math.sin(ang) * rr;
                    double sy = player.getY() + 0.15D;

                    Vec3d motion = centre.subtract(new Vec3d(sx, sy, sz)).normalize()
                            .multiply(pullSpeed * 0.55D);

                    WorldParticleBuilder.create(
                                    new LodestoneTerrainParticleOptions(LodestoneParticleRegistry.TERRAIN_PARTICLE, ground))
                            .setScaleData(GenericParticleData.create(0.12F + world.random.nextFloat() * 0.14F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                            .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.SINE_IN).build())
                            .setSpinData(SpinParticleData.create(0.2F, 1.1F).setEasing(Easing.SINE_IN_OUT).build())
                            .multiplyGravity(0.25F)
                            .setLifetime(14 + world.random.nextInt(10))
                            .addMotion(motion.x, motion.y + 0.12D, motion.z)
                            .enableNoClip()
                            .spawn(world, sx, sy, sz);
                }
            }

            // 4) The core, swelling as it fills.
            WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(0.12F + ease * 0.75F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                    .setTransparencyData(GenericParticleData.create(0.8F + ease * 0.2F, 0.0F).setEasing(Easing.SINE_IN).build())
                    .setColorData(ColorParticleData.create(CORE, EMBER).setCoefficient(1.9F).setEasing(Easing.SINE_IN_OUT).build())
                    .setSpinData(SpinParticleData.create(0.2F, 1.1F).setEasing(Easing.SINE_IN_OUT).build())
                    .setLifetime(6 + (int) (ease * 10))
                    .enableNoClip()
                    .spawn(world, cx, cy, cz);

            // 5) Ash rolling off the ground once it's really cooking.
            if (ease > 0.45F && world.random.nextFloat() < 0.5F) {
                double ang = world.random.nextDouble() * Math.PI * 2.0D;
                double rr = 1.0D + world.random.nextDouble() * 2.0D;
                WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.5F, 0.9F).setEasing(Easing.SINE_IN_OUT).build())
                        .setTransparencyData(GenericParticleData.create(0.7F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(ASH, DEEP).setCoefficient(1.0F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(40)
                        .addMotion(0.0D, 0.012D, 0.0D)
                        .enableNoClip()
                        .spawn(world, cx + Math.cos(ang) * rr, player.getY() + 0.1D, cz + Math.sin(ang) * rr);
            }
        } finally {
            CataclysmParticleHooks.popForceLongDistance();
        }
    }

    // ------------------------------------------------------------------
    // RELEASE
    // ------------------------------------------------------------------

    private static void burst(ClientWorld world, PlayerEntity player) {
        double cx = player.getX();
        double cy = player.getY() + player.getHeight() * 0.55D;
        double cz = player.getZ();
        Vec3d centre = new Vec3d(cx, cy, cz);

        BlockState ground = groundState(world, player);
        BlockState[] molten = { Blocks.MAGMA_BLOCK.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(),
                Blocks.BASALT.getDefaultState(), ground };

        CataclysmParticleHooks.pushForceLongDistance();
        try {
            // Real block debris on ballistic arcs — gravity is what separates thrown rubble
            // from more sparks. Mixed molten palette plus the actual ground he was stood on.
            for (int i = 0; i < BURST_DEBRIS; i++) {
                Vec3d dir = randomUnit(world);
                Vec3d motion = dir.multiply(0.45D + world.random.nextDouble() * 1.0D);
                BlockState state = molten[world.random.nextInt(molten.length)];

                WorldParticleBuilder.create(
                                new LodestoneTerrainParticleOptions(LodestoneParticleRegistry.TERRAIN_PARTICLE, state))
                        .setScaleData(GenericParticleData.create(0.16F + world.random.nextFloat() * 0.28F, 0.05F).setEasing(Easing.QUARTIC_OUT).build())
                        .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setSpinData(SpinParticleData.create(0.35F, 1.6F).setEasing(Easing.SINE_IN_OUT).build())
                        .multiplyGravity(1.7F)
                        .setLifetime(35 + world.random.nextInt(40))
                        .addMotion(motion.x, motion.y + 0.22D, motion.z)
                        .spawn(world, cx, cy, cz);
            }

            // Shockwave streaks — extruding sparks stretched hard by their own speed.
            for (int i = 0; i < BURST_DEBRIS; i++) {
                Vec3d dir = randomUnit(world);
                Vec3d motion = dir.multiply(1.1D + world.random.nextDouble() * 1.6D);

                WorldParticleBuilder.create(LodestoneParticleRegistry.EXTRUDING_SPARK_PARTICLE,
                                new ExtrudingSparkBehaviorComponent(
                                        GenericParticleData.create(2.4F, 0.0F).setEasing(Easing.QUARTIC_OUT).build()))
                        .setScaleData(GenericParticleData.create(0.26F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(CORE, EMBER).setCoefficient(2.0F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(10 + world.random.nextInt(12))
                        .addMotion(motion.x, motion.y, motion.z)
                        .enableNoClip()
                        .spawn(world, cx, cy, cz);
            }

            // Radial ground cracks, drawn as lines out along the floor.
            for (int i = 0; i < BURST_CRACKS; i++) {
                double ang = (Math.PI * 2.0D / BURST_CRACKS) * i + world.random.nextDouble() * 0.25D;
                double len = 6.0D + world.random.nextDouble() * 6.0D;
                Vec3d start = new Vec3d(cx, player.getY() + 0.15D, cz);
                Vec3d end = start.add(Math.cos(ang) * len, 0.0D, Math.sin(ang) * len);

                WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.48F, 0.0F).setEasing(Easing.QUARTIC_OUT).build())
                        .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(EMBER, DEEP).setCoefficient(1.5F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(22 + world.random.nextInt(16))
                        .addMotion(0.0D, 0.03D, 0.0D)
                        .enableNoClip()
                        .spawnLine(world, start, end);
            }

            // Rolling smoke wall along the ground.
            for (int i = 0; i < 110; i++) {
                double ang = world.random.nextDouble() * Math.PI * 2.0D;
                double speed = 0.3D + world.random.nextDouble() * 0.55D;

                WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                        .setScaleData(GenericParticleData.create(1.0F, 2.6F).setEasing(Easing.SINE_IN_OUT).build())
                        .setTransparencyData(GenericParticleData.create(0.8F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(ASH, DEEP).setCoefficient(1.0F).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(80 + world.random.nextInt(60))
                        .addMotion(Math.cos(ang) * speed, 0.05D, Math.sin(ang) * speed)
                        .enableNoClip()
                        .spawn(world, cx, player.getY() + 0.2D, cz);
            }

            // One white flash at the centre.
            WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                    .setScaleData(GenericParticleData.create(3.4F, 0.0F).setEasing(Easing.QUARTIC_IN).build())
                    .setTransparencyData(GenericParticleData.create(1.0F, 0.0F).setEasing(Easing.SINE_IN).build())
                    .setColorData(ColorParticleData.create(CORE, EMBER).setCoefficient(2.1F).setEasing(Easing.SINE_IN_OUT).build())
                    .setLifetime(10)
                    .enableNoClip()
                    .spawn(world, centre.x, centre.y, centre.z);
        } finally {
            CataclysmParticleHooks.popForceLongDistance();
        }
    }

    /** Whatever he's standing on, so debris matches the terrain. Falls back to magma. */
    private static BlockState groundState(ClientWorld world, PlayerEntity player) {
        BlockPos below = player.getBlockPos().down();
        BlockState state = world.getBlockState(below);
        return state.isAir() ? Blocks.MAGMA_BLOCK.getDefaultState() : state;
    }

    /** Evenly-ish scattered directions over the whole sphere, seeded per player. */
    private static Vec3d[] generateRays(UUID id) {
        Random random = new Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        Vec3d[] out = new Vec3d[RAY_COUNT];
        for (int i = 0; i < RAY_COUNT; i++) {
            double theta = random.nextDouble() * Math.PI * 2.0D;
            double u = random.nextDouble() * 2.0D - 1.0D;
            double sin = Math.sqrt(1.0D - u * u);
            out[i] = new Vec3d(Math.cos(theta) * sin, u, Math.sin(theta) * sin).normalize();
        }
        return out;
    }

    private static Vec3d randomUnit(ClientWorld world) {
        double theta = world.random.nextDouble() * Math.PI * 2.0D;
        double u = world.random.nextDouble() * 2.0D - 1.0D;
        double sin = Math.sqrt(1.0D - u * u);
        return new Vec3d(Math.cos(theta) * sin, u, Math.sin(theta) * sin);
    }
}
