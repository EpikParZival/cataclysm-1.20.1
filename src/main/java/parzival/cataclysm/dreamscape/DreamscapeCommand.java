package parzival.cataclysm.dreamscape;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /dreamscape}, for operators: list the scenes, send someone in, wake them, rebuild a scene, and
 * {@code where} — the position inside the scene, in the export's coordinates, for placing a spawn or exit.
 */
final class DreamscapeCommand {

    private DreamscapeCommand() {
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("dreamscape")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("list").executes(DreamscapeCommand::list))
                .then(CommandManager.literal("enter")
                        .then(CommandManager.argument("scene", StringArgumentType.word())
                                .suggests((context, builder) -> CommandSource.suggestMatching(
                                        DreamScenes.all().stream().map(DreamScene::id), builder))
                                .executes(context -> enter(context, List.of(context.getSource().getPlayerOrThrow())))
                                .then(CommandManager.argument("targets", EntityArgumentType.players())
                                        .executes(context -> enter(context, EntityArgumentType.getPlayers(context, "targets"))))))
                .then(CommandManager.literal("wake")
                        .executes(context -> wake(context, List.of(context.getSource().getPlayerOrThrow())))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> wake(context, EntityArgumentType.getPlayers(context, "targets")))))
                .then(CommandManager.literal("rebuild")
                        .then(CommandManager.argument("scene", StringArgumentType.word())
                                .suggests((context, builder) -> CommandSource.suggestMatching(
                                        DreamScenes.all().stream().map(DreamScene::id), builder))
                                .executes(DreamscapeCommand::rebuild)))
                .then(CommandManager.literal("where").executes(DreamscapeCommand::where))
                .then(CommandManager.literal("reload").executes(DreamscapeCommand::reload)));
    }

    private static int list(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        for (DreamScene scene : DreamScenes.all()) {
            String state;
            float progress = SceneBuilder.progress(scene);
            UUID occupant = DreamTravel.occupant(scene);
            if (source.getServer().getWorld(scene.worldKey()) == null) {
                state = "no world";
            } else if (progress >= 0.0F) {
                state = "building " + Math.round(progress * 100.0F) + "%";
            } else if (!SceneBuilder.isReady(source.getServer(), scene)) {
                state = "not built";
            } else if (occupant != null) {
                ServerPlayerEntity player = source.getServer().getPlayerManager().getPlayer(occupant);
                state = "dreamt by " + (player == null ? occupant.toString() : player.getName().getString());
            } else {
                state = "ready";
            }
            String tier = scene.tier().name().toLowerCase(Locale.ROOT).replace('_', ' ');
            source.sendFeedback(() -> Text.literal("#" + scene.number() + " " + scene.id() + " (" + tier + "): ")
                    .append(Text.literal(state).formatted(Formatting.GRAY)), false);
        }
        DreamscapeConfig config = DreamscapeConfig.get();
        source.sendFeedback(() -> Text.literal("Sleep: " + (config.dreaming ? Math.round(config.sleepChance * 1000.0D) / 10.0D + "% a night" : "off")
                + ", up to " + config.maxMinutes + " minutes").formatted(Formatting.DARK_GRAY), false);
        return DreamScenes.all().size();
    }

    private static int enter(CommandContext<ServerCommandSource> context, Collection<ServerPlayerEntity> players) {
        String name = StringArgumentType.getString(context, "scene");
        DreamScene scene = DreamScenes.find(name);
        if (scene == null) {
            context.getSource().sendError(Text.literal("No dreamscape called " + name));
            return 0;
        }
        int sent = 0;
        for (ServerPlayerEntity player : players) {
            Text refused = DreamTravel.enter(player, scene);
            if (refused != null) {
                context.getSource().sendError(refused);
            } else {
                sent++;
            }
        }
        int count = sent;
        if (count > 0) context.getSource().sendFeedback(() -> Text.literal("Sent " + count + " into " + scene), true);
        return count;
    }

    private static int wake(CommandContext<ServerCommandSource> context, Collection<ServerPlayerEntity> players) {
        int woken = 0;
        for (ServerPlayerEntity player : players) {
            if (!Dreamscape.isDreaming(player)) continue;
            DreamTravel.wake(player, DreamTravel.Wake.COMMAND);
            woken++;
        }
        int count = woken;
        if (count == 0) {
            context.getSource().sendError(Text.literal("Nobody there is dreaming"));
        } else {
            context.getSource().sendFeedback(() -> Text.literal("Woke " + count), true);
        }
        return count;
    }

    private static int rebuild(CommandContext<ServerCommandSource> context) {
        String name = StringArgumentType.getString(context, "scene");
        DreamScene scene = DreamScenes.find(name);
        if (scene == null) {
            context.getSource().sendError(Text.literal("No dreamscape called " + name));
            return 0;
        }
        if (DreamTravel.occupant(scene) != null) {
            context.getSource().sendError(Text.literal("Someone is in " + scene + "; wake them first"));
            return 0;
        }
        SceneBuilder.rebuild(scene);
        context.getSource().sendFeedback(() -> Text.literal("Rebuilding " + scene + "; /dreamscape list shows how far"), true);
        return 1;
    }

    private static int where(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        DreamScene scene = DreamScenes.byWorld(player.getWorld().getRegistryKey());
        if (scene == null) {
            context.getSource().sendError(Text.literal("Not in a dreamscape"));
            return 0;
        }
        Vec3d at = player.getPos().subtract(DreamScene.ORIGIN.getX(), DreamScene.ORIGIN.getY(), DreamScene.ORIGIN.getZ());
        String line = String.format(Locale.ROOT, ".spawn(%.1f, %.1f, %.1f, %.0f)  block %d %d %d",
                at.x, at.y, at.z, player.getYaw(), player.getBlockX() - DreamScene.ORIGIN.getX(),
                player.getBlockY() - DreamScene.ORIGIN.getY(), player.getBlockZ() - DreamScene.ORIGIN.getZ());
        context.getSource().sendFeedback(() -> Text.literal(scene + ": ").append(Text.literal(line).formatted(Formatting.AQUA)), false);
        return 1;
    }

    private static int reload(CommandContext<ServerCommandSource> context) {
        DreamscapeConfig.load();
        context.getSource().sendFeedback(() -> Text.literal("Reloaded config/cataclysm/dreamscape.json"), true);
        return 1;
    }
}
