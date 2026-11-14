package parzival.cataclysm.character.build.power.morphing.client.render;

/**
 * How often the transformation's dynamic light actually moved, counted for the performance report.
 *
 * <h2>Why this is its own class</h2>
 * <p>{@code MorphDynamicLights} implements an interface from LambDynamicLights, so naming it from
 * anywhere loads that interface — and with the mod absent there is nothing to load. The counters have
 * to live somewhere the profiler can read without dragging the API in behind them, and this is that
 * somewhere: plain fields, no imports, meaningless when the mod is not installed.</p>
 */
public final class MorphLightStats {

    /** Ticks the light was asked to place itself, and ticks that actually changed anything. */
    public static int ticks;
    public static int moves;

    private MorphLightStats() {
    }

    public static void reset() {
        ticks = 0;
        moves = 0;
    }
}
