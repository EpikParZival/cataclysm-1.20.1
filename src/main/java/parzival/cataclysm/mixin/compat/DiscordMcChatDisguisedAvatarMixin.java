package parzival.cataclysm.mixin.compat;

import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.compat.DiscordMcChatCompat;

/**
 * Discord-MC-Chat posts a disguised player's messages with the borrowed face as the webhook avatar.
 *
 * <p>The name it posts under needs nothing: it reads {@code getDisplayName}, which already answers with the
 * borrowed name. The avatar is built separately, in {@code MinecraftEventListener.getAvatarUrl}, from the
 * player's real UUID, name or skin — whichever the server's {@code avatarApi} asks for — so that one method is
 * answered here. See {@link DiscordMcChatCompat}.</p>
 *
 * <p>A server-only mod, so this only ever applies on a dedicated server. {@code @Pseudo} and
 * {@code require = 0}: without Discord-MC-Chat, or with a version that moved the method, nothing changes.</p>
 */
@Pseudo
@Mixin(targets = "com.xujiayao.discord_mc_chat.minecraft.MinecraftEventListener")
public class DiscordMcChatDisguisedAvatarMixin {

    @Inject(method = "getAvatarUrl", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void cataclysm$borrowedAvatar(PlayerEntity player, CallbackInfoReturnable<String> cir) {
        String borrowed = DiscordMcChatCompat.avatarUrl(player);
        if (borrowed != null) {
            cir.setReturnValue(borrowed);
        }
    }
}
