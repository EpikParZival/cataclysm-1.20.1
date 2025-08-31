/* package parzival.cataclysm.events;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class ProximityChatHandler implements ServerMessageEvents.AllowChatMessage {

    private static final int PROX_RANGE = 50;

    @Override
    public boolean allowChatMessage(SignedMessage signedMessage, ServerPlayerEntity sender, MessageType.Parameters parameters) {
        boolean senderIsIC = ChatModeHandler.isPlayerIC(sender.getUuid());

        Text content = signedMessage.getContent();
        String rawMessage = content.getString();

        if (senderIsIC) {
            for (ServerPlayerEntity player : sender.getServer().getPlayerManager().getPlayerList()) {
                if (player.getWorld() == sender.getWorld() &&
                        player.getPos().distanceTo(sender.getPos()) <= PROX_RANGE &&
                        ChatModeHandler.isPlayerIC(player.getUuid())) {
                    player.sendMessage(Text.literal("<" + sender.getEntityName() + "> " + rawMessage), false);
                }
            }
            return false;
        } else {
            for (ServerPlayerEntity player : sender.getServer().getPlayerManager().getPlayerList()) {
                if (!ChatModeHandler.isPlayerIC(player.getUuid())) {
                    player.sendMessage(Text.literal("<" + sender.getEntityName() + "> " + rawMessage), false);
                }
            }
            return false;
        }
    }
} */
