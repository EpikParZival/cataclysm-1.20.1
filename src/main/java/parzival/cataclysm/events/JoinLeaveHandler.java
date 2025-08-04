package parzival.cataclysm.events;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class JoinLeaveHandler {

    private static final int PROX_RANGE = 50;

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity joiningPlayer = handler.getPlayer();
            boolean isIC = ChatModeHandler.isPlayerIC(joiningPlayer.getUuid());

            if (isIC) {
                String joinMsg = joiningPlayer.getEntityName() + " joined the game";

                for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                    if (player.getWorld() == joiningPlayer.getWorld()) {
                        if (player.getPos().distanceTo(joiningPlayer.getPos()) <= PROX_RANGE) {
                            player.sendMessage(Text.literal(joinMsg), false);
                        }
                    }
                }

                // Note: You will need to suppress the default join message somehow — fabric doesn’t provide an easy event to cancel default join messages,
                // so this may require packet interception or mixin if you want it clean.
            }
        });

        // Similar approach needed for leave and death messages
    }
}
