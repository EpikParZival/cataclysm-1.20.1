package parzival.cataclysm.character;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import parzival.cataclysm.Cataclysm;

/**
 * Which characters each real player is allowed to play, keyed by their account UUID.
 *
 * <p>A UUID can map to <b>several</b> characters — a player who has more than one switches between
 * them with {@code /character &lt;type&gt;} (see {@link CharacterSelectionManager}). Registration
 * order is significant: the first character registered for a UUID is that player's <b>default</b>,
 * used until they pick another and after a reset.</p>
 *
 * <h2>A character has two names, and they are not interchangeable</h2>
 * <p>The <b>key</b> is what the rest of the mod matches on, and it is not free text. It has to equal
 * the character's {@code BOOK_KEY} constant and the path its spell book is registered under in
 * {@code CataclysmSpellBooks} — {@code cataclysm:character/<key>_spell_book} — and it is also what
 * {@link CharacterFaces#faceUuid} hashes into a face's identity and what {@link CharacterAppearances}
 * files a saved skin and kit under. Change a key and the book resolves to Spell Engine's plain book
 * instead of the character's, every {@code hasEquippedAssignedBook} check answers no, the ability
 * tick finds nobody to tick and the power slots come up empty — leaving a player holding a book
 * connected to nothing, which is exactly what renaming them once did.</p>
 *
 * <p>The <b>display name</b> is what players read and type: the account's username, where the two
 * differ. It is accepted as an alias everywhere a name is, so both spellings work, and it is the one
 * shown by {@code /character} and worn by the character's face.</p>
 *
 * <p>Keeping the two apart is the whole point. A name that has to be right for the machinery and
 * pleasant for people is a name that will eventually be edited for the second reason and break the
 * first, silently, the way it did here.</p>
 */
public final class CharacterSpellBookRegistry {

    private static final UUID EMPTY_UUID = new UUID(0L, 0L);

    /**
     * How long a display name may be.
     *
     * <p>Not a style rule. A character's face is worn as a {@code GameProfile}, and the tab-list
     * packet writes a profile's name with a hard 16-character limit, so a longer one throws while
     * the packet is being encoded — which disconnects everybody who can see that face rather than
     * the person who wrote it. Anything over the limit falls back to the key and says so in the
     * log.</p>
     */
    private static final int MAX_DISPLAY_NAME = 16;

    /**
     * One playable character.
     *
     * @param key     the canonical spelling — must match the character's {@code BOOK_KEY}
     * @param display what players see and may type instead, usually the account's username
     */
    public record Entry(String key, String display) {}

    /** Insertion-ordered so the first-registered character stays the default. */
    private static final Map<UUID, List<Entry>> UUID_TO_BOOKS = new LinkedHashMap<>();

    /*
     * The live roster. The key in the middle is fixed by the code; the username on the right is free
     * to change, and changing it is the supported way to rename somebody.
     */
    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Parzival", "EpikParzival");
        register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "Grand", "KaiserGrand");
        register(UUID.fromString("3e638c8b-6f1c-4458-9991-7162d57236b0"), "Mackenzie", "MackenzieTheGoat");
        register(UUID.fromString("370a2ab3-3d02-440f-bc6b-97ba80007942"), "Kjenta", "Krafty_Kjenta");
        register(UUID.fromString("29a8f068-b0e6-465d-be85-6f96ba9682d9"), "Valtr", "valtrbeton");
        register(UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Illager", "Rafiu9");
        register(UUID.fromString("a7ab8227-d991-493c-94e4-44a5a3b1ee96"), "Ace", "Acenunski");
        register(UUID.fromString("b8968031-ee3e-468f-8d16-33168787dfe0"), "Axel", "SuperAxelDoom");
        register(UUID.fromString("1aa2bccb-ff81-4b7c-b658-28e67cd3568e"), "Scott", "scottpower12");
        register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "Katya", "MajorKatya");
        register(UUID.fromString("2cfdcc91-9b88-42f3-bdd1-83bf7d0ab9e1"), "Yurehhh", "JustYurehhh");
        register(UUID.fromString("3e4dffc1-e008-491a-8194-cd2d6e3a5c09"), "Wett", "Wettpoes67");
        register(UUID.fromString("be2c12ba-7f16-4f98-8215-60edb35c183e"), "Lucina", "DreamingLucina");
        register(UUID.fromString("5610ba5f-8417-4252-af3e-d16a04477ed9"), "Lavizrap", "LavizrapKipe");
    }

    /** This static is uncommented in testing. Allowing me to easily test all characters in game. */
