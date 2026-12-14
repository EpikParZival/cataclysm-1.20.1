package parzival.cataclysm.character.build.lineage;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * Where a character comes from (canon, 2026-12-03: "per character we have to assign different pantheons"): the
 * pantheon their line goes back to, where they were born, and the line itself in words. How power works and grows
 * differs per pantheon, and where a pantheon's own myths have a rule for something (who becomes a god, whether a
 * god can take back a gift, what happens after death), the myth's rule wins over RL's general rules.
 *
 * <p>Descriptive only for now: nothing reads it for gameplay yet.</p>
 *
 * @param pantheon the pantheon their line goes back to; null for none, or not decided
 * @param origin   where they were born
 * @param line     their line, in words (Loki's; Mhór's father's family)
 */
public record Lineage(@Nullable Pantheon pantheon, Origin origin, String line) {

    public Lineage {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(line, "line");
    }

    public Optional<Pantheon> pantheonIfAny() {
        return Optional.ofNullable(pantheon);
    }

    /** The pantheons of the myths, each with its own otherworld and its own rules. More as characters need them. */
    public enum Pantheon {
        LACKING,
        GREEK,
        NORSE,
        EGYPTIAN,
        IRISH
    }

    /** Where a character was born. */
    public enum Origin {
        /** Terra, the main universe's world. */
        TERRA,
        /** One of the gods' otherworlds (Olympus, Asgard). */
        OTHERWORLD,
        /** BAscily just alien */
        ALIEN,
        /** Another universe altogether. */
        OTHER_UNIVERSE
    }
}
