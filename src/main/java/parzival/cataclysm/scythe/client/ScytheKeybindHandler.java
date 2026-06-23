package parzival.cataclysm.scythe.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import parzival.cataclysm.scythe.ScythePinning;

public final class ScytheKeybindHandler {
    private ScytheKeybindHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                return;
            }

            while (client.options.jumpKey.wasPressed()) {
                if (ScythePinning.isPlayerPinned(client.player)) {
                    ScytheRecallClientNetworking.sendPinnedJumpEscapeToServer();
                }
            }
        });
    }
}
