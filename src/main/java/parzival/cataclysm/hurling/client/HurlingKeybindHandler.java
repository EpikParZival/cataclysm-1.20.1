package parzival.cataclysm.hurling.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import parzival.cataclysm.hurling.HurlingPinning;

public final class HurlingKeybindHandler {
    private HurlingKeybindHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                return;
            }

            while (client.options.jumpKey.wasPressed()) {
                if (HurlingPinning.isPlayerPinned(client.player)) {
                    HurlingRecallClientNetworking.sendPinnedJumpEscapeToServer();
                }
            }
        });
    }
}
