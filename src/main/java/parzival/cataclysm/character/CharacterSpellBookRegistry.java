package parzival.cataclysm.character;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class CharacterSpellBookRegistry {
    private static final Map<UUID, String> UUID_TO_BOOK = new HashMap<>();

    static {
        // register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "rafiu");
        // register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "parzival");
    }

    private CharacterSpellBookRegistry() {
    }

    public static void register(UUID uuid, String bookKey) {
        UUID_TO_BOOK.put(uuid, bookKey);
    }

    public static Optional<String> getBookKey(UUID uuid) {
        return Optional.ofNullable(UUID_TO_BOOK.get(uuid));
    }
}