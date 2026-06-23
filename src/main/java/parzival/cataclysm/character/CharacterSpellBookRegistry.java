package parzival.cataclysm.character;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class CharacterSpellBookRegistry {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);
    private static final Map<UUID, String> UUID_TO_BOOK = new HashMap<>();

    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "parzival");

        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "grand");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "mackenzie");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "kjenta");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "valtr");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "ace");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "rafiu");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "katya");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "lucina");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "axel");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "scott");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "alys");
        register(UUID.fromString("00000000-0000-0000-0000-000000000000"), "yureh");
    }

    private CharacterSpellBookRegistry() {
    }

    public static void register(UUID uuid, String bookKey) {
        if (uuid == null || EMPTY_UUID.equals(uuid)) {
            return;
        }

        UUID_TO_BOOK.put(uuid, bookKey);
    }

    public static Optional<String> getBookKey(UUID uuid) {
        return Optional.ofNullable(UUID_TO_BOOK.get(uuid));
    }
}