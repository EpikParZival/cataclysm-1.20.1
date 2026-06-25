package parzival.cataclysm.egghunt.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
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
    }
}
