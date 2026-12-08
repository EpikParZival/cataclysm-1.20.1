package parzival.cataclysm.character.build.power.sorcery.client;

import net.minecraft.util.math.Vec3d;

/**
 * Sorcery's look, for anything else made of its kind of magic to draw in (2026-12-08: "could you rewrite the vfx so
 * that it fits the style for the current powers, cause what the illagers can do is mostly based off of the Sorcery
 * system"): the raid captains' bolts, bursts and wards. Each is drawn by {@link SorceryVisuals} with Sorcery's own,
 * in the colours given: a flash of light, a ring thrown off, a wave rolling out, a jagged strike, and the bits, the
 * pixels of light with a streak behind them that every Sorcery spark is. And the bigger ones (2026-12-08: "U can take
 * all visuals further make it awsome"): a column of light, a sigil, a burst flung out in a ball, a slam on the ground,
 * a firework, and the rings of a stun.
 */
public final class SorceryStrokes {

    private SorceryStrokes() {
    }

    /** A flash of light at {@code at}, {@code length} ticks long, {@code size} blocks across. */
    public static void flash(Vec3d at, int colour, int length, float size) {
        SorceryVisuals.flash(at, colour, length, size);
    }

    /** A ring of light thrown off at {@code at}, facing {@code normal}, {@code size} across. */
    public static void ring(Vec3d at, Vec3d normal, int colour, float size) {
        ring(at, normal, colour, 0, size);
    }

    /** {@link #ring(Vec3d, Vec3d, int, float)}, {@code delay} ticks from now. */
    public static void ring(Vec3d at, Vec3d normal, int colour, int delay, float size) {
        SorceryVisuals.shock(at, unit(normal), colour, SorceryClient.ticks + delay, size);
    }

    /** A wave of light rolling out from {@code at} across the plane facing {@code normal}, out to {@code reach}. */
    public static void wave(Vec3d at, Vec3d normal, int colour, float length, float reach) {
        SorceryVisuals.wave(at, unit(normal), colour, SorceryClient.ticks, length, reach);
    }

    /** Jagged bolts of lightning from {@code from} to {@code to}, a moment long. */
    public static void strike(Vec3d from, Vec3d to, int colour) {
        strike(from, to, colour, 0);
    }

    /** {@link #strike(Vec3d, Vec3d, int)}, {@code delay} ticks from now. */
    public static void strike(Vec3d from, Vec3d to, int colour, int delay) {
        SorceryVisuals.strike(from, to, colour, SorceryClient.ticks + delay);
    }

    /** A column of light shooting up from {@code at}, some thirty blocks, {@code delay} ticks from now. */
    public static void pillar(Vec3d at, int colour, int delay) {
        SorceryVisuals.pillar(at, colour, SorceryClient.ticks + delay);
    }

    /** A sigil drawn at {@code at}, facing {@code normal}, {@code size} across, its bits spinning off it. */
    public static void sigil(Vec3d at, Vec3d normal, int colour, int colour2, float size) {
        SorceryVisuals.sigil(at, normal, colour, colour2, size);
    }

    /** A burst flung out from {@code centre} in a ball, a wave on the ground and one facing the view, out to {@code reach}. */
    public static void burstOut(Vec3d centre, float reach, int colour, int colour2) {
        SorceryVisuals.burstOut(centre, reach, colour, colour2);
    }

    /** A slam on the ground at {@code feet}: waves, a flash, bits and the ground itself thrown up, out to {@code reach}. */
    public static void slam(Vec3d feet, float reach, int fallen, int colour, int colour2) {
        SorceryVisuals.smashLand(net.minecraft.client.MinecraftClient.getInstance(), feet, reach, fallen, colour, colour2);
    }

    /** A firework of light at {@code at}, {@code size} from 0 to 1, in {@code colours} (up to four). */
    public static void firework(Vec3d at, float size, int... colours) {
        SorceryVisuals.fireworkShow(at, size, colours);
    }

    /** Sorcery's stun on {@code entity}: a flash, bits, and the rings round them for {@code ticks}. */
    public static void stunned(net.minecraft.entity.Entity entity, int colour, int colour2, int ticks) {
        SorceryVisuals.stunned(entity, colour, colour2, ticks);
    }

    /** {@code count} bits thrown out from {@code at}, arcing and falling. */
    public static void burst(Vec3d at, int colour, int count, double speed) {
        SorceryVisuals.burst(at, colour, count, speed);
    }

    /**
     * One bit: a pixel of light, {@code size} pixels across, moving at {@code velocity} a tick and slowed by
     * {@code drag} (-1 for the usual), falling by {@code gravity}, white-hot by {@code heat} at first, gone after
     * {@code life} ticks; crackling at tick {@code crackleAt} of it (-1 never).
     */
    public static void bit(Vec3d at, Vec3d velocity, int colour, float gravity, int life, float size, float heat,
                           float drag, int crackleAt) {
        SorceryVisuals.bit(at, velocity, rgb(colour), gravity, life, size, heat, drag, crackleAt);
    }

    private static float[] rgb(int colour) {
        return new float[] {(colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F};
    }

    private static Vec3d unit(Vec3d normal) {
        return normal.lengthSquared() > 1.0E-6D ? normal.normalize() : new Vec3d(0.0D, 1.0D, 0.0D);
    }
}
