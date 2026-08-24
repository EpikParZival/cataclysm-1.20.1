package parzival.cataclysm.character;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Which characters each real player is allowed to play, keyed by their account
 * UUID.
 *
 * <p>A UUID can map to <b>several</b> characters — a player who has more than one
 * switches between them with {@code /character &lt;type&gt;} (see
 * {@link CharacterSelectionManager}). Registration order is significant: the first
 * character registered for a UUID is that player's <b>default</b>, used until they
 * pick another and after a reset.</p>
 */
public final class CharacterSpellBookRegistry {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);
    /** Insertion-ordered so the first-registered character stays the default. */
    private static final Map<UUID, List<String>> UUID_TO_BOOKS = new LinkedHashMap<>();

    /*
    *  This is a mess right now because of character testing.
     */
/*
    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Parzival");
        register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "Grand");
        register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "Katya");
        register(UUID.fromString("3e638c8b-6f1c-4458-9991-7162d57236b0"), "Mackenzie");
        register(UUID.fromString("370a2ab3-3d02-440f-bc6b-97ba80007942"), "Kjenta");
        register(UUID.fromString("29a8f068-b0e6-465d-be85-6f96ba9682d9"), "Valtr");
        register(UUID.fromString("a7ab8227-d991-493c-94e4-44a5a3b1ee96"), "Ace");
        register(UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Rafiu");
        register(UUID.fromString("be2c12ba-7f16-4f98-8215-60edb35c183e"), "Lucina");
        register(UUID.fromString("b8968031-ee3e-468f-8d16-33168787dfe0"), "Axel");
        register(UUID.fromString("1aa2bccb-ff81-4b7c-b658-28e67cd3568e"), "Scott");
        register(UUID.fromString("2cfdcc91-9b88-42f3-bdd1-83bf7d0ab9e1"), "Yurehhh");
        register(UUID.fromString("3e4dffc1-e008-491a-8194-cd2d6e3a5c09"), "Wett");
        register(UUID.fromString("5610ba5f-8417-4252-af3e-d16a04477ed9"), "Lavizrap");
    } */


    /** This static is uncommented in testing. Allowing me to easily test all characters in game. */

    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Parzival");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Grand");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Katya");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Mackenzie");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Kjenta");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Valtr");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Ace");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Rafiu");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Lucina");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Axel");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Scott");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Yurehhh");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Wett");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Lavizrap");
    }

    private CharacterSpellBookRegistry() {
    }

    public static void register(UUID uuid, String bookKey) {
        if (uuid == null || EMPTY_UUID.equals(uuid) || bookKey == null) {
            return;
        }

        // Keys are kept AS WRITTEN (e.g. capitalised "Parzival") because they're
        // shown to players in /character. Internal matching is case-insensitive —
        // the spell-book item path and each BOOK_KEY constant are lower-case, and
        // the assigner lower-cases the key before matching them.
        List<String> books = UUID_TO_BOOKS.computeIfAbsent(uuid, ignored -> new ArrayList<>());
        if (books.stream().noneMatch(existing -> existing.equalsIgnoreCase(bookKey))) {
            books.add(bookKey);
        }
    }

    /** Every character this UUID may play, highest/default first. Empty if none. */
    public static List<String> getBookKeys(UUID uuid) {
        List<String> books = UUID_TO_BOOKS.get(uuid);
        return books == null ? List.of() : List.copyOf(books);
    }

    /** The default character for this UUID — the first one registered. */
    public static Optional<String> getDefaultBookKey(UUID uuid) {
        List<String> books = UUID_TO_BOOKS.get(uuid);
        return (books == null || books.isEmpty()) ? Optional.empty() : Optional.of(books.get(0));
    }

    /** Whether this UUID is allowed to play the given character (case-insensitive). */
    public static boolean canPlay(UUID uuid, String bookKey) {
        return resolveKey(uuid, bookKey).isPresent();
    }

    /**
     * The registry's own spelling of a character this UUID may play, matched
     * case-insensitively — so a stored or typed {@code "katya"} resolves back to the
     * canonical {@code "Katya"} used for display. Empty if they can't play it.
     */
    public static Optional<String> resolveKey(UUID uuid, String bookKey) {
        List<String> books = UUID_TO_BOOKS.get(uuid);
        if (books == null || bookKey == null) {
            return Optional.empty();
        }
        return books.stream().filter(book -> book.equalsIgnoreCase(bookKey)).findFirst();
    }

    /** Whether this UUID has more than one character to choose between. */
    public static boolean hasMultiple(UUID uuid) {
        List<String> books = UUID_TO_BOOKS.get(uuid);
        return books != null && books.size() > 1;
    }

    /**
     * The player UUID that owns a character, matched case-insensitively on the name.
     * Empty if nobody is registered to play it.
     *
     * <p>The reverse of {@link #getBookKeys(UUID)}. It exists so other systems — Pillager
     * Plus in particular — can resolve a written character name without keeping their own
     * duplicate copy of this table. Two characters on one account (Grand and Katya) both
     * resolve to that shared UUID, which is correct: it is the same player.</p>
     */
    public static Optional<UUID> getUuidForCharacter(String bookKey) {
        if (bookKey == null || bookKey.isBlank()) {
            return Optional.empty();
        }

        String wanted = bookKey.trim();
        for (Map.Entry<UUID, List<String>> entry : UUID_TO_BOOKS.entrySet()) {
            for (String book : entry.getValue()) {
                if (book.equalsIgnoreCase(wanted)) {
                    return Optional.of(entry.getKey());
                }
            }
        }

        return Optional.empty();
    }

    /** Every registered character name, in registration order. Diagnostics only. */
    public static List<String> allCharacterNames() {
        List<String> names = new ArrayList<>();
        UUID_TO_BOOKS.values().forEach(names::addAll);
        return List.copyOf(names);
    }
}
