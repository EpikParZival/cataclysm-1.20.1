package parzival.cataclysm.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.events.KingsRaidManager;

public class StartKingsRaidCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("kingsraid")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("start")
                        .executes(context -> {
                            ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                            ServerWorld world = player.getServerWorld();
                            BlockPos center = player.getBlockPos();

                            boolean started = KingsRaidManager.startRaid(world, center, player.getUuid());

                            if (started) {
                                context.getSource().sendFeedback(
                                        () -> Text.literal("Started a King's Raid at your position.").formatted(Formatting.RED),
                                        true
                                );
                                return 1;
                            }

                            context.getSource().sendError(Text.literal("A King's Raid is already active nearby."));
                            return 0;
                        }))
                .then(CommandManager.literal("stopall")
                        .executes(context -> {
                            KingsRaidManager.clearAllRaids();
                            context.getSource().sendFeedback(
                                    () -> Text.literal("Cleared all active King's Raids.").formatted(Formatting.YELLOW),
                                    true
                            );
                            return 1;
                        })));
    }
}