package parzival.cataclysm.character;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class CharacterSpellBookRegistry {
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);
    private static final Map<UUID, String> UUID_TO_BOOK = new HashMap<>();

    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), "parzival"); //c37deccd-59ad-438a-9b97-7db2816b92ea
    //    register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "grand");
        register(UUID.fromString("3e638c8b-6f1c-4458-9991-7162d57236b0"), "mackenzie");
        register(UUID.fromString("370a2ab3-3d02-440f-bc6b-97ba80007942"), "kjenta");
        register(UUID.fromString("29a8f068-b0e6-465d-be85-6f96ba9682d9"), "valtr");
        register(UUID.fromString("a7ab8227-d991-493c-94e4-44a5a3b1ee96"), "ace");
        register(UUID.fromString("5610ba5f-8417-4252-af3e-d16a04477ed9"), "rafiu"); //51d795cf-b240-485c-bf52-fd291e9b79aa
        register(UUID.fromString("8638b93a-1f8a-4900-b7a8-0602315de950"), "katya");
        register(UUID.fromString("be2c12ba-7f16-4f98-8215-60edb35c183e"), "lucina");
        register(UUID.fromString("b8968031-ee3e-468f-8d16-33168787dfe0"), "axel");
        register(UUID.fromString("1aa2bccb-ff81-4b7c-b658-28e67cd3568e"), "scott");
        register(UUID.fromString("a2aa3e5c-f175-4327-95fe-ae8e35927689"), "alys");
        register(UUID.fromString("2cfdcc91-9b88-42f3-bdd1-83bf7d0ab9e1"), "yureh");
    //    register(UUID.fromString("5610ba5f-8417-4252-af3e-d16a04477ed9"), "lavizrap");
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