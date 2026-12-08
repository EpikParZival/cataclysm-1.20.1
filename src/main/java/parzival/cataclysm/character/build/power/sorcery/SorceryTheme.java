package parzival.cataclysm.character.build.power.sorcery;

/**
 * A character's own take on Sorcery. {@link Sorcery} is the template every character's magic is played and
 * drawn from (2026-10-22: "the sorcery class is meant to be used to extend into certain themes... we'll be
 * adding more in-depth themes per character later, so look at it as a template"); a theme is what one
 * character makes of it, and where that grows.
 *
 * <p>Today a theme is a character's two colours, which everything of theirs is drawn in: the main one
 * (bolts, beams, the bubble, the casting arm, the HUD, the transformation's line) and the accent (sparks,
 * arcs, the pixels that flash, the transformation's light and the line's edges). A character who has not
 * said what theirs are has none, and is drawn in Sorcery's own violet ({@link #DEFAULT}); their
 * transformation keeps its look's own colours.</p>
 *
 * <p>A theme is the colours only, and they stay the character's whatever else changes. How Sorcery looks and sounds
 * otherwise (how its bubble forms, whether it leaves sigils, its sounds) is their style ({@code PowerStyle},
 * 2026-12-07): their domains', and their character's own over it, the same in all their powers.</p>
 */
public class SorceryTheme {

    /** Sorcery's own violet, for anyone without a theme of their own. */
    public static final SorceryTheme DEFAULT = new SorceryTheme("sorcery", 0xB48CFF, 0xE0C8FF);

    private final String key;
    private final Sorcery.Palette palette;

    public SorceryTheme(String key, int primary, int secondary) {
        this.key = key;
        this.palette = new Sorcery.Palette(primary, secondary);
    }

    /** The character's book key (lowercase), or {@code sorcery} for the default. */
    public String key() {
        return key;
    }

    public Sorcery.Palette palette() {
        return palette;
    }

    public int primary() {
        return palette.primary();
    }

    public int secondary() {
        return palette.secondary();
    }
}
