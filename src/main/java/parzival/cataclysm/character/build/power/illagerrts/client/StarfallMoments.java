package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallVolley;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryStrokes;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.*;

/**
 * The Starfall domain's great moments in Sorcery's strokes (2026-12-08: "U can take all visuals further make it
 * awsome"), over the domain's own drawing: his light drawn into him as he casts and a sigil under his feet; the domain
 * bursting open in a column of light, waves to its edge and lightning falling on it; stars falling through it while it
 * holds; a flash and rings off every bow that looses; the great bow's sigil and the mark on its target; the great
 * arrow loosed in white light; rings racing along each fissure before it tears and lightning up its curtain when it
 * does; and the domain pulled back into him, its light streaming in to a last flash. His last stand opens in columns
 * of light under its sigil, and each of its portals flashes as it fires. One-shot strokes on the ticks they happen,
 * all on the client: nothing more is sent. A domain seen part way through starts from where it is.
 */
final class StarfallMoments {
    /** His Sorcery colours, as {@code IllusionerCounterClash.COLOURS}, with the deep blue and violet of his domain. */
    private static final int CAPTAIN = 0x398DFF, LIGHT = 0xCBF8FF, DEEP = 0x223FEE, VIOLET = 0x8A6BFF, WHITE = 0xFFFFFF;
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private static final Random RANDOM = new Random();
    private static final double RANGE = 96;

    private StarfallMoments() {}

    /** One tick of a domain: whatever it reached since the last. */
    static void tick(ClientWorld world, IllusionerCaptainVisuals.Domain d, Vec3d eye) {
        long now = world.getTime();
        double age = now - d.started;
        double seen = d.seenAge;
        // A domain first seen part way through does not replay what it already did.
        if (Double.isNaN(seen)) seen = age <= 3 ? -1 : age;
        d.seenAge = age;
        if (eye.squaredDistanceTo(d.origin) > RANGE * RANGE) return;
        float amount = amount();
        Vec3d chest = d.chest(world, 1);
        if (d.recalledAt >= 0) {
            recall(world, d, chest, now, amount);
            return;
        }
        if (age < OPEN) casting(d, chest, seen, age, amount);
        if (crossed(seen, age, OPEN)) opening(d, chest, amount);
        if (age >= OPEN + 24 && age < RELEASE) fallingStars(d, age, amount);
        for (int slot = 0; slot < BOWS; slot++) {
            StarfallVolley.Bow bow = d.bows[slot];
            if (bow != null && crossed(seen, age, FIRST_ARROW + slot * SHOT_GAP)) loosed(bow, amount);
        }
        Vec3d bow = greatbowPosition(d.origin, d.aim), way = d.aim.subtract(bow).normalize();
        if (crossed(seen, age, CHARGE)) {
            SorceryStrokes.sigil(bow, way, CAPTAIN, LIGHT, 4.6F);
            SorceryStrokes.flash(bow, LIGHT, 8, 4.0F);
            SorceryStrokes.ring(bow, way, CAPTAIN, 6.0F);
            SorceryStrokes.ring(bow, way, VIOLET, 3, 8.5F);
        }
        if (crossed(seen, age, LOCK)) {
            Vec3d mark = d.aim.add(0, 0.08, 0);
            SorceryStrokes.sigil(mark, UP, CAPTAIN, LIGHT, (float) BURST_RADIUS);
            SorceryStrokes.ring(mark, UP, LIGHT, (float) (BURST_RADIUS * 2));
            SorceryStrokes.strike(bow, d.aim, LIGHT);
        }
        if (age >= LOCK && age < RELEASE && ((long) age & 3) == 0) {
            // The mark on its target: light rising off its edge, ever faster, till the arrow comes.
            int count = Math.max(1, Math.round(5 * amount));
            for (int i = 0; i < count; i++) {
                double angle = RANDOM.nextDouble() * MathHelper.TAU;
                Vec3d at = d.aim.add(Math.cos(angle) * BURST_RADIUS, 0.1, Math.sin(angle) * BURST_RADIUS);
                SorceryStrokes.bit(at, new Vec3d(0, 0.10 + 0.08 * (age - LOCK) / (RELEASE - LOCK), 0),
                        i % 2 == 0 ? CAPTAIN : LIGHT, 0, 14, 1, 0.8F, 0.97F, -1);
            }
        }
        for (var trace : d.fissures) fissure(trace.path(), seen, age, amount);
    }

