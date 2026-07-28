package parzival.cataclysm.character.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.CharacterSpellBookAssigner;

import java.util.List;

/**
 * {@code /character} — lets a player who has more than one character switch
 * between them. Players with a single character can see it but not change it; the
 * suggestions and validation are always scoped to the running player's own roster,
 * so no one can select a character that isn't theirs.
 */
public final class CharacterCommand {

    private CharacterCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> registerCommand(dispatcher));
    }

    private static void registerCommand(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("character")
                .executes(CharacterCommand::showCurrent)
                .then(CommandManager.argument("type", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            ServerPlayerEntity player = context.getSource().getPlayer();
                            if (player != null) {
                                for (String key : CharacterSelectionManager.getSelectableBookKeys(player.getUuid())) {
                                    builder.suggest(key);
                                }
                            }
                            return builder.buildFuture();
                        })
                        .executes(CharacterCommand::select)));
    }

    private static int showCurrent(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        List<String> available = CharacterSelectionManager.getSelectableBookKeys(player.getUuid());

        if (available.isEmpty()) {
            context.getSource().sendError(Text.literal("You have no assigned character."));
            return 0;
        }

        String active = CharacterSelectionManager.getActiveBookKey(player.getUuid()).orElse(available.get(0));
        context.getSource().sendFeedback(() -> Text.literal("Playing as ")
                .append(Text.literal(active).formatted(Formatting.AQUA)), false);

        if (available.size() > 1) {
            context.getSource().sendFeedback(() -> Text.literal("Available: ")
                    .append(Text.literal(String.join(", ", available)).formatted(Formatting.GRAY))
                    .append(Text.literal(" — /character <type>").formatted(Formatting.DARK_GRAY)), false);
        }
        return 1;
    }

    private static int select(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        String requested = StringArgumentType.getString(context, "type");

        // Matching is case-insensitive; display uses the registry's canonical
        // spelling (e.g. "Katya") so the message reads nicely whatever was typed.
        if (!CharacterSelectionManager.canPlay(player.getUuid(), requested)) {
            context.getSource().sendError(Text.literal("You can't play as '" + requested + "'."));
            return 0;
        }

        if (CharacterSelectionManager.getActiveBookKey(player.getUuid())
                .map(active -> active.equalsIgnoreCase(requested)).orElse(false)) {
            String active = CharacterSelectionManager.getActiveBookKey(player.getUuid()).orElse(requested);
            context.getSource().sendFeedback(() -> Text.literal("You're already playing as ")
                    .append(Text.literal(active).formatted(Formatting.AQUA)), false);
            return 1;
        }

        if (!CharacterSpellBookAssigner.switchActiveCharacter(player, requested)) {
            context.getSource().sendError(Text.literal("Couldn't switch to '" + requested + "'."));
            return 0;
        }

        String nowPlaying = CharacterSelectionManager.getActiveBookKey(player.getUuid()).orElse(requested);
        context.getSource().sendFeedback(() -> Text.literal("Now playing as ")
                .append(Text.literal(nowPlaying).formatted(Formatting.AQUA)), false);
        return 1;
    }
}
