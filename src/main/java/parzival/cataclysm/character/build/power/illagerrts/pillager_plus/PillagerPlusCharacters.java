package parzival.cataclysm.character.build.power.illagerrts.pillager_plus;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import parzival.cataclysm.character.CharacterSpellBookRegistry;

/**
 * Resolves character names written in the Pillager Plus book to player UUIDs.
 *
 * <p>All lookups are case-insensitive and whitespace-tolerant, so callers never need to
 * pre-clean what a player typed.</p>
 *
 * <h2>Why this no longer keeps its own table</h2>
 * <p>This class used to hold a second, hand-maintained {@code name → UUID} map alongside
 * {@link CharacterSpellBookRegistry}. Two lists of the same facts drift, and they did:
 * <b>Wett</b> was added to the spell-book registry but never here, so writing "Wett" in the
 * book resolved to nothing and he silently got no protection at all — pillagers kept
 * attacking him and golems ignored him, with the only clue a log warning nobody was
 * watching for. <b>Grand</b> was missing for the same reason.</p>
 *
 * <p>So the table is gone and every lookup goes through {@link CharacterSpellBookRegistry},
 * which is the one place characters are actually declared. Adding a character there now
 * makes them writable in the book automatically, and the two can no longer disagree.</p>
 */
public final class PillagerPlusCharacters {

    private PillagerPlusCharacters() {}

    /**
     * Looks up the UUID for a character name written in the Pillager Plus book.
     *
     * @param rawName the name as it appears between quotation marks in the book
     * @return the UUID, or empty if the name is not a registered character
     */
    public static Optional<UUID> getUuid(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return Optional.empty();
        }

        String trimmed = rawName.trim();

        Optional<UUID> direct = CharacterSpellBookRegistry.getUuidForCharacter(trimmed);
        if (direct.isPresent()) {
            return direct;
        }

        // Tolerate underscore/space spellings in either direction: the book is free text
        // while the registry stores display spellings.
        Optional<UUID> spaced = CharacterSpellBookRegistry.getUuidForCharacter(trimmed.replace('_', ' '));
        if (spaced.isPresent()) {
            return spaced;
        }

        return CharacterSpellBookRegistry.getUuidForCharacter(trimmed.replace(' ', '_'));
    }

    /** Returns true if {@code rawName} is a registered character name. */
    public static boolean isKnown(String rawName) {
        return getUuid(rawName).isPresent();
    }

    /** Every name the book will accept. Used only for diagnostics/logging. */
    public static List<String> knownNames() {
        return CharacterSpellBookRegistry.allCharacterNames();
    }

    /**
     * Normalises a raw character name to a canonical comparison form.
     * Trims whitespace, lowercases, and replaces spaces with underscores.
     */
    public static String normalize(String rawName) {
        return rawName.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
