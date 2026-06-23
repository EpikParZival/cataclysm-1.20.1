package parzival.cataclysm.scythe.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import parzival.cataclysm.scythe.ScythePinning;

public final class ScytheKeybindHandler {
    private static boolean jumpWasDown = false;

    private ScytheKeybindHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                jumpWasDown = false;
                return;
            }

            while (client.options.jumpKey.wasPressed()) {
                // Drain vanilla repeat presses. We use our own rising-edge check below so holding space
                // cannot spam the escape packet while pinned.
            }

            boolean jumpDown = client.options.jumpKey.isPressed();
            boolean pinned = ScythePinning.isPlayerPinned(client.player);

            if (pinned && jumpDown && !jumpWasDown) {
                ScytheRecallClientNetworking.sendPinnedJumpEscapeToServer();
            }

            jumpWasDown = jumpDown;
        });
    }
}
