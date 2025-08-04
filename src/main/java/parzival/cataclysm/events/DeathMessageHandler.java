package parzival.cataclysm.events;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class DeathMessageHandler {

    private static final int PROX_RANGE = 50;

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity instanceof ServerPlayerEntity deadPlayer)) {
                return;
            }

            boolean deadIsIC = ChatModeHandler.isPlayerIC(deadPlayer.getUuid());

            Text deathMessage = deadPlayer.getDamageTracker().getDeathMessage();

            for (ServerPlayerEntity player : deadPlayer.getServer().getPlayerManager().getPlayerList()) {
                boolean viewerIsIC = ChatModeHandler.isPlayerIC(player.getUuid());

                if (viewerIsIC) {
                    if (player.getWorld() == deadPlayer.getWorld() &&
                            player.getPos().distanceTo(deadPlayer.getPos()) <= PROX_RANGE) {
                        player.sendMessage(deathMessage, false);
                    }
                } else {
                    player.sendMessage(deathMessage, false);
                }
            }

            // Optional: suppress vanilla broadcast using gamerule
            // server.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES).set(false, server);
        });
    }
}
