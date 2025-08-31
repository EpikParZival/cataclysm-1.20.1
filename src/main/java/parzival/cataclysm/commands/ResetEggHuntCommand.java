/* package parzival.cataclysm.commands;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import parzival.cataclysm.events.EggHuntHandler;

public class ResetEggHuntCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated, environment) -> {
            dispatcher.register(
                    CommandManager.literal("resethunt")
                            .requires(source -> source.hasPermissionLevel(2)) // OP only
                            .executes(context -> {
                                MinecraftServer server = context.getSource().getServer();
                                EggHuntHandler.eventCompleted = false;
                                EggHuntHandler.saveState(server);

                                context.getSource().sendFeedback(
                                        () -> Text.literal("Egg Hunt event has been reset."),
                                        false
                                );

                                return 1;
                            })
            );
        });
    }
} */
