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
import java.util.Map;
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

    // Sky beam
    private static final int BEAM_START_TICKS = 16;  // starts before boom
    private static final float BEAM_CORE_THICKNESS = 0.35f;

    // Lingering fog
    private static final int FOG_SPAWN_TICKS = 3;    // last ticks before entity disappears
    private static final int FOG_LIFETIME = 220;

    private static final Map<UUID, RayDir[]> RAY_CACHE = new HashMap<>();

    public static void tick(CataclysmEntity e) {
        if (!(e.getWorld() instanceof ClientWorld world)) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.isPaused()) return;

        if (RAY_CACHE.size() > MAX_CACHE) RAY_CACHE.clear();

        int totalTicks = Math.max(1, e.getChargeTicks());
        int remainingTicks = Math.max(0, e.getFuse());

        float progress = MathHelper.clamp(e.getChargeProgress(0.0f), 0.0f, 1.0f);
        if (progress <= 0.001f) return;

        // ---- Force long-distance particle spawning while this method runs ----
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

            // ----------------------------
            // NEW DARKER PALETTE
            // ----------------------------
            Color cA = new Color(110, 0, 170);  // deep purple
            Color cB = new Color(55, 0, 95);    // dark purple
            Color cR = new Color(120, 0, 30);   // dark red
            Color cW = new Color(255, 235, 255);// slightly pink-white highlight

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

            // -----------------------------------
            // 0) CORE STAR (grows as charge builds)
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

            // ---------------------------------------------------
            // 1) EXPANDING “EDGE RING” (spacey perimeter shimmer)
            // ---------------------------------------------------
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
            // 2) INNER ORBIT RING (core turbulence)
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
            // 3) “SHARD LINES” across radius (beam-ish)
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
            // 4) STARFIELD (space vibes)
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
            // 5) FLASHES (NO vanilla FLASH)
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
            // 6) SKY BEAM (last second)
            // -----------------------------------
            if (remainingTicks <= BEAM_START_TICKS) {
                float beamT = 1.0f - (remainingTicks / (float) Math.max(1, BEAM_START_TICKS));
                float beamEase = (float) Math.pow(beamT, 2.0);

                int steps = Math.min(42, 10 + power * 3 + (int)(beamEase * 18));
                float height = Math.min(160f, 70f + power * 8f);

                for (int i = 0; i < steps && used < budget; i++) {
                    double yy = cy + (world.random.nextDouble() * height);
                    double ox = (world.random.nextDouble() - 0.5) * (0.18 + beamEase * 0.25);
                    double oz = (world.random.nextDouble() - 0.5) * (0.18 + beamEase * 0.25);

                    float sc = BEAM_CORE_THICKNESS * (0.35f + beamEase * 1.15f);

                    WorldParticleBuilder.create(LodestoneParticleRegistry.WISP_PARTICLE)
                            .setScaleData(GenericParticleData.create(sc, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.70f, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setColorData(ColorParticleData.create(cB, cW).setCoefficient(1.6f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(14 + (int)(beamEase * 10))
                            .addMotion(0.0f, 0.018f + beamEase * 0.06f, 0.0f)
                            .enableNoClip()
                            .spawn(world, cx + ox, yy, cz + oz);

                    used++;
                }

                if (remainingTicks <= 6 && used < budget) {
                    double topY = cy + height;
                    WorldParticleBuilder.create(LodestoneParticleRegistry.STAR_PARTICLE)
                            .setScaleData(GenericParticleData.create(0.55f + beamEase * 0.9f, 0.0f).setEasing(Easing.QUARTIC_IN).build())
                            .setTransparencyData(GenericParticleData.create(0.95f, 0.0f).setEasing(Easing.SINE_IN).build())
                            .setColorData(ColorParticleData.create(cW, cA).setCoefficient(1.8f).setEasing(Easing.SINE_IN_OUT).build())
                            .setLifetime(10)
                            .enableNoClip()
                            .spawn(world, cx, topY, cz);

                    used++;
                }
            }

            // -----------------------------------
            // 7) LINGERING FOG (last few ticks)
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

        } finally {
            CataclysmParticleHooks.popForceLongDistance();
        }
    }

    // ----------------------------
    // Rotation helpers
    // ----------------------------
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
