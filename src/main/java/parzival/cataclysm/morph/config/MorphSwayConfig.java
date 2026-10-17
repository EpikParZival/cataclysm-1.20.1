package parzival.cataclysm.morph.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import net.fabricmc.loader.api.FabricLoader;

/**
 * How much the transformation edge wanders instead of running dead level.
 *
 * <p>Off by default. An amplitude of zero is the straight line the effect has always drawn, and it is
 * the value every existing world keeps until somebody deliberately turns it up — so nothing anybody is
 * already used to changes on its own.</p>
 *
 * <p>Same shape as {@code HurlingConfig}: a JSON file under {@code config/cataclysm}, written back with
 * its defaults on first run, and re-read a couple of seconds after it is edited so the number can be
 * tuned with the game open. That last part matters more than usual here, because the right amplitude
 * is not a thing anybody can work out on paper — it is a thing you turn until it looks right.</p>
 */
public final class MorphSwayConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("cataclysm/morph_sway.json");

    private static final long FILE_CHECK_INTERVAL_MILLIS = 2000L;

    private static MorphSwayConfig INSTANCE;
    private static long lastKnownModifiedMillis = -1L;
    private static long nextFileCheckMillis = 0L;

    public int configVersion = 13;

    /**
     * How far the edge strays from level, in blocks, at its furthest.
     *
     * <p>Zero is a straight line. A player is 1.8 blocks tall, so a tenth of a block is a shape you
     * notice and half a block is a pronounced curl around the body.</p>
     */
    public float amplitude = 0.0F;

    /**
     * How many crests the edge makes going once around the body.
     *
     * <p><b>Whole numbers only, and that is not a preference.</b> The wave is a function of the angle
     * around the vertical axis, which wraps at half a turn either side of due north. A fractional count
     * does not meet itself there, and the mismatch shows as a seam running straight up the body — a
     * visible tear in exactly the place a transformation draws the eye.</p>
     */
    public int waves = 3;

    /**
     * How much of the shape comes from a second, faster wave laid over the first.
     *
     * <p>One clean sine reads as machined. A second at twice the rate and a fraction of the size, out
     * of step with it, is what stops the edge looking like a wobble in a pipe and starts it looking
     * like something alive is doing it.</p>
     */
    public float detail = 0.5F;

    /**
     * Pixelated or smooth.
     *
     * <p>Pixelated snaps the edge to whole model pixels and steps it from row to row exactly where
     * the skin's own pixels do, like a line drawn in the texture. Smooth interpolates across each
     * piece of a face and comes out as a curve with no corners in it. Pixelated by default, because
     * it is the one that looks like it belongs in this game.</p>
     */
    public boolean pixel = true;

    /**
     * How far the fastest part of a rim runs ahead of the slowest, as a fraction of how far the rim
     * has travelled.
     *
     * <p>Grows with the travel, which is what makes it read as some parts <em>moving</em> faster
     * rather than merely sitting higher. The two rims lead in different places, so they never look
     * like copies of each other. Zero keeps every part of a rim in step.</p>
     */
    public float speedVariation = 0.2F;

    /**
     * How much the band's thickness varies around the body.
     *
     * <p>A quarter takes a two-pixel band between about one and a half and two and a half — which,
     * pixelated, means one, two or three. Zero keeps it the same thickness everywhere.</p>
     */
    public float thicknessVariation = 0.25F;

    /**
     * How brightly the rims light the world, on Minecraft's 0-15 scale, at the peak of a change.
     *
     * <p>Needs LambDynamicLights installed; without it this does nothing at all. Zero switches the
     * light off and leaves the rims as pure glow. Eight is around a candle: enough to see the ground
     * answer the rim, without the room appearing to change its own lighting for a second.</p>
     *
     * <p>Unlike everything else here this is not about the edge's <em>shape</em>, and it is in this
     * file because it is about how a transformation looks, which is what the file is for.</p>
     */
    public int lightLuminance = 8;

    /**
     * Whether the lit line is drawn along the edge at all. The cut between the two forms happens
     * either way; this is only the glow on it — and the light it casts, which is the glow's.
     */
    public boolean rim = true;

    /**
     * How tall the lit line is, in rim pixels — the pixels {@link #pixelRatio} defines, not the
     * skin's. One pixel at the default ratio is an eighth of a block, the height the line has
     * always had.
     */
    public float lineThickness = 1.0F;

    /**
     * How many rim pixels make a block: 8, 16 or 32 are the sensible choices, and anything from 2
     * to 64 is accepted. Eight is twice the size of a skin's own pixels, which reads as a chunky
     * drawn line; sixteen matches the skin exactly; thirty-two is a fine step that costs about four
     * times as much per face as eight in pixelated mode, because every face a rim crosses is cut
     * into that many columns.
     */
    public int pixelRatio = 8;

    /**
     * How many pieces a face the edge crosses is cut into, 1 to 32. <b>The quality-against-cost dial.</b>
     *
     * <p>The same meaning in both modes: pieces per crest of the curve when smooth, the ceiling on
     * cells per face edge when pixelated. How finely a face is cut decides how many pieces are
     * clipped, lit and drawn, which is the effect's dominant cost — so this number is very nearly the
     * price of the effect, and raising it raises that in proportion.</p>
     *
     * <p>Eight is where the eye stops finding corners on a body-sized model. One is a single flat cut
     * per face: extremely cheap, and blocky enough to read as a different effect. Above sixteen
     * nothing visibly improves.</p>
     *
     * <p>This replaced a pair of settings that were the same dial twice, plus a boolean for whether a
     * pixelated cell was cut at its centre or at its corners — which was never a choice separate from
     * being pixelated at all, since it did nothing unless {@code pixel} was already true.</p>
     */
    public int smoothness = 8;

    /**
     * A flat sheet of light riding each rim, following its wave, brightest just outside the body and
     * fading out further away. Off whenever {@link #rim} is.
     */
    public boolean seamPlate = true;

    /** How far past the body the plate reaches before it has faded to nothing, in blocks. Scales with the form. */
    public float plateReach = 0.7F;

    /**
     * How bright the plate is, 0 to 1. This is alpha on a layer that adds light, so it is how much
     * light is added rather than how much is covered.
     */
    public float plateOpacity = 0.22F;

    /**
     * How far the plate tilts at either end of its sweep, as rise per block outward. The rim going up
     * starts tilted down and ends tilted up; the rim going down does the opposite. Parts of each rim
     * run ahead of or behind the sweep, and the rays lean with it. 0.25 is about fourteen degrees at
     * the ends; zero lays it flat.
     */
    public float plateSlant = 0.25F;

    /**
     * Very soft rays standing off the plate, scattered around the body from the transformation's seed,
     * each breathing slowly on its own. They also brighten the plate in streaks beneath them; with this
     * off the plate is plain.
     */
    public boolean lightRays = true;

    /** How many rays each rim carries, 0 to 64. */
    public int lightRayCount = 18;

    /** How tall the tallest rays stand off the plate, in blocks. Scales with the form. */
    public float lightRayLength = 0.6F;

    /** How bright the rays are at the root, 0 to 1. Faint on purpose. */
    public float lightRayOpacity = 0.1F;

    /**
     * The colour of the edge itself, as {@code #RRGGBB}.
     *
     * <p>White is the effect as it has always drawn, and it is what the texture was authored against.
     * The band is drawn additively, so this <b>multiplies</b> the texture rather than replacing it: a
     * colour tints the edge and can only take a channel away. {@code #FF4040} is a red band, not a red
     * glow laid over a white one.</p>
     *
     * <p>Anything unreadable falls back to white, so a typo cannot dim the effect to nothing.</p>
     */
    public String rimColor = "#FFFFFF";

    /**
     * How far the <b>middle</b> of the line is taken towards {@link #rimColor}, 0 to 1.
     *
     * <p>The colour is strongest along the centre of the line and lets go of it towards the top and
     * bottom, which keeps a tinted edge reading as a lit line with colour in it rather than a line
     * painted flat — a green edge that was green everywhere was the first version of this, and it was
     * far too much. At 1 the core is the full colour and the outermost rows are still white; at 0.5 it
     * is a hint; at 0 the line is white whatever the colour says.</p>
     */
    public float rimColorStrength = 0.75F;

    /**
     * The colour of the light rays, and of the plate they stand on, as {@code #RRGGBB}.
     *
     * <p>Kept apart from the edge on purpose: the rays are the soft half of the effect, and the same
     * tint reads very differently on them than it does on a hard line. Same multiply, same fallback.</p>
     */
    public String lightRayColor = "#FFFFFF";

    /**
     * How far the rays and the plate are taken towards {@link #lightRayColor}, 0 to 1.
     *
     * <p>Flat across them, unlike the edge: the rays are already a soft gradient that fades out along
     * its own length, and shaping the colour a second way inside that only muddies it.</p>
     */
    public float lightRayColorStrength = 0.75F;

    /** Parsed from the two strings above on first use, and dropped whenever the file is re-read. */
    private transient float[] rimRgb;
    private transient float[] lightRayRgb;

    private MorphSwayConfig() {
    }

    /** The edge's colour as {@code {r, g, b}}, each 0 to 1. */
    public float[] rimRgb() {
        if (rimRgb == null) rimRgb = rgb(rimColor);
        return rimRgb;
    }

    /**
     * The rays' and the plate's colour as {@code {r, g, b}}, each 0 to 1, already taken towards white by
     * {@link #lightRayColorStrength} — there is nothing else to shape it with on that side.
     */
    public float[] lightRayRgb() {
        if (lightRayRgb == null) {
            float[] colour = rgb(lightRayColor);
            lightRayRgb = new float[] {
                    1.0F + (colour[0] - 1.0F) * lightRayColorStrength,
                    1.0F + (colour[1] - 1.0F) * lightRayColorStrength,
                    1.0F + (colour[2] - 1.0F) * lightRayColorStrength
            };
        }
        return lightRayRgb;
    }

    /**
     * {@code #RRGGBB} as three floats, or white for anything this cannot read.
     *
     * <p>White rather than black or a thrown exception: a mistyped colour should leave the effect
     * looking exactly as it did before somebody tried to tint it, not make it disappear.</p>
     */
    private static float[] rgb(String value) {
        if (value == null) return new float[] {1.0F, 1.0F, 1.0F};

        String digits = value.trim();
        if (digits.startsWith("#")) digits = digits.substring(1);
        if (digits.length() != 6) return new float[] {1.0F, 1.0F, 1.0F};

        try {
            int packed = Integer.parseInt(digits, 16);
            return new float[] {
                    ((packed >> 16) & 0xFF) / 255.0F,
                    ((packed >> 8) & 0xFF) / 255.0F,
                    (packed & 0xFF) / 255.0F
            };
        } catch (NumberFormatException unreadable) {
            return new float[] {1.0F, 1.0F, 1.0F};
        }
    }

    public static synchronized MorphSwayConfig get() {
        if (INSTANCE == null || configFileChanged()) {
            INSTANCE = load();
        }
        return INSTANCE;
    }

    public static synchronized void reload() {
        INSTANCE = load();
    }

    private static boolean configFileChanged() {
        // Read from the render loop, so the disk is only asked every couple of seconds.
        long now = System.currentTimeMillis();
        if (now < nextFileCheckMillis) {
            return false;
        }
        nextFileCheckMillis = now + FILE_CHECK_INTERVAL_MILLIS;

        try {
            if (!Files.exists(CONFIG_PATH)) {
                return lastKnownModifiedMillis != -1L;
            }
            return Files.getLastModifiedTime(CONFIG_PATH).toMillis() != lastKnownModifiedMillis;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static MorphSwayConfig load() {
        MorphSwayConfig config = null;
        try {
            if (Files.exists(CONFIG_PATH)) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                    config = GSON.fromJson(reader, MorphSwayConfig.class);
                }
            }
        } catch (Exception ignored) {
            config = null;
        }

        if (config == null) {
            config = new MorphSwayConfig();
        }

        config.sanitize();
        save(config);
        updateLastKnownModifiedTime();
        return config;
    }

    private static void save(MorphSwayConfig config) {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception ignored) {
        }
    }

    private static void updateLastKnownModifiedTime() {
        try {
            lastKnownModifiedMillis = Files.exists(CONFIG_PATH)
                    ? Files.getLastModifiedTime(CONFIG_PATH).toMillis()
                    : -1L;
        } catch (Exception ignored) {
            lastKnownModifiedMillis = -1L;
        }
    }

    /**
     * Brings a hand-edited file back inside what the maths can draw.
     *
     * <p>A negative amplitude is a curve mirrored, which is the same curve, so it is simply turned the
     * right way up. {@code waves} is clamped away from zero because a wave that does not go round is
     * a constant offset — the whole edge lifted, which reads as the transformation starting in the
     * wrong place rather than as a shape.</p>
     */
    private void sanitize() {
        amplitude = Math.max(0.0F, Math.abs(amplitude));
        waves = Math.max(1, Math.min(12, waves));
        detail = Math.max(0.0F, Math.min(1.0F, detail));
        speedVariation = Math.max(0.0F, Math.min(1.0F, speedVariation));
        thicknessVariation = Math.max(0.0F, Math.min(1.0F, thicknessVariation));
        lightLuminance = Math.max(0, Math.min(15, lightLuminance));
        lineThickness = Math.max(0.25F, Math.min(8.0F, lineThickness));
        pixelRatio = Math.max(2, Math.min(64, pixelRatio));
        smoothness = Math.max(1, Math.min(32, smoothness));
        plateReach = Math.max(0.0F, Math.min(8.0F, plateReach));
        plateOpacity = Math.max(0.0F, Math.min(1.0F, plateOpacity));
        plateSlant = Math.max(0.0F, Math.min(1.0F, plateSlant));
        lightRayCount = Math.max(0, Math.min(64, lightRayCount));
        lightRayLength = Math.max(0.0F, Math.min(8.0F, lightRayLength));
        lightRayOpacity = Math.max(0.0F, Math.min(1.0F, lightRayOpacity));

        // Carried to files already on disk, since the first value was simply too bright and nobody
        // chose it on purpose. Anything set by hand after this is left alone.
        if (configVersion < 4 && lightLuminance == 12) {
            lightLuminance = 8;
        }
        // The first slant only ever leaned one way, and at its first value it was not visibly there.
        // The setting now means the ends of a sweep, so a file still on the value that shipped moves.
        if (configVersion < 11 && plateSlant == 0.15F) {
            plateSlant = 0.25F;
        }
        // Rays asked to be fainter and shorter. Files still on the values that shipped move with them;
        // anything set by hand stays.
        if (configVersion < 12 && lightRayLength == 0.8F) {
            lightRayLength = 0.6F;
        }
        if (configVersion < 12 && lightRayOpacity == 0.14F) {
            lightRayOpacity = 0.1F;
        }

        rimColorStrength = Math.max(0.0F, Math.min(1.0F, rimColorStrength));
        lightRayColorStrength = Math.max(0.0F, Math.min(1.0F, lightRayColorStrength));

        // Re-parsed on next use, since the file this came from may have changed them.
        rimRgb = null;
        lightRayRgb = null;
        configVersion = 13;
    }
}
