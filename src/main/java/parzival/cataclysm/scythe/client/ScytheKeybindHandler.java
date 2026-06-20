package parzival.cataclysm.scythe.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import parzival.cataclysm.index.CataclysmKeybinds;

public final class ScytheKeybindHandler {

    private ScytheKeybindHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            while (CataclysmKeybinds.RECALL_SCYTHE.wasPressed()) {
                ScytheRecallClientNetworking.sendRecallToServer();
            }

            while (client.options.jumpKey.wasPressed()) {
                ScytheRecallClientNetworking.sendPinnedJumpEscapeToServer();
            }
        });
    }
}
