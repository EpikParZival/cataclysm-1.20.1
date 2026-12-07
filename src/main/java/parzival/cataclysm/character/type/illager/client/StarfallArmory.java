package parzival.cataclysm.character.type.illager.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.type.illager.client.IllusionerCaptainVisuals.Geometry;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import java.awt.Color;

import static parzival.cataclysm.character.type.illager.raid.IllusionerCaptain.BURST_RADIUS;

/** Volumetric recurve bows, crystal arrowheads and the particles cast off by a shattered great arrow. */
final class StarfallArmory {
    private static final Vec3d UP = new Vec3d(0, 1, 0), EAST = new Vec3d(1, 0, 0);
    private static final int BLUE = 0x254BCC, VIOLET = 0x6E61D6, ICE = 0xB9F6FF;
    private static final int SAPPHIRE = 0x3157EB, BEVEL = 0x79B7FF;
    private static final Color CYAN = new Color(129, 239, 255), LILAC = new Color(199, 157, 255),
            INDIGO = new Color(53, 46, 191), AZURE = new Color(68, 127, 245);
    // Each limb section gives its height, forward offset and half-width, in bow radii.
    private static final double[][] LIMB = {
            {0.09, 0.02, 0.055}, {0.19, 0.09, 0.082}, {0.33, 0.19, 0.095},
            {0.53, 0.13, 0.064}, {0.72, -0.02, 0.048}, {0.87, -0.23, 0.038},
            {0.98, -0.31, 0.027}, {1.07, -0.24, 0.009}
    };
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
    private static long budgetTick = Long.MIN_VALUE;
    private static int particleTokens;
    private static final double[] RAY_X = new double[38], RAY_Y = new double[38], RAY_Z = new double[38];
    static {
        for (int i = 0; i < 38; i++) {
            double y = -0.12 + ((i * 13 + 6) % 38) / 37.0 * 1.10, flat = Math.sqrt(1 - y * y);
            RAY_X[i] = Math.cos(i * GOLDEN_ANGLE) * flat; RAY_Y[i] = y; RAY_Z[i] = Math.sin(i * GOLDEN_ANGLE) * flat;
        }
    }

    private StarfallArmory() {}

    private static Vec3d side(Vec3d forward) {
        Vec3d side = forward.crossProduct(UP);
        return (side.lengthSquared() > 0.00001 ? side : forward.crossProduct(EAST)).normalize();
    }

    /** Nock the arrow on the moving string. After release both snap back toward the braced bow. */
    static Vec3d nock(Vec3d point, Vec3d forward, double height, double draw) {
        return point.subtract(forward.multiply(height * (0.24 + 0.71 * draw)));
    }

