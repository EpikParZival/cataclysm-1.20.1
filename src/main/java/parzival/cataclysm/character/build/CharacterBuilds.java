package parzival.cataclysm.character.build;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every character's {@link CharacterBuild}, keyed by the book key the character already uses
 * ({@code ParzivalCharacter.BOOK_KEY} and so on). Each character defines its own at the end of its {@code register()}.
 *
 * <p>Read for each character's power style, and the domains a power is seen through, whose style it takes
 * ({@code PowerStyles}); nothing else reads it for gameplay yet.</p>
 */
public final class CharacterBuilds {

    private static final Map<String, CharacterBuild> BUILDS = new ConcurrentHashMap<>();

    private CharacterBuilds() {
    }

    /** Sets a character's build, replacing any it had. */
    public static void define(String bookKey, CharacterBuild build) {
        BUILDS.put(Objects.requireNonNull(bookKey, "bookKey"), Objects.requireNonNull(build, "build"));
    }

    /** Every character's build, by book key. */
    public static Map<String, CharacterBuild> all() {
        return Collections.unmodifiableMap(BUILDS);
    }

    /** {@code bookKey}'s build, by either spelling of the key. */
    public static Optional<CharacterBuild> get(String bookKey) {
        if (bookKey == null) return Optional.empty();
        CharacterBuild build = BUILDS.get(bookKey);
        if (build == null) {
            for (Map.Entry<String, CharacterBuild> entry : BUILDS.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(bookKey)) return Optional.of(entry.getValue());
            }
        }
        return Optional.ofNullable(build);
    }
}
