package parzival.cataclysm.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.entity.cataclysmentity.CataclysmEntity;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.easing.Easing;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.data.spin.SpinParticleData;

import java.awt.Color;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public final class CataclysmChargeVfx {

    private CataclysmChargeVfx() {}

    // ----------------------------
    // TUNING
    // ----------------------------
    private static final int RAY_DIR_COUNT = 32;
    private static final int MAX_CACHE = 512;

    private static final int LAST_SECOND_TICKS = 20;

    // “cinema” cap
    private static final int MAX_PARTICLES_PER_TICK = 140;

    // Lingering fog
    private static final int FOG_SPAWN_TICKS = 3;
    private static final int FOG_LIFETIME = 220;

    // ----------------------------
    // CRYSTAL LIFT + TETHER + PULLDOWN + FLASH
    // ----------------------------
    private static final int PULLDOWN_TICKS = 12;
    private static final double MAX_RISE_BLOCKS = 7.25;

    // thicker tether
    private static final int TETHER_MIN = 12;
    private static final int TETHER_MAX = 46;
    private static final int PULLDOWN_TRAIL = 10;

    private static final Map<UUID, RayDir[]> RAY_CACHE = new HashMap<>();
    private static final Map<UUID, Double> LAST_CRYSTAL_Y = new HashMap<>();
    private static final Map<UUID, Integer> LAST_FUSE = new HashMap<>();
    private static final Set<UUID> FLASHED = new HashSet<>();
    private static final Set<UUID> BURSTED = new HashSet<>();

    public static void tick(CataclysmEntity e) {
        if (!(e.getWorld() instanceof ClientWorld world)) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.isPaused()) return;

        if (RAY_CACHE.size() > MAX_CACHE) RAY_CACHE.clear();
        if (LAST_CRYSTAL_Y.size() > MAX_CACHE) LAST_CRYSTAL_Y.clear();
        if (LAST_FUSE.size() > MAX_CACHE) LAST_FUSE.clear();
        if (FLASHED.size() > MAX_CACHE) FLASHED.clear();
        if (BURSTED.size() > MAX_CACHE) BURSTED.clear();

        int totalTicks = Math.max(1, e.getChargeTicks());
        int remainingTicks = Math.max(0, e.getFuse());

        float progress = MathHelper.clamp(e.getChargeProgress(0.0f), 0.0f, 1.0f);
        if (progress <= 0.001f) {
            UUID id = e.getUuid();
            LAST_CRYSTAL_Y.remove(id);
            LAST_FUSE.remove(id);
            FLASHED.remove(id);
            BURSTED.remove(id);
            return;
        }

        CataclysmParticleHooks.pushForceLongDistance();
        try {

            float ease = (float) Math.pow(progress, 1.65);

            int suckWindow = Math.min(LAST_SECOND_TICKS, totalTicks);
            float suckT = 0.0f;
            if (remainingTicks <= suckWindow) {
                float t = 1.0f - (remainingTicks / (float) suckWindow);
                suckT = MathHelper.clamp(t, 0.0f, 1.0f);
            }
            float suckEase = (float) Math.pow(suckT, 2.35);

            final double cx = e.getX();
            final double cy = e.getY() + 0.55;
            final double cz = e.getZ();

            int power = Math.max(1, e.getPower());
            float maxR = power;

            float chargeR = maxR * progress;
            if (suckT > 0.0f) {
                chargeR = maxR * (1.0f - suckEase);
            }
            chargeR = MathHelper.clamp(chargeR, 0.05f, maxR);

            float yawRad = getBlockYawRad(e);

            Color cA = new Color(110, 0, 170);
            Color cB = new Color(55, 0, 95);
            Color cR = new Color(120, 0, 30);
            Color cW = new Color(255, 235, 255);

            int budget = (int) (22 + power * 6 + ease * 44);
            if (suckT > 0) budget += (int) (40 * suckEase);
            budget = MathHelper.clamp(budget, 22, MAX_PARTICLES_PER_TICK);

            float t = (float) (world.getTime() + mc.getTickDelta());
            float spin = t * (0.18f + ease * 1.05f);

            RayDir[] dirs = RAY_CACHE.computeIfAbsent(e.getUuid(), uuid -> RayDir.generate(uuid, RAY_DIR_COUNT));

            float rayLen = chargeR * (0.65f + ease * 0.55f);
            float rayThickness = 0.06f + ease * 0.18f;

            float outSpeed = 0.010f + ease * 0.06f;
            float inSpeed  = 0.040f + suckEase * 0.38f;

            int used = 0;

            // ----------------------------
            // CRYSTAL LIFT POSITION (synced with renderer: slower rise)
            // ----------------------------
            int pullWindow = Math.min(PULLDOWN_TICKS, Math.max(6, totalTicks / 6));
            float pullT = 0.0f;
            if (remainingTicks <= pullWindow) {
                pullT = 1.0f - (remainingTicks / (float) pullWindow);
                pullT = MathHelper.clamp(pullT, 0.0f, 1.0f);
            }

            float riseUp = (float) Math.pow(progress, 1.35f);
            float riseFactor = riseUp * (1.0f - easeInCubic(pullT));
            double crystalY = cy + (riseFactor * MAX_RISE_BLOCKS);

            UUID id = e.getUuid();
            double lastY = LAST_CRYSTAL_Y.getOrDefault(id, crystalY);
            boolean descending = crystalY < (lastY - 0.01);

            // ----------------------------
            // THICKER RED TETHER (block -> crystal)
            // ----------------------------
            if (riseFactor > 0.02f) {
                int tetherCount = (int) MathHelper.clamp(
                        TETHER_MIN + riseFactor * (TETHER_MAX - TETHER_MIN),
                        TETHER_MIN, TETHER_MAX
                );

                Vec3d start = new Vec3d(cx, e.getY() + 0.18, cz);
                Vec3d end = new Vec3d(cx, crystalY, cz);

                for (int i = 0; i < tetherCount && used < budget; i++) {
                    double ttL = (tetherCount == 1) ? 0.5 : (i / (double) (tetherCount - 1));
                    Vec3d p = start.lerp(end, ttL);

                    // slightly less jitter so it reads "thick cable" instead of "noodle"
                    double jx = (world.random.nextDouble() - 0.5) * 0.06;
                    double jy = (world.random.nextDouble() - 0.5) * 0.06;
                    double jz = (world.random.nextDouble() - 0.5) * 0.06;

                    Vec3d toEnd = end.subtract(p);
                    Vec3d pull = toEnd.lengthSquared() < 1e-6 ? Vec3d.ZERO : toEnd.normalize().multiply(0.010 + (pullT * 0.040));

                    // bigger particles = thicker tether
                    float sc = 0.085f + (riseFactor * 0.12f);
                    float alpha = 0.62f + (riseFactor * 0.30f) + (pullT * 0.20f);

                    // Core red strand (sparkle)
                    WorldParticleBuilder.create(LodestoneParticleRegistry.SPARKLE_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setTransparencyData(GenericParticleData.create(alpha, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setColorData(ColorParticleData.create(cR, cB).setCoefficient(1.35f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(12 + (int)(riseFactor * 12))
                            .addMotion(pull.x, pull.y, pull.z)
                            .enableNoClip()
                            .spawn(world, p.x + jx, p.y + jy, p.z + jz);

                    used++;

                    // Soft outer glow (wisp) — makes it read thicker
                    if (used < budget) {
                        WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                                .setScaleData(GenericParticleData.create(sc * 1.35f, 0.0f).setEasing(Easing.SINE_IN).build())
                                .setTransparencyData(GenericParticleData.create(alpha * 0.45f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                                .setColorData(ColorParticleData.create(cR, cA).setCoefficient(1.15f).setEasing(Easing.SINE_IN_OUT).build())
                                .setLifetime(14 + (int)(riseFactor * 10))
                                .addMotion(pull.x * 0.6, pull.y * 0.6, pull.z * 0.6)
                                .enableNoClip()
                                .spawn(world, p.x + jx, p.y + jy, p.z + jz);
                        used++;
                    }
                }
            }

            // ----------------------------
            // PULLDOWN TRAIL when it gets yanked back in
            // ----------------------------
            if (pullT > 0.05f && descending) {
                int trail = Math.min(PULLDOWN_TRAIL, Math.max(4, (int)(pullT * PULLDOWN_TRAIL)));

                for (int i = 0; i < trail && used < budget; i++) {
                    double ox = (world.random.nextDouble() - 0.5) * 0.18;
                    double oy = world.random.nextDouble() * 0.35;
                    double oz = (world.random.nextDouble() - 0.5) * 0.18;

                    float sc = 0.10f + pullT * 0.18f;
                    float alpha = 0.70f + pullT * 0.20f;

                    double my = 0.020 + pullT * 0.045;

                    WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setTransparencyData(GenericParticleData.create(alpha, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setColorData(ColorParticleData.create(cA, cB).setCoefficient(1.35f).setEasing(Easing.SINE_IN_OUT).build())
                            .setSpinData(SpinParticleData.create(0.10f, 0.85f).setSpinOffset(spin).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(16 + (int)(pullT * 18))
                            .addMotion(0.0, my, 0.0)
                            .enableNoClip()
                            .spawn(world, cx + ox, crystalY + oy, cz + oz);

                    used++;
                }
            }

            // ----------------------------
            // BIG FLASH at explosion moment (spawn once)
            // ----------------------------
            int lastFuse = LAST_FUSE.getOrDefault(id, remainingTicks + 999);
            if (remainingTicks <= 1 && lastFuse > 1 && !FLASHED.contains(id)) {
                FLASHED.add(id);

                WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                        .setScaleData(GenericParticleData.create(2.8f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(1.0f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(cW, cA).setCoefficient(2.0f).setEasing(Easing.SINE_IN_OUT).build())
                        .setSpinData(SpinParticleData.create(0.35f, 1.25f).setSpinOffset(spin).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(12)
                        .enableNoClip()
                        .spawn(world, cx, cy, cz);

                int burst = 70;
                for (int i = 0; i < burst; i++) {
                    Vec3d dir = randomUnit(world).multiply(0.10 + world.random.nextDouble() * 0.22);
                    float sc = 0.10f + world.random.nextFloat() * 0.22f;

                    WorldParticleBuilder.create(LodestoneParticleRegistry.SPARKLE_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setColorData(ColorParticleData.create(cW, cR).setCoefficient(1.8f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(14 + world.random.nextInt(8))
                            .addMotion(dir.x, dir.y, dir.z)
                            .enableNoClip()
                            .spawn(world, cx, cy, cz);
                }
            }

            // -----------------------------------
            // 0) CORE STAR
            // -----------------------------------
            {
                float starScale = 0.18f + ease * (0.35f + power * 0.03f);
                if (suckT > 0.0f) starScale *= (1.0f + 0.65f * suckEase);

                WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                        .setScaleData(GenericParticleData.create(starScale, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.75f + ease * 0.22f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(cW, cA).setCoefficient(1.7f).setEasing(Easing.SINE_IN_OUT).build())
                        .setSpinData(SpinParticleData.create(0.25f, 0.95f).setSpinOffset(spin).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(16 + (int) (ease * 18))
                        .enableNoClip()
                        .spawn(world, cx, cy, cz);

                used++;
            }

            // -------------------------------------------------------
            // 1) EDGE RING
            // -------------------------------------------------------
            int edgeRingCount = Math.min(44, 12 + (int) (ease * 32));
            for (int i = 0; i < edgeRingCount && used < budget; i++) {
                float a = yawRad + spin + (float) (i * (Math.PI * 2.0) / Math.max(1, edgeRingCount));
                double x = cx + Math.cos(a) * chargeR;
                double z = cz + Math.sin(a) * chargeR;
                double y = cy + (Math.sin(a * 2.0) * 0.18) + (ease * 0.08);

                Vec3d toCenter = new Vec3d(cx - x, 0.0, cz - z);
                Vec3d inward = toCenter.lengthSquared() < 1e-8 ? Vec3d.ZERO : toCenter.normalize().multiply(inSpeed);
                Vec3d outward = new Vec3d(Math.cos(a), 0.0, Math.sin(a)).multiply(outSpeed);
                Vec3d motion = (suckT > 0.0f) ? inward : outward;

                WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.10f + ease * 0.35f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.55f + ease * 0.35f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(cA, cB).setCoefficient(1.25f).setEasing(Easing.SINE_IN_OUT).build())
                        .setSpinData(SpinParticleData.create(0.15f, 0.65f).setSpinOffset(a).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime((suckT > 0.0f) ? 10 : 20 + (int)(ease * 16))
                        .addMotion(motion.x, 0.006 + (ease * 0.02), motion.z)
                        .enableNoClip()
                        .spawn(world, x, y, z);

                used++;
            }

            // -----------------------------------
            // 2) INNER ORBIT RING
            // -----------------------------------
            float innerR = 0.55f + ease * (0.55f + power * 0.08f);
            if (suckT > 0.0f) innerR *= (1.0f - 0.75f * suckEase);

            int innerCount = Math.min(28, 7 + (int)(ease * 21));
            for (int i = 0; i < innerCount && used < budget; i++) {
                float a = yawRad + (spin * 1.35f) + (float) (i * (Math.PI * 2.0) / Math.max(1, innerCount));
                double x = cx + Math.cos(a) * innerR;
                double z = cz + Math.sin(a) * innerR;
                double y = cy + 0.10 + (Math.sin(a * 3.0) * 0.12);

                Vec3d toCenter = new Vec3d(cx - x, cy - y, cz - z);
                Vec3d inward = toCenter.lengthSquared() < 1e-8 ? Vec3d.ZERO : toCenter.normalize().multiply(inSpeed * 0.85);
                Vec3d tangential = new Vec3d(-Math.sin(a), 0.0, Math.cos(a)).multiply(outSpeed * 0.85);
                Vec3d motion = (suckT > 0.0f) ? inward : tangential;

                WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.10f + ease * 0.22f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.65f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(cB, cA).setCoefficient(1.35f).setEasing(Easing.SINE_IN_OUT).build())
                        .setSpinData(SpinParticleData.create(0.10f, 0.85f).setSpinOffset(a).setEasing(Easing.QUARTIC_IN_OUT).build())
                        .setLifetime((suckT > 0.0f) ? 9 : 18 + (int)(ease * 14))
                        .addMotion(motion.x, (suckT > 0.0f) ? motion.y : 0.012 + ease * 0.03, motion.z)
                        .enableNoClip()
                        .spawn(world, x, y, z);

                used++;
            }

            // -----------------------------------
            // 3) “SHARD LINES”
            // -----------------------------------
            int shardSpawns = Math.min(dirs.length, 12 + (int)(ease * 24));
            for (int i = 0; i < shardSpawns && used < budget; i++) {
                RayDir rd = dirs[i];
                Vec3d dir = rotateY(rd.dir, yawRad);

                float along = 0.25f + (float) ((Math.sin(t * 0.12f + rd.phase) * 0.5 + 0.5) * 0.75f);
                float len = rayLen * rd.lenMul;

                double x = cx + dir.x * (len * along);
                double y = cy + dir.y * (len * along);
                double z = cz + dir.z * (len * along);

                Vec3d toCenter = new Vec3d(cx - x, cy - y, cz - z);
                Vec3d inward = toCenter.lengthSquared() < 1e-8 ? Vec3d.ZERO : toCenter.normalize().multiply(inSpeed);
                Vec3d outward = dir.multiply(outSpeed * (0.85 + ease));
                Vec3d motion = (suckT > 0.0f) ? inward : outward;

                float sc = (0.09f + rayThickness * rd.radMul) * (0.8f + ease * 1.3f);

                WorldParticleBuilder.create(LodestoneParticleRegistry.SPARKLE_PARTICLE)
                        .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.55f + ease * 0.35f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(cA, cR).setCoefficient(1.35f).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime((suckT > 0.0f) ? 10 : 22 + (int)(ease * 14))
                        .addMotion(motion.x, motion.y, motion.z)
                        .enableNoClip()
                        .spawn(world, x, y, z);

                used++;
            }

            // -----------------------------------
            // 4) STARFIELD
            // -----------------------------------
            int starCount = Math.min(20, 4 + (int)(ease * 16));
            for (int i = 0; i < starCount && used < budget; i++) {
                double ang = yawRad + world.random.nextDouble() * (Math.PI * 2.0);
                double rr = Math.sqrt(world.random.nextDouble()) * chargeR;
                double x = cx + Math.cos(ang) * rr;
                double z = cz + Math.sin(ang) * rr;
                double y = cy + (world.random.nextDouble() - 0.5) * (1.6 + ease * 2.2);

                Vec3d toCenter = new Vec3d(cx - x, cy - y, cz - z);
                Vec3d inward = toCenter.lengthSquared() < 1e-8 ? Vec3d.ZERO : toCenter.normalize().multiply(inSpeed * (0.55 + 0.65 * world.random.nextDouble()));
                Vec3d drift = new Vec3d(
                        (world.random.nextDouble() - 0.5) * outSpeed * 0.6,
                        (world.random.nextDouble() - 0.5) * outSpeed * 0.35,
                        (world.random.nextDouble() - 0.5) * outSpeed * 0.6
                );

                Vec3d motion = (suckT > 0.0f) ? inward : drift;

                float sc = 0.06f + ease * 0.10f;

                WorldParticleBuilder.create(LodestoneParticleRegistry.TWINKLE_PARTICLE)
                        .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.40f + ease * 0.35f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setColorData(ColorParticleData.create(cW, cB).setCoefficient(1.35f).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(26 + (int)(ease * 30))
                        .addMotion(motion.x, motion.y, motion.z)
                        .enableNoClip()
                        .spawn(world, x, y, z);

                used++;
            }

            // -----------------------------------
            // 5) FLASHES
            // -----------------------------------
            float flashChance = 0.018f + ease * 0.06f;
            if (suckT > 0.0f) flashChance += 0.22f * suckEase;

            int flashTries = (suckT > 0.0f) ? 2 + (int)(4 * suckEase) : 1;
            for (int i = 0; i < flashTries && used < budget; i++) {
                if (world.random.nextFloat() > flashChance) continue;

                double ang = yawRad + world.random.nextDouble() * (Math.PI * 2.0);
                double rr = Math.sqrt(world.random.nextDouble()) * Math.max(0.25f, chargeR);
                double x = cx + Math.cos(ang) * rr;
                double z = cz + Math.sin(ang) * rr;
                double y = cy + (world.random.nextDouble() - 0.5) * 1.6;

                WorldParticleBuilder.create(LodestoneParticleRegistry.TWINKLE_PARTICLE)
                        .setScaleData(GenericParticleData.create(0.40f + ease * 0.75f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                        .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.SINE_IN).build())
                        .setColorData(ColorParticleData.create(cW, cR).setCoefficient(1.8f).setEasing(Easing.SINE_IN_OUT).build())
                        .setLifetime(7)
                        .enableNoClip()
                        .spawn(world, x, y, z);

                used++;
            }

            // -----------------------------------
            // 6) LINGERING FOG
            // -----------------------------------
            if (remainingTicks <= FOG_SPAWN_TICKS) {
                int fogCount = Math.min(28, 10 + power * 2);
                for (int i = 0; i < fogCount && used < budget; i++) {
                    double ang = yawRad + world.random.nextDouble() * (Math.PI * 2.0);
                    double rr = Math.sqrt(world.random.nextDouble()) * maxR;

                    double x = cx + Math.cos(ang) * rr;
                    double z = cz + Math.sin(ang) * rr;
                    double y = cy - 0.25 + (world.random.nextDouble() * 0.45);

                    float sc = 0.85f + world.random.nextFloat() * (0.55f + power * 0.04f);

                    WorldParticleBuilder.create(LodestoneParticleRegistry.SMOKE_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, sc * 1.35f).setEasing(Easing.SINE_IN_OUT).build())
                            .setTransparencyData(GenericParticleData.create(0.28f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setColorData(ColorParticleData.create(new Color(20, 0, 35), new Color(10, 0, 15))
                                    .setCoefficient(1.0f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(FOG_LIFETIME)
                            .addMotion((world.random.nextDouble() - 0.5) * 0.006, 0.002, (world.random.nextDouble() - 0.5) * 0.006)
                            .enableNoClip()
                            .spawn(world, x, y, z);

                    used++;
                }
            }

            // -----------------------------------
            // 7) FINAL BURST (one-shot)
            // -----------------------------------
            if (remainingTicks <= 1 && !BURSTED.contains(id)) {
                BURSTED.add(id);

                int count = Math.min(260, 110 + power * 18);
                double baseSpeed = 0.18 + power * 0.012;

                for (int i = 0; i < count && used < budget + 220; i++) {
                    double u = world.random.nextDouble();
                    double v = world.random.nextDouble();

                    double theta = u * (Math.PI * 2.0);
                    double phi = Math.acos(2.0 * v - 1.0);

                    double sx = Math.sin(phi) * Math.cos(theta);
                    double sy = Math.cos(phi);
                    double sz = Math.sin(phi) * Math.sin(theta);

                    double speed = baseSpeed * (0.55 + world.random.nextDouble() * 1.25);

                    double mx = sx * speed;
                    double my = (sy * speed) + 0.02;
                    double mz = sz * speed;

                    float sc = 0.12f + world.random.nextFloat() * (0.18f + power * 0.01f);
                    float alpha = 0.85f;

                    int life = 110 + world.random.nextInt(110);

                    WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, sc * 0.15f).setEasing(Easing.QUARTIC_OUT).build())
                            .setTransparencyData(GenericParticleData.create(alpha, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setColorData(ColorParticleData.create(cW, cB).setCoefficient(1.55f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(life)
                            .addMotion(mx, my, mz)
                            .enableNoClip()
                            .spawn(world, cx, cy, cz);

                    used++;

                    if (i % 8 == 0 && used < budget + 220) {
                        WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                                .setScaleData(GenericParticleData.create(0.35f + sc, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                                .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.SINE_IN).build())
                                .setColorData(ColorParticleData.create(cW, cA).setCoefficient(1.9f).setEasing(Easing.SINE_IN_OUT).build())
                                .setLifetime(life + 40)
                                .addMotion(mx * 0.35, my * 0.35, mz * 0.35)
                                .enableNoClip()
                                .spawn(world, cx, cy, cz);

                        used++;
                    }
                }
            }

            LAST_CRYSTAL_Y.put(id, crystalY);
            LAST_FUSE.put(id, remainingTicks);

        } finally {
            CataclysmParticleHooks.popForceLongDistance();
        }
    }

    private static float getBlockYawRad(CataclysmEntity e) {
        BlockState s = e.getDisplayBlockState();
        if (s == null) return 0.0f;

        if (s.contains(Properties.ROTATION)) {
            int rot = s.get(Properties.ROTATION);
            float deg = rot * (360.0f / 16.0f);
            return (float) Math.toRadians(deg);
        }

        if (s.contains(Properties.HORIZONTAL_FACING)) {
            Direction d = s.get(Properties.HORIZONTAL_FACING);
            return (float) Math.toRadians(d.asRotation());
        }

        if (s.contains(Properties.FACING)) {
            Direction d = s.get(Properties.FACING);
            if (d.getAxis().isHorizontal()) {
                return (float) Math.toRadians(d.asRotation());
            }
        }

        return 0.0f;
    }

    private static Vec3d rotateY(Vec3d v, float yawRad) {
        double c = Math.cos(yawRad);
        double s = Math.sin(yawRad);
        double x = v.x * c - v.z * s;
        double z = v.x * s + v.z * c;
        return new Vec3d(x, v.y, z);
    }

    private static float easeInCubic(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * x;
    }

    private static Vec3d randomUnit(ClientWorld world) {
        double theta = world.random.nextDouble() * (Math.PI * 2.0);
        double u = world.random.nextDouble() * 2.0 - 1.0;
        double sin = Math.sqrt(1.0 - u * u);
        return new Vec3d(Math.cos(theta) * sin, u, Math.sin(theta) * sin);
    }

    private record RayDir(Vec3d dir, float lenMul, float radMul, float phase) {

        static RayDir[] generate(UUID uuid, int count) {
            long seed = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
            java.util.Random r = new java.util.Random(seed);

            RayDir[] out = new RayDir[count];

            for (int i = 0; i < count; i++) {
                double theta = r.nextDouble() * (Math.PI * 2.0);
                double u = r.nextDouble() * 2.0 - 1.0;
                u = (u * 0.75) + 0.15;
                u = MathHelper.clamp((float) u, -0.95f, 0.95f);

                double sin = Math.sqrt(1.0 - u * u);
                Vec3d dir = new Vec3d(Math.cos(theta) * sin, u, Math.sin(theta) * sin).normalize();

                float lenMul = 0.65f + r.nextFloat() * 0.95f;
                float radMul = 0.55f + r.nextFloat() * 0.95f;
                float phase = r.nextFloat() * 1000f;

                out[i] = new RayDir(dir, lenMul, radMul, phase);
            }

            return out;
        }
    }
}
