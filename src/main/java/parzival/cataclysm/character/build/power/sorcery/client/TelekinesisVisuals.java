package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.style.client.ClientPowerStyles;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.character.build.power.telekinesis.TelekinesisPower;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;

/**
 * Telekinesis seen, and little of it (2026-11-06: "you shouldn't have to see a line between persons, the telekinesis
 * shouldn't be overly visual, but it should be felt... maybe the opponent affected should also have a similar glow,
 * and a sort of magic fog around them, like it's not really the object itself, but the aura of the entity you're
 * picking up"). Nothing runs between the hand and what it holds: the arm that holds glows ({@code SorceryArmGlow}),
 * what it holds glows as the arm does ({@link TelekinesisAura}), and a fog of pixels gathers round it, drifting, left
 * trailing behind it as it is swung. The rest is felt ({@code TelekinesisFeel}). Drawn with Sorcery's light and in
 * the same pass ({@link SorceryVisuals#render}).
 *
 * <ul>
 *   <li><b>Its aura</b> ({@link Aura}): anything held, hung in the air (a stun blast into it, with Sorcery) or filled
 *       with power (a bolt into it), in its holder's colours. It comes up quickly, flaring as it is taken hold of, and
 *       dies away slowly once let go. Filled with power, it crackles with Sorcery's sparks as well.</li>
 *   <li><b>The barrier</b>: a haze standing before you, rippling out from its middle.</li>
 *   <li>Its <b>moments</b> ({@link #event}): the fog drawn in, shed, blown out, torn off; Sorcery's own with it
 *       (filling it with power, setting it off, the home run) in Sorcery's light, as they were.</li>
 * </ul>
 *
 * <p>Until 2026-11-06 it was drawn far more: a stream of cubes from the hand to what was held, cubes circling it, a
 * box of light round it, a turning cube at the hand, rings round what hung in the air, pixel rings and sprays at every
 * moment.</p>
 */
public final class TelekinesisVisuals {

    private static final Random RANDOM = Random.createLocal();
    private static final Vec3d UP = new Vec3d(0.0D, 1.0D, 0.0D);
    /** The fog's pixels: two of a block's across. */
    private static final float CELL = 2.0F / 16.0F;
    /** How bright a puff of fog is at its heart: faint, so it builds up only where the fog is thick. */
    private static final float FOG = 0.14F;
    private static final int MAX_WISPS = 700;

    /** Something marked: until (client ticks), how much (bolts in it), in whose colours. */
    private record Mark(int until, int power, int colour, int colour2) {
    }

    /** How strongly something's aura shows, eased a tick at a time toward how strongly it should, in whose colours. */
    public static final class Aura {
        private float want;
        private float shown;
        private float before;
        private float flare;
        private float flareBefore;
        private int power;
        private int colour = 0xB48CFF;
        private int colour2 = 0xE0C8FF;
        /** Crackling, its holder's style having lightning ({@code SorceryVisuals.electric}); calm otherwise. */
        private boolean electric;

        /** How strongly it shows this frame: up to 1, and a little over as it flares. */
        public float strength(float tickDelta) {
            return MathHelper.lerp(tickDelta, before, shown) * (1.0F + MathHelper.lerp(tickDelta, flareBefore, flare));
        }

        public int colour() {
            return colour;
        }

        public boolean electric() {
            return electric;
        }
    }

    private static final Map<Integer, Mark> INFUSED = new HashMap<>();
    private static final Map<Integer, Mark> SUSPENDED = new HashMap<>();
    private static final Map<Integer, Aura> AURAS = new HashMap<>();

    /** A wisp of the fog, loose in the world (so it trails behind what sheds it): where, how fast, how old, how big. */
    private static final class Wisp {
        double x, y, z;
        double x1, y1, z1;
        double vx, vy, vz;
        float drag;
        float rise;
        int age;
        int life;
        float size;
        float alpha;
        float[] colour;
        int seed;
    }

    private static final ArrayDeque<Wisp> WISPS = new ArrayDeque<>();

    private TelekinesisVisuals() {
    }