    private static boolean crossed(double seen, double age, double mark) {
        return seen < mark && age >= mark;
    }

    private static float amount() {
        ParticlesMode mode = MinecraftClient.getInstance().options.getParticles().getValue();
        return mode == ParticlesMode.MINIMAL ? 0.3F : mode == ParticlesMode.DECREASED ? 0.6F : 1.0F;
    }

    /** His light drawn into him from all round as he casts, pulse by pulse, and his sigil under his feet. */
    private static void casting(IllusionerCaptainVisuals.Domain d, Vec3d chest, double seen, double age, float amount) {
        if (((long) age & 1) == 0) {
            int count = Math.max(1, Math.round(5 * amount));
            for (int i = 0; i < count; i++) {
                Vec3d from = chest.add(direction().multiply(3.5 + RANDOM.nextDouble() * 2.5));
                int life = 8 + RANDOM.nextInt(4);
                SorceryStrokes.bit(from, chest.subtract(from).multiply(1.0 / life), i % 3 == 0 ? LIGHT : CAPTAIN,
                        0, life, i % 4 == 0 ? 2 : 1, 0.55F, 1.0F, -1);
            }
        }
        if (crossed(seen, age, 8) || crossed(seen, age, 18) || crossed(seen, age, 26))
            SorceryStrokes.ring(chest, UP, age < 20 ? CAPTAIN : LIGHT, (float) (1.4 + age * 0.05));
        if (crossed(seen, age, OPEN - 14)) SorceryStrokes.sigil(d.origin.add(0, 0.06, 0), UP, CAPTAIN, VIOLET, 3.4F);
    }

    /** The domain bursting open: a column of light, waves out to its edge, rings, and lightning falling on it. */
    private static void opening(IllusionerCaptainVisuals.Domain d, Vec3d chest, float amount) {
        Vec3d ground = d.origin.add(0, 0.06, 0);
        SorceryStrokes.burstOut(chest, 10, CAPTAIN, LIGHT);
        SorceryStrokes.flash(chest, WHITE, 6, 5.0F);
        SorceryStrokes.flash(chest, CAPTAIN, 16, 8.5F);
        SorceryStrokes.pillar(ground, CAPTAIN, 0);
        SorceryStrokes.pillar(ground, VIOLET, 4);
        // Its own edge rolls out over thirty ticks; the first wave rides it.
        SorceryStrokes.wave(ground, UP, LIGHT, 30, RADIUS);
        SorceryStrokes.wave(ground, UP, DEEP, 24, RADIUS * 0.6F);
        SorceryStrokes.ring(chest, UP, LIGHT, 0, 4.0F);
        SorceryStrokes.ring(chest, UP, CAPTAIN, 3, 7.0F);
        SorceryStrokes.ring(chest, UP, VIOLET, 6, 10.5F);
        for (int i = 0, bolts = Math.max(3, Math.round(8 * amount)); i < bolts; i++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU, reach = 4 + RANDOM.nextDouble() * (RADIUS * 0.75);
            Vec3d to = d.origin.add(Math.cos(angle) * reach, 0.1, Math.sin(angle) * reach);
            Vec3d from = to.add((RANDOM.nextDouble() - 0.5) * 8, 22 + RANDOM.nextDouble() * 10, (RANDOM.nextDouble() - 0.5) * 8);
            int delay = 2 + i * 2;
            SorceryStrokes.strike(from, to, i % 2 == 0 ? LIGHT : CAPTAIN, delay);
            SorceryStrokes.ring(to, UP, LIGHT, delay, 2.2F);
        }
        for (int i = 0, count = Math.round(70 * amount); i < count; i++) {
            Vec3d out = direction();
            SorceryStrokes.bit(chest, new Vec3d(out.x * 0.35, 0.25 + Math.abs(out.y) * 0.45, out.z * 0.35),
                    i % 3 == 0 ? VIOLET : i % 3 == 1 ? LIGHT : CAPTAIN, 0.018F, 26 + RANDOM.nextInt(16), i % 4 == 0 ? 2 : 1,
                    1.0F, 0.95F, RANDOM.nextInt(3) == 0 ? 14 + RANDOM.nextInt(10) : -1);
        }
        CataclysmScreenShakeClient.addShake(chest, 1.4F, RADIUS + 12, 16);
    }

