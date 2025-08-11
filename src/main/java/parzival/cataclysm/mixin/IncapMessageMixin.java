package parzival.cataclysm.mixin;

import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.server.PlayerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.events.ChatModeHandler;

import java.util.Objects;

@Mixin(ServerPlayNetworkHandler.class)
public class IncapMessageMixin {

    @Unique
    private static final double PROX_RANGE = 50.0;

    @Inject(method = "onChatMessage", at = @At("HEAD"), cancellable = true)
    private void onChatMessage(ChatMessageC2SPacket packet, CallbackInfo ci) {
        ServerPlayNetworkHandler self = (ServerPlayNetworkHandler) (Object) this;
        ServerPlayerEntity sender = self.player;
        String message = packet.chatMessage();

        if (message.toLowerCase().contains("is incapacitated!")) {
            PlayerManager manager = Objects.requireNonNull(sender.getServer()).getPlayerManager();
            Text chatText = Text.literal(message);

            for (ServerPlayerEntity player : manager.getPlayerList()) {
                if (player.getWorld() == sender.getWorld() &&
                        player.getPos().distanceTo(sender.getPos()) <= PROX_RANGE &&
                        ChatModeHandler.isPlayerIC(player.getUuid())) {
                    player.sendMessage(chatText, false);
                }
            }

            ci.cancel();
        }
    }
}
