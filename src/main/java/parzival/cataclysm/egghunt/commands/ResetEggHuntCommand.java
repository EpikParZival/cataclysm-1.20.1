package parzival.cataclysm.egghunt.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.egghunt.events.EggHuntHandler;

public class ResetEggHuntCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("resethunt")
                .requires(source -> source.hasPermissionLevel(2))
                .executes(ctx -> {
                    EggHuntHandler.resetEvent(ctx.getSource().getServer());
                    ctx.getSource().sendFeedback(() -> Text.literal("Egg Hunt has been reset.").formatted(Formatting.GREEN), true);
                    return 1;
                }));
    }
}
