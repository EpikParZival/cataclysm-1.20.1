/* package parzival.cataclysm.commands;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import parzival.cataclysm.events.ChatModeHandler;

public class RoleplayCommands {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("ic").executes(ctx -> {
                return toggleIC(ctx, true);
            }));
            dispatcher.register(CommandManager.literal("ooc").executes(ctx -> {
                return toggleIC(ctx, false);
            }));
            dispatcher.register(CommandManager.literal("in-character").executes(ctx -> {
                return toggleIC(ctx, true);
            }));
            dispatcher.register(CommandManager.literal("out-of-character").executes(ctx -> {
                return toggleIC(ctx, false);
            }));
        });
    }

    private static int toggleIC(CommandContext<ServerCommandSource> ctx, boolean isIC) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayer();
        ChatModeHandler.setPlayerIC(player.getUuid(), isIC);

        ctx.getSource().sendFeedback(() -> {
            return net.minecraft.text.Text.literal(isIC ? "You are now In-Character!" : "You are now Out-Of-Character!");
        }, false);
        return 1;
    }
} */
