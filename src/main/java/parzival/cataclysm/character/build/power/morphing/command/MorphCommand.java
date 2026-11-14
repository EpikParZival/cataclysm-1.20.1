package parzival.cataclysm.character.build.power.morphing.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.block.Block;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.RegistryEntryArgumentType;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTargets;

/**
 * {@code /morph} — the testing interface for the morph system.
 *
 * <p>Deliberately operator-gated and deliberately not the shipping UX: the intended trigger is a
 * spell on Parzival's book. This exists so the forms can be iterated on without needing the spell
 * plumbing to exist first, and it should keep working afterwards as an admin tool.</p>
 *
 * <pre>
 * /morph mob &lt;entity type&gt;
 * /morph player &lt;name&gt;
 * /morph block &lt;block&gt;
 * /morph off
 * </pre>
 */
public final class MorphCommand {

    private MorphCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("morph")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("mob")
                                .then(CommandManager.argument("type",
                                                RegistryEntryArgumentType.registryEntry(registryAccess, RegistryKeys.ENTITY_TYPE))
                                        // The registry argument would otherwise offer every entity
                                        // type there is, most of which are markers and hitboxes.
                                        .suggests((ctx, builder) ->
                                                CommandSource.suggestIdentifiers(
                                                        MorphTargets.allowedIds(ctx.getSource().getWorld()), builder))
                                        .executes(ctx -> morphMob(ctx.getSource(),
                                                RegistryEntryArgumentType.getRegistryEntry(ctx, "type", RegistryKeys.ENTITY_TYPE)
                                                        .value()))))
                        .then(CommandManager.literal("player")
                                .then(CommandManager.argument("name", StringArgumentType.word())
                                        .executes(ctx -> morphPlayer(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "name")))))
                        .then(CommandManager.literal("block")
                                .then(CommandManager.argument("block",
                                                RegistryEntryArgumentType.registryEntry(registryAccess, RegistryKeys.BLOCK))
                                        .executes(ctx -> morphBlock(ctx.getSource(),
                                                RegistryEntryArgumentType.getRegistryEntry(ctx, "block", RegistryKeys.BLOCK)
                                                        .value()))))
                        .then(CommandManager.literal("off")
                                .executes(ctx -> unmorph(ctx.getSource())))
                        .then(CommandManager.literal("resync")
                                .executes(ctx -> resync(ctx.getSource())))));
    }

    private static int morphMob(ServerCommandSource source, EntityType<?> type) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) return 0;

        // Suggestions already hide these, but the argument still accepts anything typed in full.
        if (!MorphTargets.isAllowed(type, player.getWorld())) {
            source.sendError(Text.literal(
                    EntityType.getId(type) + " isn't something you can wear."));
            return 0;
        }

        return applyAndReport(source, player, MorphState.ofEntity(type));
    }

    /**
     * Resolves the name against players currently online. An offline lookup would need the Mojang
     * profile cache and can fail or block, which is not something a test command should do.
     */
    private static int morphPlayer(ServerCommandSource source, String name) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) return 0;

        // A character before an online player, so `/morph player Grand` puts on the character rather than
        // failing for want of an account by that name. See CharacterFaces.
        java.util.Optional<String> character =
                parzival.cataclysm.character.CharacterFaces.canonicalKey(name);
        if (character.isPresent()) {
            return applyAndReport(source, player, MorphState.ofPlayer(
                    parzival.cataclysm.character.CharacterFaces.profile(character.get())));
        }

        ServerPlayerEntity target = source.getServer().getPlayerManager().getPlayer(name);
        if (target == null) {
            source.sendError(Text.literal("No online player named '" + name + "'."));
            return 0;
        }

        GameProfile profile = target.getGameProfile();
        return applyAndReport(source, player, MorphState.ofPlayer(profile));
    }

    private static int morphBlock(ServerCommandSource source, Block block) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) return 0;

        // Same rule as the menu, operators included: an invisible block is not a disguise.
        if (!MorphTargets.isAllowed(block.getDefaultState())) {
            source.sendError(Text.literal(block.getName().getString()
                    + " can't be worn: nothing would be drawn, so you would just be invisible."));
            return 0;
        }

        return applyAndReport(source, player, MorphState.ofBlock(block.getDefaultState()));
    }

    private static int unmorph(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        if (player == null) return 0;

        MorphManager.clear(player);
        source.sendFeedback(() -> Text.literal("Reverted to your own form.").formatted(Formatting.GRAY), false);
        return 1;
    }

    /**
     * Pushes every active morph out again. A diagnostic first and a fix second — see
     * {@link MorphManager#resyncAll}.
     */
    private static int resync(ServerCommandSource source) {
        int sent = MorphManager.resyncAll(source.getServer());
        source.sendFeedback(() -> Text.literal("Re-sent " + sent + " morph(s) to everyone tracking.")
                .formatted(Formatting.GRAY), false);
        return sent;
    }

    private static int applyAndReport(ServerCommandSource source, ServerPlayerEntity player, MorphState state) {
        if (!MorphManager.apply(player, state)) {
            source.sendError(Text.literal("Not enough room here to become a " + state + "."));
            return 0;
        }

        source.sendFeedback(() -> Text.literal("Morphed into " + state + ".").formatted(Formatting.LIGHT_PURPLE), false);
        return 1;
    }
}