    static void bow(Geometry g, Vec3d point, Vec3d forward, double h, double draw, float alpha, boolean great, boolean detailed) {
        Vec3d side = side(forward), up = side.crossProduct(forward).normalize();
        Vec3d nock = nock(point, forward, h, draw);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3d prev = null;
            double prevWidth = 0;
            for (int i = 0; i < LIMB.length; i++) {
                if (!detailed && (i == 1 || i == 3 || i == 5)) continue;
                double[] section = LIMB[i];
                double y = section[0];
                // Let the tips bend towards the archer as the string pulls them out of brace.
                Vec3d cur = point.add(up.multiply(sign * h * (y - 0.08 * draw * y * y)))
                        .add(forward.multiply(h * (section[1] - 0.15 * draw * y * y)));
                double w = section[2] * h;
                if (prev != null) {
                    if (detailed) {
                        facet(g, prev, cur, side, forward, prevWidth, w, BLUE, alpha);
                        g.filament(prev.add(side.multiply(prevWidth)), cur.add(side.multiply(w)), h * 0.012, alpha * 0.87F);
                    } else {
                        g.glow(prev, cur, (prevWidth + w) * 0.53, alpha);
                    }
                }
                prev = cur;
                prevWidth = w;
            }
            g.filament(prev, nock, h * 0.013, alpha);
            // Two openwork prongs frame a cut sapphire in each shoulder of the greatbow.
            if (great && detailed) {
                Vec3d shoulder = point.add(up.multiply(sign * h * 0.25));
                Vec3d outer = shoulder.add(forward.multiply(h * 0.37)).add(up.multiply(sign * h * 0.09));
                Vec3d crown = shoulder.add(up.multiply(sign * h * 0.30)).add(forward.multiply(h * 0.13));
                g.glow(shoulder, outer, h * 0.023, alpha * 0.85F);
                g.glow(outer, crown, h * 0.017, alpha * 0.85F);
                Vec3d jewel = shoulder.add(up.multiply(sign * h * 0.14)).add(forward.multiply(h * 0.205));
                facet(g, jewel.subtract(up.multiply(h * 0.055)), jewel, side, forward, 0, h * 0.043, SAPPHIRE, alpha);
                facet(g, jewel, jewel.add(up.multiply(h * 0.055)), side, forward, h * 0.043, 0, SAPPHIRE, alpha);
            }
        }
        if (!detailed) {
            g.filament(point.subtract(up.multiply(h * 0.10)), point.add(up.multiply(h * 0.10)), h * 0.044, alpha);
            return;
        }
        Vec3d grip = point.add(forward.multiply(h * 0.018));
        facet(g, grip.subtract(up.multiply(h * 0.10)), grip.add(up.multiply(h * 0.10)),
                side, forward, h * 0.056, h * 0.056, VIOLET, alpha);
        for (int band = -1; band <= 1; band++) {
            Vec3d p = grip.add(up.multiply(band * h * 0.071));
            facet(g, p, p.add(up.multiply(h * 0.014)), side, forward, h * 0.064, h * 0.064, ICE, alpha);
        }
    }

    /** A palm-sized star is raised by two spiral lines of runes before the terrain effect starts. */
    static void preCast(Geometry g, Vec3d feet, double t) {
        float alpha = (float) Math.min(1, 0.15 + 7 * t);
        double h = 0.32 + 1.9 * t, radius = 1.5 - 1.03 * t * t;
        Vec3d heart = feet.add(0, h, 0);
        g.ring(heart, UP, radius, 0.032, alpha * 0.85F);
        g.ring(feet.add(0, 0.08, 0), UP, 0.55 + 1.15 * t, 0.030, alpha * 0.64F);
        flash(g, heart, 0.10 + 0.34 * t * t, alpha);
        if (g.eye().squaredDistanceTo(heart) > 40 * 40) return;
        for (int i = 0; i < 6; i++) {
            double theta = (i / 3 == 0 ? 1 : -1) * (t * 5 + i * Math.PI * 2 / 3) + i / 3;
            double offset = i / 3 * 0.20, r = radius * (1 - offset);
            Vec3d radial = new Vec3d(Math.cos(theta), 0, Math.sin(theta));
            Vec3d tangent = new Vec3d(-radial.z, 0, radial.x);
            Vec3d p = heart.add(radial.multiply(r)).add(0, offset - 0.08, 0);
            Vec3d l = p.subtract(tangent.multiply(0.095)), right = p.add(tangent.multiply(0.095));
            g.quad(p.add(0, 0.21, 0), l, p.add(0, -0.15, 0), right, i < 3 ? 0x7DEAFF : 0x8B83FF, alpha);
            g.filament(p.add(0, -0.14, 0), p.subtract(tangent.multiply(0.24)).add(0, -0.39, 0), 0.025, alpha);
        }
    }

    /** Independent muzzle light. The bow mesh and string have already disappeared. */
    static void releaseFlash(Geometry g, Vec3d grip, Vec3d forward, double sinceShot) {
        double t = sinceShot / 3;
        Vec3d front = grip.add(forward.multiply(0.26 + 1.32 * t));
        float alpha = (float) (1 - t);
        g.ring(front, forward, 0.30 + 1.25 * t, 0.042, alpha);
        flash(g, front, 0.16 + 0.68 * alpha, alpha);
    }

    /** The charge glyph converges on the string with the growing arrow. */
    static void charge(Geometry g, Vec3d nock, Vec3d forward, double height, double phase,
                       float alpha, int slot, boolean detailed) {
        boolean great = slot < 0;
        // Even a distant bow shows its arrow condensing and a white-hot nock just before release.
        float brightness = (float) ((0.38 + 0.62 * phase) * alpha);
        double beat = phase > 0.78 ? 0.07 * (1 + Math.cos((1 - phase) * 26)) : 0;
        flash(g, nock, height * (0.09 + 0.27 * phase + beat), brightness);
        if (!detailed) return;

        Vec3d right = side(forward), up = right.crossProduct(forward).normalize();
        double remain = 1 - phase;
        double radius = height * (0.16 + 1.15 * remain);
        Vec3d center = nock.subtract(forward.multiply(height * (0.06 + remain * 0.53)));
        // These four or six crystal points form a broken crown, so the sight line to the arrow stays clear.
        int points = great ? 6 : 4;
        double spin = (great ? -6.3 : 3.8) * phase + slot * 1.57;
        double sn = Math.sin(spin), cs = Math.cos(spin);
        double ss = great ? 0.8660254037844386 : 1, cc = great ? 0.5 : 0;
        for (int i = 0; i < points; i++) {
            Vec3d radial = right.multiply(cs).add(up.multiply(sn));
            Vec3d tangent = right.multiply(-sn).add(up.multiply(cs));
            Vec3d p = center.add(radial.multiply(radius));
            double width = height * (0.07 + 0.05 * remain);
            Vec3d outer = p.add(radial.multiply(width * 1.9)).subtract(forward.multiply(width));
            Vec3d inner = p.subtract(radial.multiply(width * 2.25)).add(forward.multiply(width));
            Vec3d l = p.subtract(tangent.multiply(width)), r = p.add(tangent.multiply(width));
            g.quad(outer, l, inner, r, (i & 1) == 0 ? 0x68BDFF : 0x9989FF, alpha * 0.95F);
            if (phase < 0.86) {
                Vec3d nextL = inner.subtract(radial.multiply(width * 1.8)).add(forward.multiply(width * 1.35));
                g.filament(inner, nextL, width * 0.18, brightness);
            }
            double tmp = cs * cc - sn * ss;
            sn = sn * cc + cs * ss;
            cs = tmp;
        }
    }

    static void flash(Geometry g, Vec3d at, double size, float alpha) {
        Vec3d towardsEye = g.eye().subtract(at).normalize();
        Vec3d right = side(towardsEye);
        glint(g, at, right, right.crossProduct(towardsEye), size, alpha);
    }

    /** Four differently lit facets give the limbs and blade a solid silhouette even when seen from the side. */
    private static void facet(Geometry g, Vec3d a, Vec3d b, Vec3d side, Vec3d depth,
                              double wa, double wb, int face, float alpha) {
        Vec3d al = a.subtract(side.multiply(wa)), ar = a.add(side.multiply(wa));
        Vec3d af = a.add(depth.multiply(wa * 0.72)), ab = a.subtract(depth.multiply(wa * 0.72));
        Vec3d bl = b.subtract(side.multiply(wb)), br = b.add(side.multiply(wb));
        Vec3d bf = b.add(depth.multiply(wb * 0.72)), bb = b.subtract(depth.multiply(wb * 0.72));
        g.quad(al, bl, bf, af, face, alpha * 0.92F);
        g.quad(af, bf, br, ar, face == SAPPHIRE ? 0x406FE6 : BEVEL, alpha * 0.69F);
        g.quad(ar, br, bb, ab, VIOLET, alpha * 0.80F);
        g.quad(ab, bb, bl, al, BLUE, alpha * 0.85F);
    }

    static void arrow(Geometry g, Vec3d center, Vec3d forward, double size, float alpha) {
        Vec3d side = side(forward), up = side.crossProduct(forward).normalize();
        Vec3d tail = center.subtract(forward.multiply(size * 0.68));
        Vec3d neck = center.add(forward.multiply(size * 0.31));
        Vec3d shoulders = center.add(forward.multiply(size * 0.45));
        Vec3d point = center.add(forward.multiply(size * 0.95));
        g.glow(tail, neck, size * 0.045, alpha);
        if (g.eye().squaredDistanceTo(center) > (size > 2 ? 52 * 52 : 30 * 30)) {
            g.quad(point, shoulders.add(side.multiply(size * 0.18)), neck, shoulders.subtract(side.multiply(size * 0.18)), 0x8BBFFF, alpha);
            g.quad(point, shoulders.add(up.multiply(size * 0.14)), neck, shoulders.subtract(up.multiply(size * 0.14)), BLUE, alpha);
            return;
        }
        facet(g, neck, shoulders, side, up, size * 0.053, size * 0.185, VIOLET, alpha);
        facet(g, shoulders, point, side, up, size * 0.185, 0, BLUE, alpha);
        g.filament(shoulders.add(up.multiply(size * 0.13)), point, size * 0.021, alpha);
        // Fletching stays recognisable when circling the projectile or looking down its shaft.
        for (int vane = 0; vane < 3; vane++) {
            Vec3d fin = side.multiply((vane == 0 ? 1 : -0.5) * size * 0.16)
                    .add(up.multiply((vane == 0 ? 0 : vane == 1 ? 0.8660254 : -0.8660254) * size * 0.16));
            Vec3d rear = tail.add(forward.multiply(size * 0.03)), front = tail.add(forward.multiply(size * 0.35));
            g.quad(rear, rear.add(fin).subtract(forward.multiply(size * 0.075)),
                    front.add(fin.multiply(0.45)), front, 0x80C6FF, alpha * 0.9F);
        }
    }

    /** Shard silhouettes are drawn in the late, depth-tested pass so the flash reads across the starfield. */
    static void drawShards(Geometry g, Vec3d center, double age) {
        if (age < 0 || age > 25) return;
        int stride = switch (MinecraftClient.getInstance().options.getParticles().getValue()) {
            case MINIMAL -> 6;
            case DECREASED -> 2;
            default -> 1;
        };
        Vec3d eyeDir = g.eye().subtract(center).normalize();
        Vec3d right = side(eyeDir), up = right.crossProduct(eyeDir).normalize();
        if (g.eye().squaredDistanceTo(center) > 40 * 40) stride *= 2;
        double phase = center.x * 0.37 + center.z * 0.23, sin = Math.sin(phase), cos = Math.cos(phase);
        for (int i = 0; i < 38; i += stride) {
            double elapsed = age - i % 5;
            if (elapsed < 0) continue;
            double t = elapsed / (17 + i % 5);
            if (t >= 1) continue;
            // Each ray keeps the same bearing over its life. The fan rises away from the floor on impact.
            Vec3d axis = new Vec3d(cos * RAY_X[i] - sin * RAY_Z[i], RAY_Y[i], cos * RAY_Z[i] + sin * RAY_X[i]);
            double distance = (2.4 + (i * 7 % 13) * 0.43) * (0.18 + 1.05 * (1 - (1 - t) * (1 - t)));
            double length = Math.min(distance, (1.0 + i % 4 * 0.32) * (1 - t * 0.70));
            Vec3d head = center.add(axis.multiply(distance));
            Vec3d tail = head.subtract(axis.multiply(length));
            Vec3d normal = axis.crossProduct(eyeDir).normalize();
            if (normal.lengthSquared() < 0.01) normal = right;
            float alpha = (float) Math.min(1, (1 - t) * 2.0);
            Vec3d waist = tail.lerp(head, 0.64);
            double w = (0.072 + i % 4 * 0.018) * (1 - t * 0.4);
            g.quad(tail, waist.add(normal.multiply(w * 1.85)), head, waist.subtract(normal.multiply(w * 1.85)),
                    i % 3 == 0 ? 0x8048E9 : 0x1B61EF, alpha * 0.64F);
            g.quad(tail.lerp(head, 0.19), waist.add(normal.multiply(w * 0.73)), head, waist.subtract(normal.multiply(w * 0.73)),
                    i % 3 == 0 ? 0xE2B6FF : 0x8DE8FF, alpha);
            if (i % 3 == 0) {
                double shine = (0.16 + 0.16 * Math.pow(Math.sin(Math.PI * t), 2)) * (1 - 0.4 * t);
                glint(g, head, right, up, shine, alpha);
            }
        }
        // An eight-pointed flash at the collision replaces the old upright length of beam.
        if (age < 9) {
            float fade = (float) (1 - age / 9);
            double size = 0.30 + 1.18 * fade;
            glint(g, center, right, up, size, fade);
            glint(g, center, right.add(up).multiply(0.707), up.subtract(right).multiply(0.707), size * 0.60, fade * 0.73F);
        }
    }

    private static void glint(Geometry g, Vec3d p, Vec3d right, Vec3d up, double size, float alpha) {
        Vec3d vertical = up.multiply(size), horizontal = right.multiply(size * 0.77);
        Vec3d narrowX = right.multiply(size * 0.12), narrowY = up.multiply(size * 0.085);
        g.quad(p.add(vertical), p.add(narrowX), p.subtract(vertical), p.subtract(narrowX), 0xCBF7FF, alpha);
        g.quad(p.add(horizontal), p.add(narrowY), p.subtract(horizontal), p.subtract(narrowY), 0x9DE4FF, alpha);
    }

    /** A burst can spend the reserve immediately, but overlapping casts share the steady refill. */
    static int takeParticles(ClientWorld world, int requested, double distanceSquared) {
        int quality = switch (MinecraftClient.getInstance().options.getParticles().getValue()) {
            case MINIMAL -> 6;
            case DECREASED -> 2;
            default -> 1;
        };
        int capacity = 64 / quality;
        long now = world.getTime();
        if (budgetTick == Long.MIN_VALUE || now < budgetTick || now - budgetTick >= 16) particleTokens = capacity;
        else particleTokens = Math.min(capacity, particleTokens + (int)(now - budgetTick) * Math.max(1, 7 / quality));
        budgetTick = now;
        int range = distanceSquared > 52 * 52 ? 4 : distanceSquared > 32 * 32 ? 2 : 1;
        int count = Math.min(particleTokens, Math.max(1, requested / (quality * range)));
        particleTokens -= count;
        return count;
    }

    /** Stage 0 is the central flash, followed by a ring of sparks, then slowly falling stellar dust. */
    static void impact(ClientWorld world, Vec3d at, boolean great, int stage) {
        var client = MinecraftClient.getInstance();
        double d2 = client.gameRenderer.getCamera().getPos().squaredDistanceTo(at);
        if (d2 > 80 * 80) return;
        int count = takeParticles(world, great ? (stage == 0 ? 48 : stage == 1 ? 40 : 32) : 8, d2);
        if (count <= 0) return;
        double phase = world.random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < count; i++) {
            double angle = phase + i * GOLDEN_ANGLE;
            double y = (i + 0.5) * 2 / count - 1;
            double radial = Math.sqrt(1 - y * y);
            Vec3d axis = new Vec3d(Math.cos(angle) * radial, y, Math.sin(angle) * radial);
            Vec3d p, motion;
            float size;
            int life;
            if (stage == 0) {
                p = at.add(axis.multiply(great ? 0.32 : 0.09));
                motion = axis.multiply((0.55 + world.random.nextDouble()) * (great ? 0.42 : 0.09));
                size = great ? 0.39F + world.random.nextFloat() * 0.4F : 0.23F;
                life = great ? 14 + world.random.nextInt(10) : 10;
            } else if (stage == 1) {
                Vec3d ring = new Vec3d(Math.cos(angle), 0, Math.sin(angle));
                p = at.add(ring.multiply(BURST_RADIUS * 0.5)).add(0, 0.10 + world.random.nextDouble() * 0.28, 0);
                motion = ring.multiply(0.20 + world.random.nextDouble() * 0.23).add(0, world.random.nextDouble() * 0.14, 0);
                size = 0.24F + world.random.nextFloat() * 0.38F;
                life = 18 + world.random.nextInt(12);
            } else {
                p = at.add(axis.multiply(BURST_RADIUS * (0.55 + world.random.nextDouble() * 0.4)));
                motion = new Vec3d(-axis.z, -0.65, axis.x).multiply(0.05);
                size = 0.15F + world.random.nextFloat() * 0.20F;
                life = 22 + world.random.nextInt(15);
            }
            WorldParticleBuilder.create(stage == 1 ? LodestoneParticleRegistry.WISP_PARTICLE
                            : stage == 2 ? LodestoneParticleRegistry.TWINKLE_PARTICLE : LodestoneParticleRegistry.STAR_PARTICLE)
                    .setColorData(ColorParticleData.create(i % 3 == 0 ? LILAC : CYAN, i % 2 == 0 ? INDIGO : AZURE).build())
                    .setScaleData(GenericParticleData.create(size, 0).build())
                    .setTransparencyData(GenericParticleData.create(stage == 2 ? 0.72F : 0.90F, 0).build())
                    .setLifetime(life).addMotion(motion.x, motion.y, motion.z).enableNoClip().spawn(world, p.x, p.y, p.z);
        }
    }
}