    /** {@code Telekinesis.MARK}: {@code id} filled with power or hung in the air, for {@code ticks} (0: no longer). */
    public static void mark(int id, byte kind, int ticks, int power, int colour, int colour2) {
        Map<Integer, Mark> marks = kind == Telekinesis.MARK_INFUSED ? INFUSED : SUSPENDED;
        if (ticks <= 0) {
            marks.remove(id);
            return;
        }
        marks.put(id, new Mark(SorceryClient.ticks + ticks, power, colour, colour2));
    }

    public static void clear() {
        INFUSED.clear();
        SUSPENDED.clear();
        AURAS.clear();
        WISPS.clear();
    }

    static boolean busy() {
        return !TelekinesisClient.STATES.isEmpty() || !AURAS.isEmpty() || !WISPS.isEmpty();
    }

    /** {@code id}'s aura, if telekinesis has (or lately had) hold of it; for {@link TelekinesisAura}. */
    @Nullable
    public static Aura auraOf(int id) {
        return AURAS.get(id);
    }

    // -------------------------------------------------------------------------
    // Every tick
    // -------------------------------------------------------------------------

    /** From {@code TelekinesisClient}'s tick: whose aura shows, how strongly; the fog each sheds; the fog's drift. */
    public static void tick(MinecraftClient client) {
        int ticks = SorceryClient.ticks;
        INFUSED.values().removeIf(mark -> ticks > mark.until() + 2);
        SUSPENDED.values().removeIf(mark -> ticks > mark.until() + 2);
        if (client.world == null) {
            AURAS.clear();
            WISPS.clear();
            return;
        }
        if (client.isPaused()) return;

        for (Aura aura : AURAS.values()) {
            aura.want = 0.0F;
            aura.power = 0;
        }
        for (Map.Entry<Integer, TelekinesisClient.State> entry : TelekinesisClient.STATES.entrySet()) {
            TelekinesisClient.State state = entry.getValue();
            if ((state.flags & Telekinesis.HOLDING) != 0 && state.target >= 0) {
                want(state.target, 1.0F, state.colour, state.colour2, 0, SorceryVisuals.electric(entry.getKey()));
            }
        }
        // Hung in the air or filled with power: whose it is is not told, so calm.
        for (Map.Entry<Integer, Mark> entry : SUSPENDED.entrySet()) {
            Mark mark = entry.getValue();
            if (ticks <= mark.until()) want(entry.getKey(), 0.85F, mark.colour(), mark.colour2(), 0, false);
        }
        for (Map.Entry<Integer, Mark> entry : INFUSED.entrySet()) {
            Mark mark = entry.getValue();
            if (ticks <= mark.until()) want(entry.getKey(), 0.6F + 0.15F * mark.power(), mark.colour(), mark.colour2(), mark.power(), false);
        }
        for (Iterator<Map.Entry<Integer, Aura>> it = AURAS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Aura> entry = it.next();
            Aura aura = entry.getValue();
            aura.before = aura.shown;
            aura.shown += (aura.want - aura.shown) * (aura.want > aura.shown ? 0.35F : 0.08F);
            aura.flareBefore = aura.flare;
            aura.flare *= 0.82F;
            Entity entity = client.world.getEntityById(entry.getKey());
            if (entity == null || entity.isRemoved() || (aura.want <= 0.0F && aura.shown < 0.02F)) {
                it.remove();
                continue;
            }
            shed(entity, aura);
        }

        for (Iterator<Wisp> it = WISPS.iterator(); it.hasNext(); ) {
            Wisp wisp = it.next();
            if (++wisp.age >= wisp.life) {
                it.remove();
                continue;
            }
            wisp.x1 = wisp.x;
            wisp.y1 = wisp.y;
            wisp.z1 = wisp.z;
            wisp.x += wisp.vx;
            wisp.y += wisp.vy;
            wisp.z += wisp.vz;
            wisp.vx *= wisp.drag;
            wisp.vy = wisp.vy * wisp.drag + wisp.rise;
            wisp.vz *= wisp.drag;
        }
    }

