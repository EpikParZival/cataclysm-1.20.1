package parzival.cataclysm.events;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.components.RoleplayComponent;
import parzival.cataclysm.index.CataclysmComponents;

public class ChatHandler {

    public static void register() {
        // Use ALLOW_CHAT_MESSAGE to cancel global broadcast
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            ServerPlayerEntity player = sender;
            RoleplayComponent comp = CataclysmComponents.ROLEPLAY.get(player);

            // If OOC, allow normal broadcasting
            if (!comp.isInCharacter()) {
                return true; // true = allow vanilla broadcast
            }

            // IC: Proximity-based broadcast
            double range = 30.0; // 30-block radius
            Vec3d pos = player.getPos();

            MutableText icMessage = Text.literal("§e[IC] §r").append(message.getSignedContent());

            for (ServerPlayerEntity target : player.getServer().getPlayerManager().getPlayerList()) {
                RoleplayComponent targetComp = CataclysmComponents.ROLEPLAY.get(target);

                if (!targetComp.isInCharacter()) {
                    // OOC sees everything
                    target.sendMessage(icMessage, false);
                } else if (target.getPos().distanceTo(pos) <= range) {
                    target.sendMessage(icMessage, false);
                }
            }

            // false = prevent vanilla global broadcast
            return false;
        });
    }
}
