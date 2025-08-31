/* package parzival.cataclysm.events;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class ProximityDeathHandler {

    private static final int PROX_RANGE = 50;

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity instanceof ServerPlayerEntity deadPlayer)) return;

            Text deathMessage = deadPlayer.getDamageTracker().getDeathMessage();

            for (ServerPlayerEntity viewer : deadPlayer.getServer().getPlayerManager().getPlayerList()) {
                boolean viewerIC = ChatModeHandler.isPlayerIC(viewer.getUuid());

                if (viewerIC) {
                    if (viewer.getWorld() == deadPlayer.getWorld() &&
                            viewer.getPos().distanceTo(deadPlayer.getPos()) <= PROX_RANGE &&
                            ChatModeHandler.isPlayerIC(viewer.getUuid())) {
                        viewer.sendMessage(deathMessage, false);
                    }
                } else {
                    if (!ChatModeHandler.isPlayerIC(viewer.getUuid())) {
                        viewer.sendMessage(deathMessage, false);
                    }
                }
            }
        });
    }
} */