    /** {@code id}'s aura to show at least {@code strength}, in these colours (crackling or not) if it is the strongest asked for. */
    private static void want(int id, float strength, int colour, int colour2, int power, boolean electric) {
        Aura aura = AURAS.get(id);
        if (aura == null) {
            aura = new Aura();
            // Taken hold of: it flares as it comes up.
            aura.flare = 0.7F;
            AURAS.put(id, aura);
        }
        aura.power = Math.max(aura.power, power);
        if (strength >= aura.want) {
            aura.want = strength;
            aura.colour = colour;
            aura.colour2 = colour2;
            aura.electric = electric;
        }
    }

    /** The fog it sheds this tick: more for something bigger, as strongly as its aura shows; and a bolt's sparks. */
    private static void shed(Entity entity, Aura aura) {
        if (aura.shown < 0.05F) return;
        double width = Math.max(0.35D, entity.getWidth());
        double height = Math.max(0.35D, entity.getHeight());
        Vec3d centre = entity.getPos().add(0.0D, height * 0.5D, 0.0D);
        float[] main = SorceryVisuals.floats(aura.colour);
        float[] accent = SorceryVisuals.floats(aura.colour2);
        float rate = aura.shown * (float) MathHelper.clamp(0.45D + width * height * 0.55D, 0.45D, 2.2D);
        int count = (int) rate + (RANDOM.nextFloat() < rate - (int) rate ? 1 : 0);
        for (int i = 0; i < count; i++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double out = width * 0.5D + 0.05D + RANDOM.nextDouble() * 0.3D;
            Vec3d at = centre.add(cos * out, (RANDOM.nextDouble() - 0.5D) * height * 1.1D, sin * out);
            // Round it, slowly, and a little out and up, as if stirred by what has hold of it.
            double swirl = 0.012D + RANDOM.nextDouble() * 0.02D;
            Vec3d velocity = new Vec3d(-sin * swirl + cos * 0.006D, 0.004D + RANDOM.nextDouble() * 0.008D, cos * swirl + sin * 0.006D);
            float size = (float) (0.16D + RANDOM.nextDouble() * 0.12D + 0.05D * Math.min(width, 2.0D));
            wisp(at, velocity, RANDOM.nextInt(3) == 0 ? accent : main, 0.96F, 0.0006F, 18 + RANDOM.nextInt(16), size,
                    Math.min(1.0F, aura.shown));
        }
        // Filled with power: Sorcery's crackling off it, more for each bolt.
        if (aura.power > 0 && RANDOM.nextInt(3) < aura.power) {
            Vec3d out = randomDirection();
            SorceryVisuals.bit(centre.add(out.multiply(width * 0.6D)), out.multiply(0.08D), RANDOM.nextBoolean() ? main : accent,
                    0.0F, 6 + RANDOM.nextInt(5), 1.0F, 1.0F, 0.88F, 3);
        }
    }

    private static void wisp(Vec3d at, Vec3d velocity, float[] colour, float drag, float rise, int life, float size, float alpha) {
        if (WISPS.size() >= MAX_WISPS) WISPS.pollFirst();
        Wisp wisp = new Wisp();
        wisp.x = wisp.x1 = at.x;
        wisp.y = wisp.y1 = at.y;
        wisp.z = wisp.z1 = at.z;
        wisp.vx = velocity.x;
        wisp.vy = velocity.y;
        wisp.vz = velocity.z;
        wisp.drag = drag;
        wisp.rise = rise;
        wisp.life = life;
        wisp.size = size;
        wisp.alpha = alpha;
        wisp.colour = colour;
        wisp.seed = RANDOM.nextInt();
        WISPS.addLast(wisp);
    }

    // -------------------------------------------------------------------------
    // Every frame
    // -------------------------------------------------------------------------