/*
    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Parzival", "EpikParzival");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Grand", "KaiserGrand");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Mackenzie", "MackenzieTheGoat");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Kjenta", "Krafty_Kjenta");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Valtr", "valtrbeton");
        register(UUID.fromString("51d795cf-b240-485c-bf52-fd291e9b79aa"), "Illager", "Rafiu9");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Ace", "acenunski");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Axel", "SuperAxelDoom");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Scott", "scottpower12");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Katya", "MajorKatya");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Yurehhh", "JustYurehhh");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Wett", "Wettpoes67");
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "Lucina", "DreamingLucina");
        register(UUID.fromString("5610ba5f-8417-4252-af3e-d16a04477ed9"), "Lavizrap", "LavizrapKipe");
    }
*/

    private CharacterSpellBookRegistry() {
    }

    /** A character whose username is its own name. */
    public static void register(UUID uuid, String bookKey) {
        register(uuid, bookKey, bookKey);
    }

    /**
     * Registers a character under the key the mod matches on and the name people read.
     *
     * <p>Keys are kept AS WRITTEN (e.g. capitalised "Parzival"): everything compares them
     * case-insensitively, since the spell-book item path and each {@code BOOK_KEY} constant are
     * lower-case and the assigner lower-cases before matching.</p>
     */
    public static void register(UUID uuid, String bookKey, String displayName) {
        if (uuid == null || EMPTY_UUID.equals(uuid) || bookKey == null) {
            return;
        }

        List<Entry> books = UUID_TO_BOOKS.computeIfAbsent(uuid, ignored -> new ArrayList<>());
        if (books.stream().anyMatch(existing -> existing.key().equalsIgnoreCase(bookKey))) {
            return;
        }

        books.add(new Entry(bookKey, usable(bookKey, displayName)));
    }

    /** A display name that can actually be worn, or the key when the given one cannot be. */
    private static String usable(String bookKey, String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return bookKey;
        }

        String trimmed = displayName.trim();
        if (trimmed.length() <= MAX_DISPLAY_NAME) {
            return trimmed;
        }

        Cataclysm.LOGGER.warn(
                "[Character] '{}' is {} characters and a worn name may be at most {}; showing '{}' instead",
                trimmed, trimmed.length(), MAX_DISPLAY_NAME, bookKey);
        return bookKey;
    }

    /** Every character this UUID may play, default first. Keys, not display names. Empty if none. */
    public static List<String> getBookKeys(UUID uuid) {
        return entries(uuid).stream().map(Entry::key).toList();
    }

    /** The same roster as it should be read: display names, default first. */
    public static List<String> getDisplayNames(UUID uuid) {
        return entries(uuid).stream().map(Entry::display).toList();
    }

    /** The default character for this UUID — the first one registered. */
    public static Optional<String> getDefaultBookKey(UUID uuid) {
        List<Entry> books = entries(uuid);
        return books.isEmpty() ? Optional.empty() : Optional.of(books.get(0).key());
    }

    /** Whether this UUID is allowed to play the given character, under either of its names. */
    public static boolean canPlay(UUID uuid, String name) {
        return resolveKey(uuid, name).isPresent();
    }

    /**
     * The canonical key of a character this UUID may play, matched case-insensitively against
     * <b>both</b> of its names — so a typed or stored {@code "katya"}, and the username
     * {@code "MajorKatya"}, both resolve back to {@code "Katya"}. Empty if they can't play it.
     *
     * <p>Accepting the display name here is what lets somebody be renamed without stranding the
     * choices already saved under the old spelling in {@code character_selection.dat}.</p>
     */
    public static Optional<String> resolveKey(UUID uuid, String name) {
        if (name == null) {
            return Optional.empty();
        }

        return entries(uuid).stream()
                .filter(entry -> matches(entry, name))
                .map(Entry::key)
                .findFirst();
    }

    /** What to call a character when showing it, given either of its names. */
    public static String displayName(String name) {
        return find(name).map(Entry::display).orElse(name);
    }

    /** Whether this UUID has more than one character to choose between. */
    public static boolean hasMultiple(UUID uuid) {
        return entries(uuid).size() > 1;
    }

    /**
     * The player UUID that owns a character, matched case-insensitively on either of its names.
     * Empty if nobody is registered to play it.
     *
     * <p>The reverse of {@link #getBookKeys(UUID)}. It exists so other systems — Pillager Plus in
     * particular — can resolve a written character name without keeping their own duplicate copy of
     * this table. Two characters on one account (Grand and Katya) both resolve to that shared UUID,
     * which is correct: it is the same player.</p>
     */
    public static Optional<UUID> getUuidForCharacter(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }

        for (Map.Entry<UUID, List<Entry>> owner : UUID_TO_BOOKS.entrySet()) {
            for (Entry entry : owner.getValue()) {
                if (matches(entry, name)) {
                    return Optional.of(owner.getKey());
                }
            }
        }

        return Optional.empty();
    }

    /**
     * The canonical key of any registered character, whoever plays it, under either of its names. Empty if there is
     * no such character. For operators, who may play anyone ({@link CharacterSelectionManager#canPlay(
     * net.minecraft.server.network.ServerPlayerEntity, String)}).
     */
    public static Optional<String> resolveAnyKey(String name) {
        return find(name).map(Entry::key);
    }

    /** Every registered character under the name people know it by, each once, in registration order. */
    public static List<String> allDisplayNames() {
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        UUID_TO_BOOKS.values().forEach(books -> books.forEach(entry -> names.add(entry.display())));
        return List.copyOf(names);
    }

    /** Every registered character key, in registration order. Faces and diagnostics. */
    public static List<String> allCharacterNames() {
        List<String> names = new ArrayList<>();
        UUID_TO_BOOKS.values().forEach(books -> books.forEach(entry -> names.add(entry.key())));
        return List.copyOf(names);
    }

    private static List<Entry> entries(UUID uuid) {
        List<Entry> books = UUID_TO_BOOKS.get(uuid);
        return books == null ? List.of() : List.copyOf(books);
    }

    private static Optional<Entry> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }

        return UUID_TO_BOOKS.values().stream()
                .flatMap(List::stream)
                .filter(entry -> matches(entry, name))
                .findFirst();
    }

    private static boolean matches(Entry entry, String name) {
        String wanted = name.trim();
        return entry.key().equalsIgnoreCase(wanted) || entry.display().equalsIgnoreCase(wanted);
    }
}