    /** Stars falling through the domain while it holds, each with a ring where it lands. */
    private static void fallingStars(IllusionerCaptainVisuals.Domain d, double age, float amount) {
        if (((long) age % 3) != 0 || RANDOM.nextFloat() > amount) return;
        double angle = RANDOM.nextDouble() * MathHelper.TAU, reach = RADIUS * 0.9 * Math.sqrt(RANDOM.nextDouble());
        Vec3d to = d.origin.add(Math.cos(angle) * reach, 0.12, Math.sin(angle) * reach);
        Vec3d from = to.add((RANDOM.nextDouble() - 0.5) * 12, 16 + RANDOM.nextDouble() * 10, (RANDOM.nextDouble() - 0.5) * 12);
        int life = 12 + RANDOM.nextInt(7);
        SorceryStrokes.bit(from, to.subtract(from).multiply(1.0 / life), RANDOM.nextBoolean() ? LIGHT : WHITE, 0, life, 2, 1.0F, 1.0F, -1);
        SorceryStrokes.ring(to, UP, CAPTAIN, life, 1.1F);
    }

    /** A bow of his volley loosing: a flash, two rings thrown off ahead, and light shed along the shot. */
    private static void loosed(StarfallVolley.Bow bow, float amount) {
        Vec3d at = bow.position(), way = bow.aim().subtract(at);
        if (way.lengthSquared() < 1.0E-6) return;
        way = way.normalize();
        SorceryStrokes.flash(at, LIGHT, 3, 1.5F);
        SorceryStrokes.ring(at, way, LIGHT, 1.3F);
        SorceryStrokes.ring(at.add(way.multiply(0.8)), way, CAPTAIN, 1, 2.1F);
        for (int i = 0, count = Math.max(1, Math.round(6 * amount)); i < count; i++) {
            Vec3d drift = way.multiply(0.25 + RANDOM.nextDouble() * 0.35).add(direction().multiply(0.05));
            SorceryStrokes.bit(at, drift, i % 2 == 0 ? CAPTAIN : LIGHT, 0, 8 + RANDOM.nextInt(5), 1, 0.9F, 0.86F, -1);
        }
    }

    /** Rings racing along a fissure as it warns, and lightning up its curtain, a flash and bits when it tears. */
    private static void fissure(StarfallFissures.Path path, double seen, double age, float amount) {
        var vents = path.vents();
        if (crossed(seen, age, path.warning())) {
            for (int i = 0; i < vents.size(); i += 3)
                SorceryStrokes.ring(vents.get(i).foot().add(0, 0.05, 0), UP, i % 2 == 0 ? CAPTAIN : VIOLET, i / 3, 1.0F);
        }
        if (crossed(seen, age, path.erupt())) {
            int step = amount < 0.5F ? 5 : 3;
            for (int i = 0; i < vents.size(); i += step) {
                var vent = vents.get(i);
                Vec3d foot = vent.foot();
                int delay = i / 6;
                SorceryStrokes.strike(foot.add(0, 0.1, 0), foot.add(0, vent.height(), 0), i % 2 == 0 ? LIGHT : CAPTAIN, delay);
                if (i % (step * 2) == 0) SorceryStrokes.flash(foot.add(0, 1.0, 0), LIGHT, 4, 2.2F);
                for (int k = 0, count = Math.round(4 * amount); k < count; k++)
                    SorceryStrokes.bit(foot.add(0, 0.2, 0), new Vec3d((RANDOM.nextDouble() - 0.5) * 0.12, 0.35 + RANDOM.nextDouble() * 0.35,
                            (RANDOM.nextDouble() - 0.5) * 0.12), k % 2 == 0 ? LIGHT : VIOLET, 0.02F, 14 + RANDOM.nextInt(8), 1, 1.0F, 0.95F, -1);
            }
        }
    }

