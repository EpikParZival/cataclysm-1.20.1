package parzival.cataclysm.character.build.power.morphing.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.style.PowerStyle;

/**
 * How a transformation looks, as named looks (title cards), and which character's changes use which.
 *
 * <ul>
 *   <li><b>{@value #MISCHIEF}</b>, the Mischief God's (Parzival's): a lime line that curls round the body in
 *       smooth waves, with soft yellow rays standing off it.</li>
 *   <li><b>{@value #CHAOS}</b>, the Chaos God's (Kjenta's), twice as fast: no clean edge, the skin changing
 *       pixel by pixel around a torn purple line, the pixels flipping back and forth like static ten times a
 *       second, the glow stuttering, magenta rays thrown about with it.</li>
 * </ul>
 *
 * <p>Which look a change has is the <b>server</b>'s to decide, once per change, from who is changing, and it
 * sends the name with the change ({@code MorphManager.lookOf}): the one their style forms things in
 * ({@link #lookFor}, 2026-12-07), unless {@link #characters} names them by hand. {@link #styles} is read by every
 * <b>client</b> from its own file: a name it has no look for is drawn as {@value #MISCHIEF}. More looks can be
 * added under any name and given to a character here.</p>
 *
 * <p>A JSON file under {@code config/cataclysm}, written back with its defaults on first run and re-read
 * a couple of seconds after it is edited, so a look can be tuned with the game open: the right values are
 * not a thing anybody can work out on paper, they are a thing you turn until it looks right. A file from
 * before the looks had names (version 13 and older) becomes {@value #MISCHIEF} as it was, with
 * {@value #CHAOS} added beside it.</p>
 */
public final class MorphSwayConfig {

    /** Parzival's transformation. Also everybody's who has no other, and every change nobody chose. */
    public static final String MISCHIEF = "mischief";

    /** Kjenta's transformation. */
    public static final String CHAOS = "chaos";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("cataclysm/morph_sway.json");

    private static final long FILE_CHECK_INTERVAL_MILLIS = 2000L;

    private static final int VERSION = 18;

    private static MorphSwayConfig INSTANCE;
    private static long lastKnownModifiedMillis = -1L;
    private static long nextFileCheckMillis = 0L;

    public int configVersion = VERSION;

    /**
     * By hand, which look a character's transformations use, over their style ({@link #lookFor}):
     * by the character's book key, a name from {@link #styles}. Empty unless set (since version 18; Parzival's and
     * Kjenta's, which it used to hold, are their domains' now): the Mischief God's changes are {@value #MISCHIEF},
     * the Chaos God's {@value #CHAOS}, everybody else's and a change with no character behind it {@value #MISCHIEF}.
     */
    public Map<String, String> characters = defaultCharacters();

    /** The looks, by name. */
    public Map<String, Style> styles = defaultStyles();

    private MorphSwayConfig() {
    }

    /** One look a transformation can have. */
    public static final class Style {

        /**
         * How far the edge strays from level, in blocks, at its furthest.
         *
         * <p>Zero is a straight line. A player is 1.8 blocks tall, so a tenth of a block is a shape you
         * notice and half a block is a pronounced curl around the body.</p>
         */
        public float amplitude = 0.2F;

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
         * skin's. One pixel at a ratio of eight is an eighth of a block, the height the line first had.
         */
        public float lineThickness = 2.0F;

