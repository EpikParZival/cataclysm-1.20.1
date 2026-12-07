package parzival.cataclysm.character.build.essence;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * Essence: what magic and divinity come from, in the body and the blood rather than the soul (canon, 2026-12-03).
 *
 * <ul>
 *   <li>Two kinds ({@link Kind}): arcane, which wizards, warlocks and mages draw on, and divine, which only comes
 *       from the gods' otherworlds. Anyone can carry either or both, a god can have both, and a mortal can carry a
 *       little without any domain; without any arcane essence at all, nobody can become a wizard.</li>
 *   <li>It trains like a muscle, and manifests at {@link #MANIFESTS_AT}: nobody is born a god of a domain or a
 *       wizard; the essence has to manifest first, and a domain wakes up with it. Even a mortal could become the
 *       greatest wizard there is by training it.</li>
 *   <li>Children inherit only how easily it grows ({@link Aptitude}), not what their parents trained.</li>
 *   <li>Strong, well-trained essence makes the body tougher, up to bullets and blades too dull not getting
 *       through. It stays in the body: Grand has Mhór's, in Mhór's old body.</li>
 *   <li>Where a pantheon's own myths have a rule for any of this, the myth's rule wins
 *       ({@code Lineage.Pantheon}).</li>
 * </ul>
 *
 * <p>Descriptive only for now, like the rest of a build: how much a character has is a {@link Level} until the
 * numbers are decided, and nothing reads it for gameplay yet.</p>
 *
 * @param kind     arcane or divine
 * @param level    how far it has come
 * @param aptitude how easily it grows, inherited; null while not decided
 */
public record Essence(Kind kind, Level level, @Nullable Aptitude aptitude) {

    /** The amount where essence manifests, and a domain can wake up with it. */
    public static final int MANIFESTS_AT = 100;

    public Essence {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(level, "level");
    }

    public static Essence of(Kind kind, Level level) {
        return new Essence(kind, level, null);
    }

    public Optional<Aptitude> aptitudeIfDecided() {
        return Optional.ofNullable(aptitude);
    }

    public boolean manifested() {
        return level != Level.TRACE;
    }

    public enum Kind {
        ARCANE,
        DIVINE
    }

    /** How far a character's essence has come, against {@link #MANIFESTS_AT}. */
    public enum Level {
        /** Carried, but not manifested: below {@link #MANIFESTS_AT}. */
        TRACE,
        /** Manifested: at {@link #MANIFESTS_AT} or above. */
        MANIFESTED,
        /** Trained far past it (Mhór's body, which Grand has now). */
        FAR_PAST
    }

    /** How easily it grows: what is inherited. */
    public enum Aptitude {
        LOW,
        AVERAGE,
        HIGH,
        EXCEPTIONAL
    }
}
