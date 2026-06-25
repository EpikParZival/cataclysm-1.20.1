package parzival.cataclysm.character.type.rafiu.pillager_king.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;
import parzival.cataclysm.character.type.rafiu.pillager_king.RoyalRaidManager;

public class StartKingsRaidCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("kingsraid")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("start")
                        .then(CommandManager.literal("gold")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.GOLD)))
                        .then(CommandManager.literal("diamond")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.DIAMOND)))
                        .then(CommandManager.literal("netherite")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.NETHERITE)))
                        .then(CommandManager.literal("royal")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.GOLD)))
                        .then(CommandManager.literal("prince")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.DIAMOND)))
                        .then(CommandManager.literal("king")
                                .executes(context -> executeStartRaid(context.getSource(), RaidHornTier.NETHERITE)))));
    }

    private static int executeStartRaid(ServerCommandSource source, RaidHornTier tier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        BlockPos center = player.getBlockPos();

        boolean started = RoyalRaidManager.startRaid(world, center, player.getUuid(), tier);

        if (started) {
            source.sendFeedback(
                    () -> Text.literal("Started " + tier.getDisplayName() + " at your position.")
                            .formatted(tier.getFormatting(), Formatting.BOLD),
                    true
            );
            return 1;
        }

        source.sendError(Text.literal("A raid is already active nearby."));
        return 0;
    }
}