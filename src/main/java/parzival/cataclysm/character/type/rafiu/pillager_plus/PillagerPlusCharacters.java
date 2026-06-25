package parzival.cataclysm.character.type.rafiu.pillager_plus;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Maps immersive character names to their player UUIDs for the Pillager Plus system.
 *
 * <p>All lookups are case-insensitive and whitespace-tolerant. Names are stored
 * normalised (lowercase, underscored) so callers never need to pre-clean input.</p>
 *
 * <p>This class is intentionally self-contained: it has no dependency on the global
 * {@code CharacterSpellBookRegistry} and does not touch any Minecraft API.</p>
 */
public final class PillagerPlusCharacters {

    private static final Map<String, UUID> CHARACTER_TO_UUID = new HashMap<>();

    static {
        add("ace",       "a7ab8227-d991-493c-94e4-44a5a3b1ee96");
        add("alys",      "a2aa3e5c-f175-4327-95fe-ae8e35927689");
        add("axel",      "b8968031-ee3e-468f-8d16-33168787dfe0");
        add("katya",     "8638b93a-1f8a-4900-b7a8-0602315de950");
        add("kjenta",    "370a2ab3-3d02-440f-bc6b-97ba80007942");
        add("lucina",    "be2c12ba-7f16-4f98-8215-60edb35c183e");
        add("mackenzie", "3e638c8b-6f1c-4458-9991-7162d57236b0");
        add("parzival",  "c37deccd-59ad-438a-9b97-7db2816b92ea");
        add("lavizrap",  "5610ba5f-8417-4252-af3e-d16a04477ed9");
        add("rafiu",     "51d795cf-b240-485c-bf52-fd291e9b79aa");
        add("scott",     "1aa2bccb-ff81-4b7c-b658-28e67cd3568e");
        add("valtr",     "29a8f068-b0e6-465d-be85-6f96ba9682d9");
        add("yureh",     "2cfdcc91-9b88-42f3-bdd1-83bf7d0ab9e1");
    }

    private PillagerPlusCharacters() {}

    /**
     * Looks up the UUID for a character name written in the Pillager Plus book.
     *
     * @param rawName the name as it appears between quotation marks in the book
     * @return the UUID, or empty if the name is not registered
     */
    public static Optional<UUID> getUuid(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(CHARACTER_TO_UUID.get(normalize(rawName)));
    }

    /**
     * Returns true if {@code rawName} is a registered character name.
     */
    public static boolean isKnown(String rawName) {
        return rawName != null && CHARACTER_TO_UUID.containsKey(normalize(rawName));
    }

    /**
     * Returns an immutable view of all registered normalised names.
     * Used only for diagnostics/logging.
     */
    public static Set<String> knownNames() {
        return java.util.Collections.unmodifiableSet(CHARACTER_TO_UUID.keySet());
    }

    /**
     * Normalises a raw character name to the canonical storage key.
     * Trims whitespace, lowercases, and replaces spaces with underscores.
     */
    public static String normalize(String rawName) {
        return rawName.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private static void add(String name, String uuid) {
        CHARACTER_TO_UUID.put(name, UUID.fromString(uuid));
    }
}