        /**
         * How many rim pixels make a block: 8, 16 or 32 are the sensible choices, and anything from 2
         * to 64 is accepted. Eight is twice the size of a skin's own pixels, which reads as a chunky
         * drawn line; sixteen matches the skin exactly; thirty-two is a fine step that costs about four
         * times as much per face as eight in pixelated mode, because every face a rim crosses is cut
         * into that many columns.
         */
        public int pixelRatio = 16;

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
         * <p>White is the plain effect, the one the texture was authored against; mischief is lime and
         * chaos purple.
         * The band is drawn additively, so this <b>multiplies</b> the texture rather than replacing it: a
         * colour tints the edge and can only take a channel away. {@code #FF4040} is a red band, not a red
         * glow laid over a white one.</p>
         *
         * <p>Anything unreadable falls back to white, so a typo cannot dim the effect to nothing.</p>
         */
        public String rimColor = "#62EB69";

        /**
         * How far the <b>middle</b> of the line is taken towards {@link #rimColor}, 0 to 1.
         *
         * <p>The colour is strongest along the centre of the line and lets go of it towards the top and
         * bottom, which keeps a tinted edge reading as a lit line with colour in it rather than a line
         * painted flat — a green edge that was green everywhere was the first version of this, and it was
         * far too much. At 1 the core is the full colour and the outermost rows are still white; at 0.5 it
         * is a hint; at 0 the line is white whatever the colour says.</p>
         */
        public float rimColorStrength = 0.7F;

        /**
         * What the line's top and bottom go to, away from its coloured middle, as {@code #RRGGBB}: white for a
         * white-edged line with colour through its core; mischief's is Parzival's lime, so his line is green
         * shading into lime and nothing of it white (2026-10-21: "green and white, it should be green and
         * lime"). Same fallback.
         */
        public String rimEdgeColor = "#C4EE3A";

        /**
         * The colour of the light rays, and of the plate they stand on, as {@code #RRGGBB}.
         *
         * <p>Kept apart from the edge on purpose: the rays are the soft half of the effect, and the same
         * tint reads very differently on them than it does on a hard line. Same multiply, same fallback.</p>
         */
        public String lightRayColor = "#C4EE3A";

        /**
         * How far the rays and the plate are taken towards {@link #lightRayColor}, 0 to 1.
         *
         * <p>Flat across them, unlike the edge: the rays are already a soft gradient that fades out along
         * its own length, and shaping the colour a second way inside that only muddies it.</p>
         */
        public float lightRayColorStrength = 0.6F;

        /** Parsed from the strings above on first use, and dropped whenever the file is re-read. */
        private transient float[] rimRgb;
        private transient float[] rimEdgeRgb;
        private transient float[] lightRayRgb;

        /**
         * How much of the edge is torn rather than waved, 0 to 1. At zero it is the smooth swell of
         * {@link #waves} crests; at one a jagged run of spikes of uneven height, like something ripped
         * rather than poured. Chaos's edge.
         */
        public float jagged = 0.0F;

        /**
         * Every how many ticks the edge's shape is thrown away and drawn again; 0 for never. At zero one
         * shape lasts the whole change and only slides along; at two the edge, its spikes and the rays
         * standing on it lurch into a new arrangement ten times a second. Every viewer re-rolls on the same
         * ticks from the change's own seed, so they all see the same lurch.
         */
        public int rerollTicks = 0;

        /**
         * How hard the glow stutters, 0 to 1. Each tick the edge, the rays and the light they cast drop to
         * a random share of their brightness, never below one minus this. Zero holds them steady.
         */
        public float flicker = 0.0F;

        /**
         * How far, in blocks, each pixel of the body may flip early or late; 0 for none. With it, the
         * edge is no longer a line sweeping past: around it, every pixel of the skin changes from the
         * old form to the new at its own moment, the glow lighting each pixel as it flips. The old
         * form's pixel and the new form's at the same spot of the body flip together, so nothing shows
         * through. Re-rolled with the edge ({@link #rerollTicks}), the pixels flip back and forth like
         * static. Needs {@link #pixel}. Scales with the form.
         */
        public float scatter = 0.0F;

        /**
         * How fast this look's changes run against the length a change would have by itself: 2 is
         * twice as fast, 0.5 half. Read by the <b>server</b>, which sets a change's length, so every
         * viewer agrees on it. Being thrown out of a form keeps its own quarter-second.
         */
        public float pace = 1.0F;

        public Style() {
        }

        /** Parzival's: what the transformation was tuned to before it had a name. */
        public static Style mischief() {
            return new Style();
        }

        /** Kjenta's. */
        public static Style chaos() {
            Style chaos = new Style();
            chaos.amplitude = 0.25F;
            chaos.waves = 5;
            chaos.detail = 1.0F;
            chaos.speedVariation = 0.6F;
            chaos.thicknessVariation = 0.6F;
            chaos.lightLuminance = 10;
            chaos.lineThickness = 3.0F;
            chaos.smoothness = 16;
            chaos.seamPlate = false;
            chaos.plateReach = 0.9F;
            chaos.plateOpacity = 0.25F;
            chaos.plateSlant = 0.6F;
            chaos.lightRayCount = 28;
            chaos.lightRayLength = 0.9F;
            chaos.lightRayOpacity = 0.14F;
            chaos.rimColor = "#C878FF";
            chaos.rimColorStrength = 0.85F;
            chaos.rimEdgeColor = "#FFFFFF";
            chaos.lightRayColor = "#FF3CF0";
            chaos.lightRayColorStrength = 0.5F;
            chaos.jagged = 0.85F;
            chaos.rerollTicks = 2;
            chaos.flicker = 0.45F;
            chaos.scatter = 0.45F;
            chaos.pace = 2.0F;
            return chaos;
        }

        /** The edge's colour as {@code {r, g, b}}, each 0 to 1. */
        public float[] rimRgb() {
            if (rimRgb == null) rimRgb = rgb(rimColor);
            return rimRgb;
        }

        /** What the line's top and bottom go to, as {@code {r, g, b}}, each 0 to 1. */
        public float[] rimEdgeRgb() {
            if (rimEdgeRgb == null) rimEdgeRgb = rgb(rimEdgeColor);
            return rimEdgeRgb;
        }

        /**
         * The rays' and the plate's colour in {@code colour} ({@code 0xRRGGBB}: the changer's accent), taken
         * towards white by {@link #lightRayColorStrength} as {@link #lightRayColor} is; the look's own for -1.
         */
        public float[] lightRayRgb(int colour) {
            if (colour < 0) return lightRayRgb();
            float[] rgb = MorphSwayConfig.rgb(colour);
            return new float[] {
                    1.0F + (rgb[0] - 1.0F) * lightRayColorStrength,
                    1.0F + (rgb[1] - 1.0F) * lightRayColorStrength,
                    1.0F + (rgb[2] - 1.0F) * lightRayColorStrength
            };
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

        void sanitize(int fromVersion) {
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
            if (fromVersion < 4 && lightLuminance == 12) {
                lightLuminance = 8;
            }
            // The first slant only ever leaned one way, and at its first value it was not visibly there.
            // The setting now means the ends of a sweep, so a file still on the value that shipped moves.
            if (fromVersion < 11 && plateSlant == 0.15F) {
                plateSlant = 0.25F;
            }
            // Rays asked to be fainter and shorter. Files still on the values that shipped move with them;
            // anything set by hand stays.
            if (fromVersion < 12 && lightRayLength == 0.8F) {
                lightRayLength = 0.6F;
            }
            if (fromVersion < 12 && lightRayOpacity == 0.14F) {
                lightRayOpacity = 0.1F;
            }

            jagged = Math.max(0.0F, Math.min(1.0F, jagged));
            rerollTicks = Math.max(0, Math.min(200, rerollTicks));
            flicker = Math.max(0.0F, Math.min(1.0F, flicker));
            scatter = Math.max(0.0F, Math.min(2.0F, scatter));
            pace = Math.max(0.25F, Math.min(4.0F, pace));
            rimColorStrength = Math.max(0.0F, Math.min(1.0F, rimColorStrength));
            lightRayColorStrength = Math.max(0.0F, Math.min(1.0F, lightRayColorStrength));

            // Re-parsed on next use, since the file this came from may have changed them.
            rimRgb = null;
            rimEdgeRgb = null;
            lightRayRgb = null;
        }
    }

    private static Map<String, String> defaultCharacters() {
        return new LinkedHashMap<>();
    }

    private static Map<String, Style> defaultStyles() {
        Map<String, Style> styles = new LinkedHashMap<>();
        styles.put(MISCHIEF, Style.mischief());
        styles.put(CHAOS, Style.chaos());
        return styles;
    }

    /** The look called {@code name}, or {@value #MISCHIEF}'s when there is none by that name. */
    public static Style style(@Nullable String name) {
        MorphSwayConfig config = get();
        Style style = name == null ? null : config.styles.get(name.toLowerCase(Locale.ROOT));
        return style != null ? style : config.styles.get(MISCHIEF);
    }

    /**
     * The look a transformation is drawn in for a style's way of forming things
     * ({@link PowerStyle#formation}): a sweep is {@value #MISCHIEF}, the line curling round the body;
     * pixel by pixel is {@value #CHAOS}.
     */
    public static String lookFor(PowerStyle.Formation formation) {
        return switch (formation) {
            case SWEEP -> MISCHIEF;
            case PIXELS -> CHAOS;
        };
    }

    /** The look {@link #characters} gives a character's changes by hand, or null: their domains decide. */
    @Nullable
    public static String overrideFor(@Nullable String bookKey) {
        if (bookKey == null) return null;
        String name = get().characters.get(bookKey.toLowerCase(Locale.ROOT));
        return name == null || name.isBlank() ? null : name;
    }

    /** {@code 0xRRGGBB} as three floats, each 0 to 1. */
    public static float[] rgb(int colour) {
        return new float[] {(colour >> 16 & 0xFF) / 255.0F, (colour >> 8 & 0xFF) / 255.0F, (colour & 0xFF) / 255.0F};
    }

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
                    config = read(JsonParser.parseReader(reader));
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

    /**
     * The file as it stands. One from before the looks had names holds a single look's values at the
     * top; that look was Parzival's, so it becomes {@value #MISCHIEF}, unchanged, with its old version's
     * steps applied, and {@value #CHAOS} is added beside it.
     */
    @Nullable
    private static MorphSwayConfig read(JsonElement root) {
        if (!(root instanceof JsonObject object)) return null;
        if (object.has("styles")) {
            MorphSwayConfig config = GSON.fromJson(object, MorphSwayConfig.class);
            if (config != null && config.styles != null) {
                for (Style style : config.styles.values()) {
                    if (style != null) style.sanitize(config.configVersion);
                }
                // Chaos became pixels flipping and twice as fast in version 15. A chaos still on what
                // version 14 shipped moves with it; a value set by hand is left alone.
                Style chaos = config.styles.get(CHAOS);
                if (chaos != null && config.configVersion < 15) {
                    if (chaos.amplitude == 0.35F) chaos.amplitude = 0.25F;
                    if (chaos.lineThickness == 2.0F) chaos.lineThickness = 3.0F;
                    if (chaos.smoothness == 8) chaos.smoothness = 16;
                    chaos.seamPlate = false;
                    if (chaos.scatter == 0.0F) chaos.scatter = 0.45F;
                    if (chaos.pace == 1.0F) chaos.pace = 2.0F;
                }
                // Mischief went from lime to Parzival's green in version 16, with the rest of his powers. A
                // colour still on the old default moves with it; one set by hand is left alone.
                Style mischief = config.styles.get(MISCHIEF);
                if (mischief != null && config.configVersion < 16) {
                    if ("#BFFF00".equalsIgnoreCase(mischief.rimColor)) mischief.rimColor = "#62EB69";
                    if ("#FFFF00".equalsIgnoreCase(mischief.lightRayColor)) mischief.lightRayColor = "#C6FFC0";
                }
                // And in version 17 to his green and lime, nothing of it white: the rays lime and stronger,
                // the line shading into lime. Chaos keeps its white-edged line (a file from before has no edge
                // colour, and would take mischief's lime).
                if (mischief != null && config.configVersion < 17) {
                    if ("#C6FFC0".equalsIgnoreCase(mischief.lightRayColor)) mischief.lightRayColor = "#C4EE3A";
                    if (mischief.lightRayColorStrength == 0.2F) mischief.lightRayColorStrength = 0.6F;
                }
                if (chaos != null && config.configVersion < 17) chaos.rimEdgeColor = "#FFFFFF";
            }
            // Version 18 handed the looks to the domains: the character map's old defaults, if still there, go, so
            // the domains decide; anything else in it was set by hand and stays.
            if (config != null && config.characters != null && config.configVersion < 18) {
                config.characters.remove("parzival", MISCHIEF);
                config.characters.remove("kjenta", CHAOS);
            }
            return config;
        }

        Style old = GSON.fromJson(object, Style.class);
        int oldVersion = object.has("configVersion") ? object.get("configVersion").getAsInt() : 0;
        old.sanitize(oldVersion);
        MorphSwayConfig config = new MorphSwayConfig();
        config.styles.put(MISCHIEF, old);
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

    /** Names lower-cased, both built-in looks always present, every look within its bounds. */
    private void sanitize() {
        Map<String, Style> named = new LinkedHashMap<>();
        if (styles != null) {
            styles.forEach((name, style) -> {
                if (name != null && !name.isBlank() && style != null) {
                    named.put(name.trim().toLowerCase(Locale.ROOT), style);
                }
            });
        }
        named.putIfAbsent(MISCHIEF, Style.mischief());
        named.putIfAbsent(CHAOS, Style.chaos());
        for (Style style : named.values()) {
            style.sanitize(VERSION);
        }
        styles = named;

        Map<String, String> chosen = new LinkedHashMap<>();
        if (characters != null) {
            characters.forEach((book, name) -> {
                if (book != null && !book.isBlank() && name != null && !name.isBlank()) {
                    chosen.put(book.trim().toLowerCase(Locale.ROOT), name.trim().toLowerCase(Locale.ROOT));
                }
            });
        }
        characters = chosen;
        configVersion = VERSION;
    }
}
