package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;

/**
 * The shape of the transformation edge — a curl around the body rather than a level cut.
 *
 * <h2>The shape belongs to the rim, not to the space</h2>
 * <p>The first version bent the <em>space</em>: every vertex reported its height minus an offset at
 * its own position, and every plane cut through that warped height. Simple, and it forced both rims
 * to be the same curve, because a vertex carries one height and both rims test it. Now each rim owns
 * its shape — a {@link Rim} with its own phase and its own lead — and a vertex carries its position
 * and the angle it sits at. The offset is worked out per plane at the moment the plane is tested, so
 * the two rims can differ, and parts of one rim can run ahead of the rest of it.</p>
 *
 * <h2>One function, two consumers, or the glow comes off the cut</h2>
 * <p>The edge exists twice: {@link FormClipVertexConsumer} decides which form a piece of geometry
 * belongs to, and {@link BandVertexConsumer} lights the seam between them. They are separate passes
 * and neither can see the other, so the only thing keeping the light on the join is that both ask the
 * <b>same</b> question of the same numbers. That is why this is a value built once by the renderer and
 * handed to both, rather than a config each of them reads.</p>
 *
 * <h2>Sampled once per rim, not computed per vertex</h2>
 * <p>The shape is four sines and the thickness a fifth, and the first version evaluated all of them
 * — plus an {@code atan2} — for every vertex of every cell of every face a rim crossed, on every
 * plane, on both walks. That is thousands of trigonometric calls per frame doing the same sums at
 * nearly the same angles. A rim now carries its shape as a table of a thousand samples around the
 * body, built when the rim is (once per frame, a few microseconds), and a lookup is an add and a
 * mask. The lead is the one part that changes with the travel, so it is kept as its own table and
 * scaled at lookup time. The angle itself comes from {@link MathHelper#atan2}, which is a table too.</p>
 *
 * <h2>Faces have to be cut up first, or the curve is a slash</h2>
 * <p>A Minecraft model is made of enormous faces — the whole front of the torso is one quad — and a
 * sine sampled at two corners is a straight line. {@link #cellsAlong} says how many pieces an edge
 * needs so the curve survives it; both consumers cut their faces to that count before placing each
 * corner. Skipped when the amplitude is zero, so the straight edge costs nothing it did not already.</p>
 *
 * <h2>Pixelated, or smooth — and how coarse either one is</h2>
 * <p>Pixelated snaps the offset to whole rim pixels and gives every cell one flat cut at its centre
 * angle, with cells one rim pixel wide — so the edge steps from row to row like a line drawn in a
 * texture. The pixel is the config's, not the skin's: {@code pixelRatio} is how many of them make a
 * block, eight by default, which is twice the size of a skin's own pixels and reads as a deliberately
 * chunky line rather than a blurred one. Smooth interpolates across each cell and cuts cells by angle
 * instead, and comes out as a curve with no corners in it.</p>
 *
 * <p><b>A pixelated cell is always cut once, at its centre angle.</b> That is not a separate choice
 * from being pixelated — it is what being pixelated means, and the earlier setting that pretended
 * otherwise only ever did anything while {@code pixel} was already true. One angle per cell is also
 * where most of the mode's speed comes from: one lookup and one offset for four corners, and a cell
 * that no plane passes through can then be placed whole rather than clipped.</p>
 *
 * <h2>Smoothness is one number, and it is the cost</h2>
 * <p>How finely a face is cut decides how many pieces are clipped, lit and drawn, and that is the
 * effect's dominant cost. {@code smoothness} is that count directly — pieces per crest in smooth mode,
 * the ceiling on pixel cells per face edge in pixelated mode — so it means the same thing in both and
 * the cost rises with it in both. Eight is the default and about where the eye stops finding corners
 * on a body-sized model; one is a single flat cut per face, which is very cheap and very blocky.</p>
 *
 * <h2>Whole waves only</h2>
 * <p>The offset is a function of the angle around the vertical axis, and an angle wraps. Only a whole
 * number of crests meets itself at the wrap; a fractional one leaves a step there, and a step in the
 * height function is a tear running straight up the body.</p>
 *
 * @param amplitude          how far the edge strays from level, in blocks; zero is the straight line
 * @param waves              crests in one turn around the body, whole numbers only
 * @param detail             how much of the faster, out-of-step waves is mixed in
 * @param pixel              step in whole rim pixels rather than curving smoothly
 * @param speedVariation     how far ahead the fastest part of a rim runs, as a fraction of travel
 * @param thicknessVariation how much the band's thickness varies around the body
 * @param texel              one rim pixel, in blocks — the grid the pixelated edge steps on
 * @param thickness          how tall the lit line is, in blocks
 * @param rim                whether the lit line is drawn at all; the cut happens regardless
 * @param smoothness         how many pieces a face is cut into: the quality-against-cost dial
 */
