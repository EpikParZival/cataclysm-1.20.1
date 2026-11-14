package parzival.cataclysm.character.build.power.sorcery;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Every character's {@link SorceryTheme}, by book key. Each with both its colours (the user's list,
 * 2026-10-20; "the characters should always have a primary and secondary colour, except for the ones that
 * haven't stated anything", 2026-10-22). Characters with no colours yet (Yurehhh, Lucina, and anyone not
 * here) have no theme: Sorcery draws them in {@link SorceryTheme#DEFAULT}, their transformation in its look's
 * own colours. Read on both sides: the server tells everyone the colours it decides, and the client draws
 * from the same table.
 */
public final class SorceryThemes {

    private static final Map<String, SorceryTheme> THEMES = new HashMap<>();

    static {
        register(new SorceryTheme("illager", 0x1E8C3A, 0xE8B923));   // Rafiu: dark green and gold
        register(new SorceryTheme("kjenta", 0xC878FF, 0xFF3B4E));    // purple and red
        register(new SorceryTheme("valtr", 0x8A4DFF, 0x3B7BFF));     // purple and blue
        register(new SorceryTheme("parzival", 0x62EB69, 0xC4EE3A));  // green and lime
        register(new SorceryTheme("scott", 0x2A4BE8, 0x5C7CFF));     // deep blue
        register(new SorceryTheme("katya", 0xFF3A30, 0xFFD43B));     // red and yellow
        register(new SorceryTheme("grand", 0xE52A1E, 0xFF5A40));     // red
        register(new SorceryTheme("axel", 0x9B4DFF, 0xC090FF));      // purple
        register(new SorceryTheme("ace", 0xE5283C, 0xF2C230));       // red and gold
        register(new SorceryTheme("mackenzie", 0xFF004F, 0x140A0E)); // folly red and black
    }

    private SorceryThemes() {
    }

    /** {@code theme} for its character from now on, in place of whatever was there. */
    public static void register(SorceryTheme theme) {
        THEMES.put(theme.key().toLowerCase(Locale.ROOT), theme);
    }

    /** The character's theme, or null for one who has not said what theirs is. */
    @Nullable
    public static SorceryTheme of(@Nullable String characterKey) {
        return characterKey == null ? null : THEMES.get(characterKey.toLowerCase(Locale.ROOT));
    }

    /** The character's theme, or Sorcery's own. */
    public static SorceryTheme orDefault(@Nullable String characterKey) {
        SorceryTheme theme = of(characterKey);
        return theme != null ? theme : SorceryTheme.DEFAULT;
    }
}