    /** From {@link SorceryVisuals#draw}: everyone's barrier, and all the fog, this frame. */
    static void draw(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time,
                     float tickDelta) {
        Vector3f side = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation);
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation);
        for (Map.Entry<Integer, TelekinesisClient.State> entry : TelekinesisClient.STATES.entrySet()) {
            TelekinesisClient.State state = entry.getValue();
            if ((state.flags & Telekinesis.BARRIER) == 0) continue;
            if (!(client.world.getEntityById(entry.getKey()) instanceof LivingEntity caster)) continue;
            float since = MathHelper.clamp((TelekinesisClient.now() + tickDelta - state.since) / 4.0F, 0.0F, 1.0F);
            barrier(client, buffer, matrix, side, up, eye, caster, state, entry.getKey(), time, tickDelta, since);
        }
        for (Wisp wisp : WISPS) {
            float age = (wisp.age + tickDelta) / wisp.life;
            if (age >= 1.0F) continue;
            // Up quickly, out slowly.
            float envelope = age < 0.2F ? age / 0.2F : 1.0F - (age - 0.2F) / 0.8F;
            envelope = envelope * envelope * (3.0F - 2.0F * envelope);
            float x = (float) (MathHelper.lerp(tickDelta, wisp.x1, wisp.x) - eye.x);
            float y = (float) (MathHelper.lerp(tickDelta, wisp.y1, wisp.y) - eye.y);
            float z = (float) (MathHelper.lerp(tickDelta, wisp.z1, wisp.z) - eye.z);
            // Never right in your eyes: your own fog, held, in first person.
            float near = MathHelper.clamp((MathHelper.sqrt(x * x + y * y + z * z) - 0.45F) / 0.9F, 0.0F, 1.0F);
            float alpha = FOG * wisp.alpha * envelope * near;
            if (alpha < 0.004F) continue;
            puff(SorceryVisuals.pick(buffer, wisp.colour), matrix, x, y, z, side, up, wisp.size * (0.75F + 0.6F * age), wisp.colour, alpha,
                    wisp.seed, time);
        }
    }

    /**
     * A puff of fog cut into pixels, facing the camera: a round blob of cells, thickest in the middle, each thinning
     * and thickening in its own time so that the fog seems to churn.
     */
    private static void puff(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z, Vector3f side, Vector3f up, float radius,
                             float[] colour, float alpha, int seed, float time) {
        int across = MathHelper.clamp(Math.round(2.0F * radius / CELL), 3, 7);
        float half = radius / across;
        Vector3f cellSide = new Vector3f(side).mul(half);
        Vector3f cellUp = new Vector3f(up).mul(half);
        for (int i = 0; i < across; i++) {
            float u = (i + 0.5F) / across * 2.0F - 1.0F;
            for (int j = 0; j < across; j++) {
                float v = (j + 0.5F) / across * 2.0F - 1.0F;
                float thick = 1.0F - (u * u + v * v);
                if (thick <= 0.0F) continue;
                float churn = 0.5F + 0.5F * MathHelper.sin(time * 0.15F + SorceryVisuals.noise(seed, i * 8 + j) * MathHelper.TAU);
                float a = alpha * thick * (0.45F + 0.55F * churn);
                SorceryVisuals.square(buffer, matrix, x + (side.x * u + up.x * v) * radius, y + (side.y * u + up.y * v) * radius,
                        z + (side.z * u + up.z * v) * radius, cellSide, cellUp, colour, a);
            }
        }
    }

    /** The barrier: a haze standing before them, rippling out from its middle; fainter seen from behind your own eyes. */
    private static void barrier(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Vector3f side, Vector3f up, Vec3d eye,
                                LivingEntity caster, TelekinesisClient.State state, int seed, float time, float tickDelta, float since) {
        Vec3d look = caster.getRotationVec(tickDelta);
        Vec3d centre = caster.getCameraPosVec(tickDelta).add(look.multiply(1.8D));
        Vec3d across = look.crossProduct(UP);
        if (across.lengthSquared() < 1.0E-4D) across = look.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        across = across.normalize();
        Vec3d over = across.crossProduct(look).normalize();
        float[] main = SorceryVisuals.floats(state.colour);
        float[] accent = SorceryVisuals.floats(state.colour2);
        float faint = SorceryVisuals.firstPerson(client, caster) ? 0.6F : 1.0F;
        float[] rings = {0.0F, 0.45F, 0.9F, 1.3F};
        for (int r = 0; r < rings.length; r++) {
            float radius = rings[r] * since;
            int count = r == 0 ? 1 : Math.round(rings[r] * 10.0F);
            float ripple = 0.5F + 0.5F * MathHelper.sin(time * 0.35F - rings[r] * 4.0F);
            for (int k = 0; k < count; k++) {
                float angle = k * MathHelper.TAU / count + time * 0.015F * (r % 2 == 0 ? 1.0F : -1.0F) + r;
                Vec3d at = centre.add(across.multiply(MathHelper.cos(angle) * radius)).add(over.multiply(MathHelper.sin(angle) * radius))
                        .subtract(eye);
                float[] colour = r == rings.length - 1 && k % 2 == 0 ? accent : main;
                puff(SorceryVisuals.pick(buffer, colour), matrix, (float) at.x, (float) at.y, (float) at.z, side, up, 0.34F, colour,
                        FOG * 1.3F * faint * since * (0.45F + 0.55F * ripple), seed * 31 + r * 7 + k, time);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Its moments
    // -------------------------------------------------------------------------

    /** {@link Telekinesis#EVENT}: a moment of someone's telekinesis; {@code power} as much as it was. */
    public static void event(int id, byte kind, Vec3d at, Vec3d way, int power, int colour, int colour2) {
        int ticks = SorceryClient.ticks;
        float[] main = SorceryVisuals.floats(colour);
        float[] accent = SorceryVisuals.floats(colour2);
        Vec3d along = way.lengthSquared() > 1.0E-6D ? way.normalize() : UP;
        switch (kind) {
            case Telekinesis.EVENT_GRAB -> {
                // The fog drawn in onto it (its aura flares as it comes up).
                for (int i = 0; i < 14; i++) {
                    Vec3d out = randomDirection();
                    wisp(at.add(out.multiply(1.3D + RANDOM.nextDouble() * 0.4D)), out.multiply(-0.1D), pick(main, accent), 0.9F, 0.0F,
                            12 + RANDOM.nextInt(5), 0.24F, 1.0F);
                }
            }
            case Telekinesis.EVENT_THROW, Telekinesis.EVENT_FLING -> {
                // Shed behind it as it goes.
                for (int i = 0; i < 8; i++) {
                    wisp(at.add(randomDirection().multiply(0.3D)), along.multiply(-0.04D).add(randomDirection().multiply(0.03D)),
                            pick(main, accent), 0.92F, 0.0005F, 16 + RANDOM.nextInt(8), 0.22F, 0.9F);
                }
            }
            case Telekinesis.EVENT_HURL -> {
                // A gust going with it.
                for (int i = 0; i < 16; i++) {
                    wisp(at.add(randomDirection().multiply(0.35D)), along.multiply(0.12D + RANDOM.nextDouble() * 0.2D)
                            .add(randomDirection().multiply(0.04D)), pick(main, accent), 0.88F, 0.0F, 14 + RANDOM.nextInt(10), 0.26F, 1.0F);
                }
            }
            case Telekinesis.EVENT_SLAM -> {
                // Driven down with it, and out.
                for (int i = 0; i < 18; i++) {
                    double angle = i * MathHelper.TAU / 18.0D;
                    wisp(at, new Vec3d(Math.cos(angle) * 0.14D, -0.12D - RANDOM.nextDouble() * 0.08D, Math.sin(angle) * 0.14D),
                            pick(main, accent), 0.88F, 0.001F, 14 + RANDOM.nextInt(8), 0.26F, 1.0F);
                }
            }
            case Telekinesis.EVENT_PUSH -> {
                // A gust rolling out ahead, widening as it goes.
                for (int i = 0; i < 30; i++) {
                    Vec3d out = along.add(randomDirection().multiply(0.45D)).normalize();
                    wisp(at.add(randomDirection().multiply(0.2D)), out.multiply(0.3D + RANDOM.nextDouble() * 0.35D), pick(main, accent),
                            0.86F, 0.0F, 12 + RANDOM.nextInt(10), 0.3F, 1.0F);
                }
            }
            case Telekinesis.EVENT_SUSPEND -> {
                // Spread round it, slowly, and left hanging there.
                for (int i = 0; i < 14; i++) {
                    double angle = i * MathHelper.TAU / 14.0D;
                    wisp(at, new Vec3d(Math.cos(angle) * 0.06D, (RANDOM.nextDouble() - 0.5D) * 0.02D, Math.sin(angle) * 0.06D),
                            pick(main, accent), 0.92F, 0.0F, 24 + RANDOM.nextInt(10), 0.26F, 1.0F);
                }
            }
            case Telekinesis.EVENT_ESCAPE -> {
                // Torn off them.
                for (int i = 0; i < 20; i++) {
                    Vec3d out = randomDirection();
                    wisp(at.add(out.multiply(0.4D)), out.multiply(0.18D), pick(main, accent), 0.88F, 0.0F, 12 + RANDOM.nextInt(8), 0.26F, 1.0F);
                }
            }
            // Sorcery's own, in its light.
            case Telekinesis.EVENT_INFUSE -> {
                // The bolt's power drawn into it: bits rushing in, a ring, more for each bolt.
                SorceryVisuals.shock(at, UP, colour, ticks, 0.9F + 0.3F * power);
                for (int i = 0; i < 12 + 8 * power; i++) {
                    Vec3d out = randomDirection().multiply(1.2D);
                    SorceryVisuals.bit(at.add(out), out.multiply(-0.16D), i % 2 == 0 ? accent : main, 0.0F, 7, 1.0F, 1.0F, 0.9F, 4);
                }
            }
            case Telekinesis.EVENT_DETONATE -> {
                float size = 1.4F + 0.5F * power;
                SorceryVisuals.flash(at, colour, 6, size);
                SorceryVisuals.shock(at, UP, colour, ticks, size * 1.4F);
                SorceryVisuals.shock(at, UP, colour2, ticks + 1, size);
                SorceryVisuals.shock(at, randomDirection(), colour, ticks + 2, size * 0.9F);
                // A sigil, if their style has sigils (not plainly: 2026-12-07).
                if (ClientPowerStyles.of(TelekinesisPower.INSTANCE, id).sigils()) SorceryVisuals.sigil(at, UP, colour, colour2, size);
                for (int i = 0; i < 30 + 20 * power; i++) {
                    Vec3d out = randomDirection();
                    SorceryVisuals.bit(at.add(out.multiply(0.2D)), out.multiply(0.3D + RANDOM.nextDouble() * 0.4D * power).add(0.0D, 0.1D, 0.0D),
                            i % 3 == 0 ? accent : main, 0.02F, 8 + RANDOM.nextInt(10), i % 4 == 0 ? 2.0F : 1.0F, 1.0F, 0.92F, -1);
                }
            }
            case Telekinesis.EVENT_BATTER -> {
                SorceryVisuals.shock(at, along, colour, ticks, 1.6F);
                SorceryVisuals.shock(at.add(along.multiply(0.8D)), along, colour2, ticks + 1, 1.1F);
                for (int i = 0; i < 34; i++) {
                    SorceryVisuals.bit(at.add(randomDirection().multiply(0.3D)), along.multiply(0.7D + RANDOM.nextDouble() * 0.6D)
                            .add(randomDirection().multiply(0.12D)), i % 3 == 0 ? accent : main, 0.0F, 6 + RANDOM.nextInt(6), i % 4 == 0 ? 2.0F : 1.0F,
                            1.0F, 0.9F, -1);
                }
            }
            default -> { }
        }
    }

    /** One colour or the other, the main more often. */
    private static float[] pick(float[] main, float[] accent) {
        return RANDOM.nextInt(3) == 0 ? accent : main;
    }

    private static Vec3d randomDirection() {
        Vec3d direction = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
        return direction.lengthSquared() < 1.0E-6D ? UP : direction.normalize();
    }
}
