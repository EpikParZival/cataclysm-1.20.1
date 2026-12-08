package parzival.cataclysm.character.build.power.sorcery.client;

import net.minecraft.util.math.Vec3d;

/**
 * Sorcery's look, for anything else made of its kind of magic to draw in (2026-12-08: "could you rewrite the vfx so
 * that it fits the style for the current powers, cause what the illagers can do is mostly based off of the Sorcery
 * system"): the raid captains' bolts, bursts and wards. Each is drawn by {@link SorceryVisuals} with Sorcery's own,
 * in the colours given: a flash of light, a ring thrown off, a wave rolling out, a jagged strike, and the bits, the
 * pixels of light with a streak behind them that every Sorcery spark is.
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
        SorceryVisuals.strike(from, to, colour, SorceryClient.ticks);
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
