/* package parzival.cataclysm.events;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ChatModeHandler {
    private static final ConcurrentHashMap<UUID, Boolean> playerChatModes = new ConcurrentHashMap<>();

    public static void setPlayerIC(UUID playerUUID, boolean isIC) {
        playerChatModes.put(playerUUID, isIC);
    }

    public static boolean isPlayerIC(UUID playerUUID) {
        return playerChatModes.getOrDefault(playerUUID, false);
    }
} */