package parzival.cataclysm.character.build.lineage;

/**
 * What a character is, as their pantheon's myths would call it (canon, 2026-12-03). It matters because the myths have
 * rules about it: in the Greek myths a god's child with a mortal is a hero, not a god; only the gods can make a mortal
 * a god, almost always Zeus; heroes can be great, and worshipped after they die, without being gods.
 *
 * <p>Descriptive only for now.</p>
 */
public enum Standing {
    MORTAL,
    /** A hero: more than mortal, but not a god (the Greeks' hemitheoi). Grand, as Mhór was. */
    HERO,
    GOD
}
