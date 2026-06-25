package parzival.cataclysm.egghunt.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.egghunt.events.EggHuntHandler;


public class EggHuntCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("count-me-in")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    EggHuntHandler.addParticipant(player);
                    return 1;
                }));

        dispatcher.register(CommandManager.literal("cmi")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    EggHuntHandler.addParticipant(player);
                    return 1;
                }));

        dispatcher.register(CommandManager.literal("count-me-out")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    boolean removed = EggHuntHandler.removeParticipant(player);
                    if (!removed) {
                        player.sendMessage(EggHuntHandler.NOT_PARTICIPANT_MSG, false);
                    }
                    return 1;
                }));

        dispatcher.register(CommandManager.literal("cmo")
                .executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    boolean removed = EggHuntHandler.removeParticipant(player);
                    if (!removed) {
                        player.sendMessage(EggHuntHandler.NOT_PARTICIPANT_MSG, false);
                    }
                    return 1;
                }));

        registerTimerCommand(dispatcher, "egghunttimer");
        registerTimerCommand(dispatcher, "egghunttime");
        registerTimerCommand(dispatcher, "setegghunttimer");
    }

    private static void registerTimerCommand(CommandDispatcher<ServerCommandSource> dispatcher, String commandName) {
        dispatcher.register(CommandManager.literal(commandName)
                .requires(source -> source.hasPermissionLevel(2))
                .executes(ctx -> {
                    int seconds = EggHuntHandler.getTimerSeconds();
                    ctx.getSource().sendFeedback(
                            () -> Text.literal("Egg Hunt timer is currently " + seconds + " seconds (" + EggHuntHandler.formatTimerSeconds(seconds) + ").")
                                    .formatted(Formatting.YELLOW),
                            false
                    );
                    return 1;
                })
                .then(CommandManager.argument("seconds", IntegerArgumentType.integer(1, Integer.MAX_VALUE / 20))
                        .executes(ctx -> {
                            int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
                            EggHuntHandler.setTimerSeconds(ctx.getSource().getServer(), seconds);
                            ctx.getSource().sendFeedback(
                                    () -> Text.literal("Egg Hunt timer set to " + seconds + " seconds (" + EggHuntHandler.formatTimerSeconds(seconds) + ").")
                                            .formatted(Formatting.GREEN),
                                    true
                            );
                            return 1;
                        })));
    }
}
