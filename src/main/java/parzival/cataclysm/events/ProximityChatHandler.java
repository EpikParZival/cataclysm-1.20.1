package parzival.cataclysm.events;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class ProximityChatHandler implements ServerMessageEvents.AllowChatMessage {

    private static final int PROX_RANGE = 50;

    @Override
    public boolean allowChatMessage(SignedMessage signedMessage, ServerPlayerEntity sender, MessageType.Parameters parameters) {
        boolean isIC = ChatModeHandler.isPlayerIC(sender.getUuid());

        // Global chat if not in IC
        if (!isIC) {
            return true;
        }

        // Proximity chat
        Text content = signedMessage.getContent();
        String rawMessage = content.getString();

        for (ServerPlayerEntity player : sender.getServer().getPlayerManager().getPlayerList()) {
            if (player.getWorld() == sender.getWorld()) {
                double dist = player.getPos().distanceTo(sender.getPos());
                if (dist <= PROX_RANGE) {
                    player.sendMessage(Text.literal("<" + sender.getEntityName() + "> " + rawMessage), false);
                }
            }
        }

        // Block vanilla global broadcast
        return false;
    }
}
