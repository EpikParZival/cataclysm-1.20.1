package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.CharacterSpellBookRegistry;
import parzival.cataclysm.character.build.domain.overlay.vampire.ThresholdCurse;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * {@code /threshold} — owning doors, and letting Scott in.
 *
 * <ul>
 *   <li>{@code invite <player>} — opens the door they knocked at, or the one you are looking at;
 *       {@code revoke <player>} closes all of yours again; {@code refuse <player>} leaves them outside.
 *       Invite and refuse are also what the buttons in a knock message run. A player can be named by their
 *       character too — {@code /threshold revoke Scott} — which is how everyone thinks of them; see
 *       {@link #resolve}.</li>
 *   <li>{@code list} — whom you have invited, and who has invited you.</li>
 *   <li>{@code claim} · {@code unclaim} · {@code info} — for the door or trapdoor you are looking at. Claiming
 *       is how a door built before this existed becomes yours; one claimed door is enough for a whole home.</li>
 *   <li>{@code ask} — for Scott: knock on the door in front of him.</li>
 *   <li>{@code setowner <player>} — operators: give the looked-at door to someone.</li>
 * </ul>
 */
public final class ThresholdCommand {

    private static final double REACH = 6.0D;

    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
            name -> Text.literal("No player or character called '" + name + "'."));

    private ThresholdCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("threshold")
                .then(CommandManager.literal("invite")
                        .then(nameArgument("player").executes(ThresholdCommand::invite)))
                .then(CommandManager.literal("revoke")
                        .then(nameArgument("player").executes(context -> answer(context, ThresholdCurse::revoke))))
                .then(CommandManager.literal("refuse")
                        .then(nameArgument("player").executes(context -> answer(context, ThresholdCurse::refuse))))
                .then(CommandManager.literal("list").executes(ThresholdCommand::list))
                .then(CommandManager.literal("claim").executes(ThresholdCommand::claim))
                .then(CommandManager.literal("unclaim").executes(ThresholdCommand::unclaim))
                .then(CommandManager.literal("info").executes(ThresholdCommand::info))
                .then(CommandManager.literal("ask").executes(context -> {
                    ThresholdCurse.askFromCommand(context.getSource().getPlayerOrThrow());
                    return 1;
                }))
                .then(CommandManager.literal("setowner")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(nameArgument("player").executes(ThresholdCommand::setOwner))));
    }

    @FunctionalInterface
    private interface Answer {
        void apply(MinecraftServer server, UUID host, GameProfile guest);
    }

    /**
     * {@code invite} needs to know <em>which</em> door, since an invitation is to one threshold: the door
     * they knocked at, or, with nobody knocking, the one the host is looking at — otherwise there is nothing
     * to open and saying so is better than guessing.
     */
    private static int invite(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity host = context.getSource().getPlayerOrThrow();
        GameProfile guest = resolve(context, "player");
        if (guest.getId().equals(host.getUuid())) {
            context.getSource().sendError(Text.literal("You are always welcome in your own home."));
            return 0;
        }

        Long knocked = ThresholdCurse.knockedAt(host.getUuid(), guest.getId());
        long door;
        if (knocked != null) {
            door = knocked;
        } else {
            BlockPos looked = lookedAtThreshold(host);
            if (looked == null || !host.getUuid().equals(ThresholdState.get(host.getServerWorld()).getOwner(looked))) {
                context.getSource().sendError(Text.literal(
                        "Look at the door of yours you want to open, or answer a knock."));
                return 0;
            }
            door = looked.asLong();
        }

        ThresholdCurse.invite(context.getSource().getServer(), host.getUuid(), guest, door);
        return 1;
    }

    private static int answer(CommandContext<ServerCommandSource> context, Answer answer)
            throws CommandSyntaxException {
        ServerPlayerEntity host = context.getSource().getPlayerOrThrow();
        GameProfile guest = resolve(context, "player");
        if (guest.getId().equals(host.getUuid())) {
            context.getSource().sendError(Text.literal("You are always welcome in your own home."));
            return 0;
        }
        answer.apply(context.getSource().getServer(), host.getUuid(), guest);
        return 1;
    }

    /** A name argument that suggests every online player, and the character each of them is playing. */
    private static RequiredArgumentBuilder<ServerCommandSource, String> nameArgument(String name) {
        return CommandManager.argument(name, StringArgumentType.word()).suggests((context, builder) -> {
            List<String> names = new ArrayList<>();
            for (ServerPlayerEntity online : context.getSource().getServer().getPlayerManager().getPlayerList()) {
                names.add(online.getGameProfile().getName());
                CharacterSpellBookAssigner.shownAs(online).ifPresent(names::add);
            }
            // Filters by what has been typed, which builder.suggest does not: a half-typed name used to
            // leave every other name on the list.
            return CommandSource.suggestMatching(names, builder);
        });
    }

    /**
     * Who a typed name means: an online player by that name; else the player who plays a character by that
     * name; else anyone the server has seen. The character comes before the server's memory on purpose —
     * vanilla's lookup would send {@code Scott} to Mojang, which has a real account of that name, and
     * invite or revoke a stranger (seen in testing, 2026-09-18).
     */
    private static GameProfile resolve(CommandContext<ServerCommandSource> context, String argument)
            throws CommandSyntaxException {
        MinecraftServer server = context.getSource().getServer();
        String name = StringArgumentType.getString(context, argument);

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(name);
        if (online != null) return online.getGameProfile();

        // A character is whoever wears its book (2026-12-08), before the account it is registered to.
        String asked = CharacterSpellBookRegistry.resolveAnyKey(name).orElse(name);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (CharacterSpellBookAssigner.shownAs(player).filter(asked::equalsIgnoreCase).isPresent()) return player.getGameProfile();
        }

        Optional<UUID> character = CharacterSpellBookRegistry.getUuidForCharacter(name);
        if (character.isPresent()) {
            GameProfile known = ThresholdCurse.profileOf(server, character.get());
            return known != null ? known : new GameProfile(character.get(), name);
        }

        if (server.getUserCache() != null) {
            Optional<GameProfile> seen = server.getUserCache().findByName(name);
            if (seen.isPresent()) return seen.get();
        }
        throw UNKNOWN.create(name);
    }

    private static int list(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        MinecraftServer server = context.getSource().getServer();
        ThresholdInvitations invitations = ThresholdInvitations.get(server);

        String guests = invitations.guestsOf(player.getUuid()).stream()
                .map(guest -> {
                    int doors = invitations.doorCount(player.getUuid(), guest);
                    return ThresholdCurse.nameOf(server, guest)
                            + (doors == Integer.MAX_VALUE ? " (every door)" : " (" + doors + (doors == 1 ? " door)" : " doors)"));
                })
                .sorted().collect(Collectors.joining(", "));
        String hosts = names(server, invitations.hostsOf(player.getUuid()));
        context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                .append(Text.literal("You have invited in: ").formatted(Formatting.GRAY))
                .append(Text.literal(guests.isEmpty() ? "nobody" : guests).formatted(Formatting.WHITE))
                .append(Text.literal("\nYou are welcome in the homes of: ").formatted(Formatting.GRAY))
                .append(Text.literal(hosts.isEmpty() ? "nobody" : hosts).formatted(Formatting.WHITE)), false);
        return 1;
    }

    private static int claim(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        BlockPos threshold = lookedAtThreshold(player);
        if (threshold == null) {
            context.getSource().sendError(Text.literal("Look at a door or trapdoor to claim it."));
            return 0;
        }

        ThresholdState state = ThresholdState.get(world);
        UUID owner = state.getOwner(threshold);
        if (player.getUuid().equals(owner)) {
            context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                    .append(Text.literal("This door is already yours.").formatted(Formatting.GRAY)), false);
            return 1;
        }
        if (owner != null) {
            context.getSource().sendError(Text.literal("This door belongs to "
                    + ThresholdCurse.nameOf(context.getSource().getServer(), owner) + "."));
            return 0;
        }

        state.setOwner(threshold, player.getUuid());
        ThresholdCurse.forgetNear(world, threshold);
        context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                .append(Text.literal("This door is yours now, and so is the home behind it.").formatted(Formatting.GRAY)), false);
        return 1;
    }

    private static int unclaim(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        BlockPos threshold = lookedAtThreshold(player);
        if (threshold == null) {
            context.getSource().sendError(Text.literal("Look at a door or trapdoor to unclaim it."));
            return 0;
        }

        ThresholdState state = ThresholdState.get(world);
        UUID owner = state.getOwner(threshold);
        if (owner == null) {
            context.getSource().sendError(Text.literal("Nobody owns this door."));
            return 0;
        }
        if (!owner.equals(player.getUuid()) && !context.getSource().hasPermissionLevel(2)) {
            context.getSource().sendError(Text.literal("This door is not yours."));
            return 0;
        }

        state.remove(threshold.asLong());
        ThresholdCurse.forgetNear(world, threshold);
        context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                .append(Text.literal("This door belongs to nobody now.").formatted(Formatting.GRAY)), false);
        return 1;
    }

    private static int info(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        BlockPos threshold = lookedAtThreshold(player);
        if (threshold == null) {
            context.getSource().sendError(Text.literal("Look at a door or trapdoor."));
            return 0;
        }

        UUID owner = ThresholdState.get(world).getOwner(threshold);
        String ownerName = owner == null ? "nobody" : ThresholdCurse.nameOf(context.getSource().getServer(), owner);
        context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                .append(Text.literal("Owner: ").formatted(Formatting.GRAY))
                .append(Text.literal(ownerName).formatted(Formatting.WHITE)), false);

        // The shape of the home is for the owner and for operators checking the scanner.
        if (owner != null && (owner.equals(player.getUuid()) || context.getSource().hasPermissionLevel(2))) {
            Dwelling home = ThresholdCurse.rescan(world, threshold);
            context.getSource().sendFeedback(() -> Text.literal("  Home: " + home.describe()
                    + " (scanned in " + home.scanMicros / 1000.0D + " ms)").formatted(Formatting.DARK_GRAY), false);
        }
        return 1;
    }

    private static int setOwner(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        BlockPos threshold = lookedAtThreshold(player);
        if (threshold == null) {
            context.getSource().sendError(Text.literal("Look at a door or trapdoor."));
            return 0;
        }

        GameProfile newOwner = resolve(context, "player");
        ThresholdState.get(world).setOwner(threshold, newOwner.getId());
        ThresholdCurse.forgetNear(world, threshold);
        context.getSource().sendFeedback(() -> ThresholdCurse.prefix()
                .append(Text.literal("This door now belongs to " + newOwner.getName() + ".").formatted(Formatting.GRAY)), true);
        return 1;
    }

    @Nullable
    private static BlockPos lookedAtThreshold(ServerPlayerEntity player) {
        HitResult hit = player.raycast(REACH, 0.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) return null;

        BlockPos pos = blockHit.getBlockPos();
        BlockState state = player.getServerWorld().getBlockState(pos);
        return DwellingScanner.isThreshold(state) ? DwellingScanner.normalize(pos, state) : null;
    }

    private static String names(MinecraftServer server, Set<UUID> uuids) {
        return uuids.stream().map(uuid -> ThresholdCurse.nameOf(server, uuid)).sorted().collect(Collectors.joining(", "));
    }
}
