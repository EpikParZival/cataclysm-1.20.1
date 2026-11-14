package parzival.cataclysm.character.build;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every character's {@link CharacterBuild}, keyed by the book key the character already uses
 * ({@code ParzivalCharacter.BOOK_KEY} and so on). Each character defines its own at the end of its {@code register()}.
 *
 * <p>Nothing reads it for gameplay yet.</p>
 */
public final class CharacterBuilds {

    private static final Map<String, CharacterBuild> BUILDS = new ConcurrentHashMap<>();

    private CharacterBuilds() {
    }

    /** Sets a character's build, replacing any it had. */
    public static void define(String bookKey, CharacterBuild build) {
        BUILDS.put(Objects.requireNonNull(bookKey, "bookKey"), Objects.requireNonNull(build, "build"));
    }

    public static Optional<CharacterBuild> get(String bookKey) {
        return Optional.ofNullable(BUILDS.get(bookKey));
    }
}