    /**
     * The domain pulled back into him: the great arrow loosed in white light first if it was cast out, then its light
     * streaming in from its shrinking edge, and a last flash, rings and a column as it is gone.
     */
    private static void recall(ClientWorld world, IllusionerCaptainVisuals.Domain d, Vec3d chest, long now, float amount) {
        double since = now - d.recalledAt;
        if (!d.released) {
            d.released = true;
            if (d.recallAge >= RELEASE - 1) {
                Vec3d bow = greatbowPosition(d.origin, d.aim), way = d.aim.subtract(bow).normalize();
                SorceryStrokes.flash(bow, WHITE, 6, 6.0F);
                SorceryStrokes.flash(bow, CAPTAIN, 12, 9.0F);
                SorceryStrokes.ring(bow, way, LIGHT, 0, 5.0F);
                SorceryStrokes.ring(bow, way, CAPTAIN, 2, 8.0F);
                SorceryStrokes.ring(bow, way, VIOLET, 4, 11.0F);
                SorceryStrokes.strike(bow, d.aim, WHITE);
                SorceryStrokes.strike(bow, d.aim, LIGHT, 2);
                for (int i = 0, count = Math.round(40 * amount); i < count; i++) {
                    Vec3d drift = way.multiply(0.6 + RANDOM.nextDouble() * 0.6).add(direction().multiply(0.18));
                    SorceryStrokes.bit(bow, drift, i % 2 == 0 ? LIGHT : CAPTAIN, 0, 10 + RANDOM.nextInt(8), i % 3 == 0 ? 2 : 1, 1.0F, 0.9F, -1);
                }
                CataclysmScreenShakeClient.addShake(bow, 1.0F, 40, 10);
            }
        }
        if (since < DOMAIN_RECALL) {
            double radius = d.radius(now);
            if (radius > 0.6) {
                int count = Math.max(1, Math.round(7 * amount));
                for (int i = 0; i < count; i++) {
                    double angle = RANDOM.nextDouble() * MathHelper.TAU;
                    Vec3d from = d.origin.add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius);
                    int life = 7 + RANDOM.nextInt(4);
                    SorceryStrokes.bit(from, chest.subtract(from).multiply(1.0 / life), i % 3 == 0 ? VIOLET : i % 3 == 1 ? LIGHT : CAPTAIN,
                            0, life, i % 4 == 0 ? 2 : 1, 0.7F, 1.0F, -1);
                }
            }
            if (((long) since % 6) == 0) SorceryStrokes.ring(chest, UP, since < 12 ? CAPTAIN : LIGHT, (float) Math.max(1.2, radius * 0.35));
        }
        if (since == DOMAIN_RECALL) {
            SorceryStrokes.flash(chest, WHITE, 5, 3.0F);
            SorceryStrokes.flash(chest, CAPTAIN, 10, 4.5F);
            SorceryStrokes.ring(chest, UP, LIGHT, 0, 3.0F);
            SorceryStrokes.ring(chest, UP, CAPTAIN, 2, 5.0F);
            SorceryStrokes.pillar(chest.subtract(0, 1.3, 0), LIGHT, 0);
            SorceryStrokes.burst(chest, LIGHT, Math.round(24 * amount), 0.25);
        }
    }

    /** His last stand opening at {@code centre}: two columns of light, its sigil, waves and rings. */
    static void lastStandBegins(Vec3d centre) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(centre) > RANGE * RANGE) return;
        float reach = (float) parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.RADIUS;
        Vec3d ground = centre.add(0, 0.06, 0);
        SorceryStrokes.pillar(ground, CAPTAIN, 0);
        SorceryStrokes.pillar(ground, VIOLET, 5);
        SorceryStrokes.sigil(ground, UP, CAPTAIN, VIOLET, 6.0F);
        SorceryStrokes.flash(centre.add(0, 1.5, 0), WHITE, 6, 5.0F);
        SorceryStrokes.wave(ground, UP, LIGHT, 30, reach);
        SorceryStrokes.ring(centre.add(0, 1.5, 0), UP, CAPTAIN, 0, 5.0F);
        SorceryStrokes.ring(centre.add(0, 1.5, 0), UP, VIOLET, 4, 9.0F);
        CataclysmScreenShakeClient.addShake(centre, 1.2F, reach + 16, 14);
    }

    /** A portal of his last stand firing at {@code aim}: a flash and a ring at its mouth, lightning on the loud ones. */
    static void lastStandShot(Vec3d mouth, Vec3d aim, boolean loud) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(mouth) > RANGE * RANGE) return;
        Vec3d way = aim.subtract(mouth);
        if (way.lengthSquared() < 1.0E-6) return;
        way = way.normalize();
        SorceryStrokes.flash(mouth, LIGHT, 3, 1.6F);
        SorceryStrokes.ring(mouth, way, CAPTAIN, 0, 2.2F);
        if (loud) {
            SorceryStrokes.strike(mouth, aim, LIGHT);
            SorceryStrokes.ring(aim.add(0, 0.06, 0), UP, LIGHT, 2, 2.4F);
        }
    }

    private static Vec3d direction() {
        for (int i = 0; i < 8; i++) {
            Vec3d v = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
            if (v.lengthSquared() > 1.0E-4) return v.normalize();
        }
        return UP;
    }
}