public record MorphSway(float amplitude, int waves, float detail, boolean pixel,
                        float speedVariation, float thicknessVariation,
                        float texel, float thickness, boolean rim, int smoothness,
                        float jagged, float scatter, MorphSwayConfig.Style style, float[] tint, float[] edge) {

    /**
     * One rim's own character, with its shape already sampled around the body.
     *
     * @param phase    where around the body this rim's crests sit, so the two rims are not copies
     * @param lead     how far its fastest parts are ahead by now, in blocks — grows with the travel,
     *                 so it reads as some parts <em>moving</em> faster rather than merely sitting higher
     * @param variant  how far the faster harmonics are pushed out of step, which is what makes one
     *                 transformation's silhouette a different silhouette rather than the same one turned
     * @param shape    the three harmonics summed, per sample angle, in blocks; null for the level cut
     * @param leadWave the lead's two lobes per sample angle, unit height, scaled by {@code lead} on use
     * @param thick    thickness multiplier per sample angle, already snapped for pixel mode
     */
    public record Rim(float phase, float lead, float variant,
                      float[] shape, float[] leadWave, float[] thick,
                      float[] shapeLow, float[] shapeHigh, float[] leadLow, float[] leadHigh) {

        /** No shape at all: the level cut. */
        public static final Rim FLAT =
                new Rim(0.0F, 0.0F, 0.0F, null, null, null, null, null, null, null);
    }

    /** Samples around the body per rim. A power of two, so the lookup wraps with a mask. */
    private static final int SAMPLES = 1024;
    private static final int SAMPLE_MASK = SAMPLES - 1;

    /**
     * Samples grouped into buckets, each carrying the lowest and highest offset within it.
     *
     * <p>This is what lets a face be judged against where the rim actually is beside it, rather than
     * against how far the rim strays anywhere. Sixteen samples to a bucket is finer than any face on a
     * player is wide, so the answer is tight, and a face spanning a few buckets is a scan of a few
     * floats — cheaper than the subdivision it avoids by an enormous margin.</p>
     */
    private static final int BUCKETS = 64;
    private static final int PER_BUCKET = SAMPLES / BUCKETS;

    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float SAMPLES_PER_RADIAN = SAMPLES / TWO_PI;

    /** Read once per frame by the renderer and handed to every pass — see the note on agreement. */
    public static MorphSway current() {
        return of(MorphSwayConfig.style(MorphSwayConfig.MISCHIEF));
    }

    /** The sway of the look {@code transition} is drawn as: mischief, chaos, or whatever was sent. */
    /** The sway of the look {@code transition} is drawn as, its line in the changer's colours if they have them. */
    public static MorphSway of(MorphTransition transition) {
        MorphSway sway = of(MorphSwayConfig.style(transition.style()));
        if (transition.primary() < 0 || transition.secondary() < 0) return sway;
        return new MorphSway(sway.amplitude, sway.waves, sway.detail, sway.pixel, sway.speedVariation, sway.thicknessVariation,
                sway.texel, sway.thickness, sway.rim, sway.smoothness, sway.jagged, sway.scatter, sway.style,
                MorphSwayConfig.rgb(transition.primary()), MorphSwayConfig.rgb(transition.secondary()));
    }

    public static MorphSway of(MorphSwayConfig.Style config) {
        float texel = 1.0F / config.pixelRatio;
        return new MorphSway(config.amplitude, config.waves, config.detail, config.pixel,
                config.speedVariation, config.thicknessVariation,
                texel, config.lineThickness * texel, config.rim, config.smoothness, config.jagged,
                config.scatter, config, config.rimRgb(), config.rimEdgeRgb());
    }

    /**
     * The seed a change's shape is drawn from right now. A look that re-rolls ({@code rerollTicks})
     * mixes in which roll this is, so the edge lurches into a new shape on the same ticks for every
     * viewer; any other look keeps the change's own seed throughout.
     */
    public static int seedAt(MorphTransition transition) {
        int every = MorphSwayConfig.style(transition.style()).rerollTicks;
        return every <= 0 ? transition.seed() : hash(transition.seed(), transition.ticks() / every);
    }

    /**
     * How much of the glow a stuttering look lets through this tick, between one minus its
     * {@code flicker} and 1; always 1 for a steady look. Per tick and from the seed, so the body, the
     * arm, the rays and the light all stutter together, and every viewer sees the same stutter.
     */
    public static float flicker(MorphTransition transition) {
        float flicker = MorphSwayConfig.style(transition.style()).flicker;
        if (flicker <= 0.0F) return 1.0F;
        return 1.0F - flicker * unit(hash(transition.seed() ^ 0x5F3759DF, transition.ticks()));
    }

    private static int hash(int a, int b) {
        int h = a * 0x9E3779B9 + b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return h;
    }

    private static float unit(int hash) {
        return (hash & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /**
     * The same shape, sized for something smaller than a body.
     *
     * <p>Amplitude is in blocks, and a body is 1.8 of them while a first-person arm is 0.75 — so the
     * curl that reads as a gentle wave across a torso is nearly two and a half times as strong across
     * an arm, which is what made the first-person edge look like a different effect. The line's
     * thickness scales with it for the same reason; the pixel grid does not, because a pixel that is
     * not a whole fraction of a block no longer lands on anything.</p>
     */
    public MorphSway scaled(float factor) {
        return new MorphSway(amplitude * factor, waves, detail, pixel,
                speedVariation, thicknessVariation, texel, thickness * factor, rim, smoothness, jagged,
                scatter * factor, style, tint, edge);
    }

    /** Whether there is any curve at all. The guard every sway-only path sits behind. */
    public boolean isOn() {
        return amplitude > 0.0F;
    }

    /**
     * The lower rim: crests where this transformation's seed puts them, fast parts running
     * <em>down</em> ahead.
     */
    public Rim lower(float span, int seed) {
        return rim(rotation(seed), -span * speedVariation, variant(seed));
    }

    /**
     * The upper rim: crests a quarter of a crest round from the lower's, fast parts running up.
     *
     * <p>A quarter rather than a half, on purpose. Half a crest round is the same curve upside down,
     * which still reads as a copy — just a mirrored one. A quarter is where a sine and a cosine
     * disagree most, and with the harmonics' own fixed phases on top of it the two rims stop sharing
     * a silhouette at all.</p>
     */
    public Rim upper(float span, int seed) {
        // Its own variant as well as its own quarter-crest offset, so the two rims of one change
        // differ in shape and not only in where that shape sits.
        return rim(rotation(seed) + PI / (2.0F * waves), span * speedVariation, variant(seed * 31 + 7));
    }

    /**
     * Builds a rim by sampling its shape once around the body.
     *
     * <p>Three harmonics, all whole multiples of the base count so all three close at the wrap. One
     * clean sine reads as a wobble in a pipe; the faster two, out of step with it and with each other,
     * are what make the line look drawn rather than turned. Normalised by what the three can reach
     * together, so {@code detail} changes the character of the shape without also making it bigger.</p>
     *
     * <p>The lead is kept apart: two lobes, so the front and back of a body arrive before its sides
     * do, or the reverse for the other rim. It is proportional to the travel so far, which is the
     * difference between a part that is <em>higher</em> and a part that is <em>faster</em> — and the
     * travel changes every frame, so the lobes are stored at unit height and scaled on lookup.</p>
     */
    private Rim rim(float phase, float lead, float variant) {
        if (amplitude <= 0.0F) return Rim.FLAT;

        // The lead is the only part of a rim that moves frame to frame, and it is applied on lookup;
        // everything sampled here is fixed for the life of a transformation. So the tables are kept,
        // keyed on what they depend on, rather than rebuilt at twelve kilobytes a rim a frame.
        TableKey key = new TableKey(this, phase, variant);
        float[][] tables = TABLES.get(key);
        if (tables == null) {
            if (TABLES.size() >= MAX_TABLES) TABLES.clear();
            tables = sample(phase, variant);
            TABLES.put(key, tables);
        }

        return new Rim(phase, lead, variant, tables[0], tables[1], tables[2],
                tables[3], tables[4], tables[5], tables[6]);
    }

    private record TableKey(MorphSway sway, float phase, float variant) {
    }

    /** A handful of transformations' worth; cleared wholesale when it fills, since rebuilding is cheap. */
    private static final int MAX_TABLES = 64;
    private static final java.util.Map<TableKey, float[][]> TABLES =
            new java.util.concurrent.ConcurrentHashMap<>();

    private float[][] sample(float phase, float variant) {
        float[] shape = new float[SAMPLES];
        float[] leadWave = new float[SAMPLES];
        float[] thick = new float[SAMPLES];
        float[] shapeLow = new float[BUCKETS];
        float[] shapeHigh = new float[BUCKETS];
        float[] leadLow = new float[BUCKETS];
        float[] leadHigh = new float[BUCKETS];
        java.util.Arrays.fill(shapeLow, Float.MAX_VALUE);
        java.util.Arrays.fill(shapeHigh, -Float.MAX_VALUE);
        java.util.Arrays.fill(leadLow, Float.MAX_VALUE);
        java.util.Arrays.fill(leadHigh, -Float.MAX_VALUE);
        float norm = amplitude / (1.0F + detail * 1.35F);

        for (int i = 0; i < SAMPLES; i++) {
            float a = i / SAMPLES_PER_RADIAN - PI + phase;

            // The fixed offsets are what keep the harmonics from all cresting together; the variant
            // moves them, which changes the silhouette rather than merely turning it.
            float primary = MathHelper.sin(a * waves);
            float secondary = MathHelper.sin(a * waves * 2.0F + 1.7F + variant) * detail;
            float tertiary = MathHelper.sin(a * waves * 3.0F + 0.6F + variant * 1.7F) * detail * 0.35F;
            shape[i] = norm * (primary + secondary + tertiary);
            if (jagged > 0.0F) {
                shape[i] = shape[i] * (1.0F - jagged) + amplitude * jagged * spike(a, variant);
            }

            leadWave[i] = MathHelper.sin(2.0F * a + 0.4F);

            // In pixel mode the thickness moves in halves of the line's own height: a half makes a
            // two-row line one row, one and a half makes it three, and anything between would be a
            // row that is partly lit, which is not a thing a pixel can be.
            float factor = 1.0F + thicknessVariation * MathHelper.sin(3.0F * a + 0.9F);
            thick[i] = thicknessVariation <= 0.0F
                    ? 1.0F
                    : pixel ? Math.max(0.5F, Math.round(factor * 2.0F) / 2.0F) : factor;

            // Each bucket keeps the extremes of the samples inside it. Neighbouring buckets are not
            // joined up, so a range that ends mid-bucket is answered slightly wide — which is the safe
            // direction: too wide subdivides a face that need not have been, too narrow drops geometry.
            int b = i / PER_BUCKET;
            shapeLow[b] = Math.min(shapeLow[b], shape[i]);
            shapeHigh[b] = Math.max(shapeHigh[b], shape[i]);
            leadLow[b] = Math.min(leadLow[b], leadWave[i]);
            leadHigh[b] = Math.max(leadHigh[b], leadWave[i]);
        }

        return new float[][] {shape, leadWave, thick, shapeLow, shapeHigh, leadLow, leadHigh};
    }

    /**
     * Where this transformation's crests sit, from its seed.
     *
     * <p>Wrapped to a single crest, because a rotation of one whole crest is no rotation at all — the
     * shape repeats — and spreading the seed over the range that actually varies is what stops half
     * the possible values looking identical to the other half.</p>
     */
    /**
     * A torn edge, -1 to 1: points round the body at uneven heights, alternately up and down, joined by
     * straight lines, so it comes out as spikes rather than swells. From the variant, so every change,
     * and every re-roll of one, tears differently.
     */
    private float spike(float angle, float variant) {
        // Even, so up and down alternate the whole way round and meet themselves where the angle wraps.
        int points = Math.max(6, waves * 4);
        float around = angle / TWO_PI;
        around -= (float) Math.floor(around);
        float at = around * points;
        int k = (int) at;
        float along = at - k;
        int seed = Float.floatToIntBits(variant);
        float from = peak(seed, k % points);
        float to = peak(seed, (k + 1) % points);
        return from + (to - from) * along;
    }

    private static float peak(int seed, int point) {
        float height = 0.25F + 0.75F * unit(hash(seed, point));
        return (point & 1) == 0 ? height : -height;
    }

    private float rotation(int seed) {
        return (seed & 0xFFFF) / 65535.0F * (TWO_PI / waves);
    }

    /** How far out of step this transformation pushes the faster harmonics, from its seed. */
    private float variant(int seed) {
        return ((seed >>> 16) & 0xFFFF) / 65535.0F * TWO_PI;
    }

    /**
     * The furthest this rim's shape can move any vertex, in blocks.
     *
     * <p>Used to widen a bound rather than to draw anything: a face can be dropped or kept whole only
     * if that holds for <em>every</em> point on it, and a corner's own offset says nothing about the
     * middle of a face that crosses a crest. The three harmonics are normalised to reach exactly
     * {@code amplitude} between them, the lead adds its own, and pixel snapping can round up by half a
     * texel — a whole one here, because a bound that is slightly too generous costs a little work and
     * a bound that is slightly too tight drops geometry that should have drawn.</p>
     */
    public float maxOffset(Rim rim) {
        if (amplitude <= 0.0F) return 0.0F;
        return amplitude + Math.abs(rim.lead()) + texel + pixelScatter();
    }

    /** How far a pixel may flip early or late: the look's scatter, when it is pixelated. */
    private float pixelScatter() {
        return pixel ? scatter : 0.0F;
    }

    /**
     * Where one pixel of the body flips, as an extra offset on the rim: a random height within the
     * look's scatter, from which pixel this is (its cell's centre, on the rim's own pixel grid) and the
     * rim's variant. The clipper and the band both ask with the cell's centre, so they agree pixel for
     * pixel; the departing and the arriving form ask about the same spot of the body, so its pixels
     * swap rather than leaving a hole; and a re-roll, a new variant, shuffles them all.
     */
    public float scatterAt(float x, float y, float z, Rim rim) {
        float scatter = pixelScatter();
        if (scatter <= 0.0F) return 0.0F;
        int cell = hash(hash(hash(Float.floatToIntBits(rim.variant()),
                MathHelper.floor(x / texel)), MathHelper.floor(y / texel)), MathHelper.floor(z / texel));
        return (unit(cell) * 2.0F - 1.0F) * scatter;
    }

    /** Angle around the body of a point, the argument every shape takes. */
    public static float angleOf(float x, float z) {
        return (float) MathHelper.atan2(z, x);
    }

    /** Which sample an angle falls in. Angles arrive in the half-turn range atan2 gives. */
    private static int sample(float angle) {
        return (int) ((angle + PI) * SAMPLES_PER_RADIAN) & SAMPLE_MASK;
    }

    /**
     * The lowest and highest this rim sits over a stretch of angle, into {@code out[0]} and
     * {@code out[1]}.
     *
     * <h2>What this replaces, and why it is most of the effect's cost</h2>
     * <p>A face is cut into pieces only if a rim can cross it, and the test used to be the face's
     * height range against {@link #maxOffset} — how far the rim strays <em>anywhere</em> around the
     * body. At an amplitude of 0.2 that is a band about three quarters of a block deep around each
     * rim, and nearly every face on a player falls inside one, so nearly every face was subdivided,
     * clipped and lit. But a rim is only high on one side of the body; beside any particular face it
     * sits within a much narrower range, and this answers with that range.</p>
     *
     * <p>Faces spanning more than half a turn are the ones wrapping the vertical axis. Rather than
     * unwrap them, they get the old whole-body bound — there are a handful, and they would hit the
     * subdivision ceiling anyway.</p>
     */
    public void offsetRange(float angleA, float angleB, Rim rim, float[] out) {
        float[] low = rim.shapeLow();

        if (low == null) {
            out[0] = -pixelScatter();
            out[1] = pixelScatter();
            return;
        }

        float lo = Math.min(angleA, angleB);
        float hi = Math.max(angleA, angleB);

        if (hi - lo > PI) {
            float bound = maxOffset(rim);
            out[0] = -bound;
            out[1] = bound;
            return;
        }

        float[] high = rim.shapeHigh();
        float[] leadLow = rim.leadLow();
        float[] leadHigh = rim.leadHigh();
        float lead = rim.lead();

        int first = bucket(lo);
        int last = bucket(hi);
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;

        for (int b = first; b <= last; b++) {
            // The lead's sign decides which end of its lobe is the low one.
            float leadA = lead * leadLow[b];
            float leadB = lead * leadHigh[b];
            min = Math.min(min, low[b] + Math.min(leadA, leadB));
            max = Math.max(max, high[b] + Math.max(leadA, leadB));
        }

        if (pixel) {
            // Snapping can carry a vertex half a pixel further than the samples say, and a scattering
            // look's pixels flip anywhere within its scatter of the rim.
            min -= texel * 0.5F + scatter;
            max += texel * 0.5F + scatter;
        }

        out[0] = min;
        out[1] = max;
    }

    private static int bucket(float angle) {
        int index = (int) ((angle + PI) * SAMPLES_PER_RADIAN);
        return Math.max(0, Math.min(BUCKETS - 1, index / PER_BUCKET));
    }

    /** How far this rim sits above level at this angle, in blocks. */
    public float offsetAt(float angle, Rim rim) {
        float[] shape = rim.shape();
        if (shape == null) return 0.0F;

        int i = sample(angle);
        float offset = shape[i] + rim.lead() * rim.leadWave()[i];
        return pixel ? Math.round(offset / texel) * texel : offset;
    }

    /** How thick this rim's band is at this angle, as a multiple of its usual thickness. */
    public float thicknessAt(float angle, Rim rim) {
        float[] thick = rim.thick();
        return thick == null ? 1.0F : thick[sample(angle)];
    }

    /**
     * How many pieces the edge between two points needs, for the curve across it to look right.
     *
     * <p><b>Pixel mode</b> cuts one cell per rim pixel of length, up to {@code smoothness} of them —
     * but only along an edge that actually crosses some angle. A vertical edge crosses none, so the
     * shape does not change along it, and one row is enough; that is what keeps a torso face a handful
     * of cells wide rather than a grid of them.</p>
     *
     * <p><b>Smooth mode</b> cuts by angle instead: a long edge running straight out from the axis
     * crosses no angle and needs one piece, and a short one skimming past the axis crosses a great
     * deal and needs many. The difference is wrapped to a half-turn either way, which under-counts a
     * face spanning more than that — only faces straddling the axis do, and those hit the ceiling
     * regardless.</p>
     */
    public int cellsAlong(float x0, float y0, float z0, float x1, float y1, float z1) {
        if (amplitude <= 0.0F) return 1;

        float span = angleOf(x1, z1) - angleOf(x0, z0);
        span -= TWO_PI * Math.round(span / TWO_PI);

        if (pixel) {
            // An edge running straight up the body has one angle all along it, so one offset, and
            // needs no cutting. Unless the look scatters: then every pixel up it flips at its own
            // height, and each row has to be a cell of its own.
            if (Math.abs(span) < 0.02F && pixelScatter() <= 0.0F) return 1;

            float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            int cells = Math.round(length / texel);
            return Math.max(1, Math.min(smoothness, cells));
        }

        float perWave = TWO_PI / waves;
        int pieces = (int) Math.ceil(Math.abs(span) / perWave * smoothness);

        // The per-crest count is also the per-axis ceiling: a face spanning more than one crest is a
        // face straddling the axis, and cutting it finer than a whole crest's worth buys nothing.
        return Math.max(1, Math.min(smoothness, pieces));
    }
}
