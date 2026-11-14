package parzival.cataclysm.character.build.power.morphing.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import java.util.stream.Collectors;
import net.minecraft.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;
import parzival.cataclysm.character.build.power.morphing.client.render.FormClipProvider;

/**
 * {@code /morphdebug} — what <em>this</em> client believes about everyone's form.
 *
 * <p>Built because two clients were seen disagreeing about whether a player was morphed, and nothing
 * available could tell the two halves of that apart. The server knows what it sent; only the client
 * knows what it received, whether it managed to build a proxy from it, and what body it derived. A
 * server-side command cannot answer any of those, which is why this one is client-side and prints
 * locally rather than reporting to anybody.</p>
 *
 * <p>Reading it on the client that looks wrong: <b>form NONE</b> means the packet never arrived or
 * never applied — a delivery problem. <b>A form but proxy=null</b> means it arrived and the proxy
 * failed to build, so the renderer falls through and draws the plain player — a build problem.
 * <b>A form and a proxy</b> means the state is fine and the fault is further down, in drawing.</p>
 */
public final class MorphDebugCommand {

    private MorphDebugCommand() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("morphdebug")
                        .executes(ctx -> report(ctx.getSource()))
                        .then(ClientCommandManager.literal("dumpskins")
                                .executes(ctx -> dumpSkins(ctx.getSource())))
                        .then(ClientCommandManager.literal("clip")
                                .executes(ctx -> toggleClipDiagnostics(ctx.getSource())))
                        .then(ClientCommandManager.literal("traits")
                                .executes(ctx -> reportTraits(ctx.getSource(), null))
                                .then(ClientCommandManager.argument("entity",
                                                com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> net.minecraft.command.CommandSource.suggestIdentifiers(
                                                net.minecraft.registry.Registries.ENTITY_TYPE.getIds(), builder))
                                        .executes(ctx -> reportTraits(ctx.getSource(),
                                                com.mojang.brigadier.arguments.StringArgumentType
                                                        .getString(ctx, "entity")))))));
    }

    /**
     * {@code /morphdebug dumpskins} — writes out the texture each nearby player is <em>actually</em>
     * being drawn with.
     *
     * <h2>Why this exists</h2>
     * <p>Several rounds were lost to reasoning about what ETF does to a skin instead of looking at the
     * result. ETF hands the renderer a texture it built in memory — {@code etf_skin:<uuid>.png} — and
     * nothing on disk or in the log says what is in it, so every question about it was answered by
     * reading bytecode and guessing. Three guesses in a row were wrong.</p>
     *
     * <p>This asks the renderer for the identifier it would return for a player, which is the end of
     * every override chain — ours and ETF's — and dumps the pixels behind it. The mod's own history has
     * the rule already: <b>for anything that looks wrong on screen, render the intermediate value rather
     * than reasoning about it.</b></p>
     *
     * <p>Only textures backed by a {@link NativeImageBackedTexture} can be dumped, which is exactly the
     * generated ones worth looking at; a plain file-backed texture is already on disk.</p>
     */
    private static int dumpSkins(FabricClientCommandSource source) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return 0;

        Path directory = client.runDirectory.toPath().resolve("morph-skin-dumps");
        try {
            Files.createDirectories(directory);
        } catch (IOException failed) {
            source.sendError(Text.literal("could not create " + directory + ": " + failed));
            return 0;
        }

        int written = 0;
        for (PlayerEntity player : client.world.getPlayers()) {
            if (!(player instanceof AbstractClientPlayerEntity client_player)) continue;

            String name = player.getGameProfile().getName();

            // The identifier the renderer ends up with, after every mixin in the chain has had its say.
            Identifier drawn = client.getEntityRenderDispatcher().getRenderer(player).getTexture(player);
            // What the player itself reports, upstream of the renderer's own overrides.
            Identifier reported = client_player.getSkinTexture();

            source.sendFeedback(Text.literal(name + ": drawn=" + drawn + "  reported=" + reported)
                    .formatted(Formatting.GOLD));

            written += dump(source, directory, name + "-drawn", drawn);
            if (!reported.equals(drawn)) {
                written += dump(source, directory, name + "-reported", reported);
            }
        }

        source.sendFeedback(Text.literal("wrote " + written + " image(s) to " + directory)
                .formatted(Formatting.GREEN));
        return written;
    }

    private static int dump(FabricClientCommandSource source, Path directory, String label, Identifier id) {
        AbstractTexture texture = MinecraftClient.getInstance().getTextureManager().getTexture(id);

        if (!(texture instanceof NativeImageBackedTexture backed) || backed.getImage() == null) {
            source.sendFeedback(Text.literal("    " + id + " is not a generated image, nothing to dump")
                    .formatted(Formatting.DARK_GRAY));
            return 0;
        }

        // Identifiers carry slashes and colons; neither survives a file name.
        Path file = directory.resolve(label.replaceAll("[^A-Za-z0-9._-]", "_") + ".png");
        try {
            backed.getImage().writeTo(file.toFile());
            source.sendFeedback(Text.literal("    wrote " + file.getFileName()).formatted(Formatting.GRAY));
            return 1;
        } catch (IOException failed) {
            source.sendError(Text.literal("    could not write " + file + ": " + failed));
            return 0;
        }
    }

    private static int report(FabricClientCommandSource source) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return 0;
        }

        source.sendFeedback(Text.literal("morph state as this client sees it")
                .formatted(Formatting.GOLD));

        int reported = 0;
        for (PlayerEntity player : client.world.getPlayers()) {
            MorphState state = player instanceof MorphHolder holder
                    ? holder.cataclysm$getMorph()
                    : MorphState.NONE;

            Entity proxy = state.isActive() ? ClientMorphs.proxyFor(player, state) : null;

            source.sendFeedback(Text.literal(String.format(
                            "%s (id %d): form=%s proxy=%s eye=%.2f drawnEye=%.2f box=%.2fx%.2f",
                            player.getGameProfile().getName(),
                            player.getId(),
                            state,
                            proxy == null ? "null" : proxy.getType().toString(),
                            MorphTraits.eyeHeightFor(player),
                            MorphEyes.drawnEyeHeight(player),
                            player.getWidth(),
                            player.getHeight()))
                    .formatted(state.isActive() ? Formatting.GREEN : Formatting.GRAY));

            // The camera half, for the local player only, because every number on it is either a
            // client-side setting or a value only this client computes.
            //
            // Added after a round of arguing about a "sprinting FOV" from screenshots, and then
            // widened when the first version answered the wrong question. Three separate things can
            // widen a view — the lens, the camera's distance and the window's shape — and a
            // screenshot shows the sum of them. This prints them apart, and prints the lens twice:
            // `pin` is what this mod asks for, `lens` is what the game came back with. They differing
            // is not a contradiction but a finding — it means something else is injected into the
            // same method and won. See MorphLensPinMixin, which is where that was caught.
            if (player == client.player) {
                float lens = ((net.minecraft.client.network.AbstractClientPlayerEntity) player)
                        .getFovMultiplier();
                float pin = MorphTraits.lensMultiplier(player, lens);
                MorphTransition transition = ((MorphHolder) player).cataclysm$getTransition();

                source.sendFeedback(Text.literal(String.format(
                                "    lens=%.3f  pin=%.3f  fovOption=%d  speed=%.4f  walkSpeed=%.4f  sprinting=%s",
                                lens,
                                pin,
                                client.options.getFov().getValue(),
                                player.getAttributeValue(
                                        net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED),
                                player.getAbilities().getWalkSpeed(),
                                player.isSprinting()))
                        .formatted(Formatting.AQUA));

                source.sendFeedback(Text.literal(String.format(
                                "    noClip=%s  noGravity=%s  flying=%s",
                                player.noClip,
                                player.hasNoGravity(),
                                player.getAbilities().flying))
                        .formatted(Formatting.AQUA));

                source.sendFeedback(Text.literal(String.format(
                                "    transition=%s  thirdPerson=%.3f  display=%dx%d (%.3f)",
                                transition.isRunning()
                                        ? transition.from() + " -> " + transition.to()
                                        : "settled",
                                virtuoel.pehkui.api.ScaleTypes.THIRD_PERSON.getScaleData(player).getScale(),
                                client.getWindow().getFramebufferWidth(),
                                client.getWindow().getFramebufferHeight(),
                                client.getWindow().getFramebufferWidth()
                                        / (float) client.getWindow().getFramebufferHeight()))
                        .formatted(Formatting.AQUA));

            }

            // The riding half. A passenger's position is never sent by the server — every client
            // derives it from the vehicle — so a client that has lost the relationship leaves the
            // rider standing where they last were. Printing both ends says which client that is.
            source.sendFeedback(Text.literal(String.format(
                            "    riding=%s  carrying=%s  pos=%.2f,%.2f,%.2f",
                            player.getVehicle() == null
                                    ? "-"
                                    : describe(player.getVehicle()),
                            player.getPassengerList().isEmpty()
                                    ? "-"
                                    : player.getPassengerList().stream().map(MorphDebugCommand::describe).toList(),
                            player.getX(), player.getY(), player.getZ()))
                    .formatted(Formatting.DARK_GRAY));
            reported++;
        }

        return reported;
    }

    /**
     * {@code /morphdebug clip} — logs what the transformation's clipper is handed and what it passes on.
     *
     * <p>Turn it on, run one transformation, turn it off. Each line is one render layer in one of the
     * three crossfade passes, with the vertices in and out.</p>
     *
     * <p>It answers the question four wrong theories skipped: whether geometry that disappears was
     * <b>discarded by the clipper</b> — it arrives and does not leave — or was <b>never drawn at
     * all</b>, in which case the fault is upstream and no amount of work in this mod will move it.</p>
     */
    private static int toggleClipDiagnostics(FabricClientCommandSource source) {
        FormClipProvider.DIAGNOSE = !FormClipProvider.DIAGNOSE;

        source.sendFeedback(Text.literal(FormClipProvider.DIAGNOSE
                        ? "clip logging ON. Run one transformation, then turn it off"
                        : "clip logging off")
                .formatted(FormClipProvider.DIAGNOSE ? Formatting.GREEN : Formatting.GRAY));
        return 1;
    }

    /**
     * {@code /morphdebug traits [entity]} — what a form of that mob would actually be given.
     *
     * <p>Flight and water-breathing cannot be asked for directly: vanilla has no "this thing flies",
     * so both are read off whatever the mob is willing to say about itself, and a modded mob that
     * says nothing readable silently gets nothing. That is why a happy ghast could not fly. Rather
     * than guess which mobs are in that position, this answers for any of them in one line, and
     * anything it gets wrong is fixed by adding the mob to {@code morph/flies} or
     * {@code morph/breathes_water} — a tag, not code.</p>
     *
     * <p>With no argument it reports the form you are wearing.</p>
     */
    private static int reportTraits(FabricClientCommandSource source, @Nullable String wanted) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return 0;

        EntityType<?> type;
        if (wanted == null || wanted.isBlank()) {
            MorphState form = client.player instanceof MorphHolder holder
                    ? holder.cataclysm$getMorph()
                    : MorphState.NONE;

            if (form.kind() != MorphState.Kind.ENTITY) {
                source.sendError(Text.literal(
                        "Not in a mob form. Pass one: /morphdebug traits minecraft:vex"));
                return 0;
            }
            type = form.entityType();
        } else {
            Identifier id = Identifier.tryParse(wanted.trim());
            EntityType<?> found = id == null
                    ? null
                    : net.minecraft.registry.Registries.ENTITY_TYPE.getOrEmpty(id).orElse(null);

            if (found == null) {
                source.sendError(Text.literal("No such entity: " + wanted));
                return 0;
            }
            type = found;
        }

        java.util.Set<MorphTraits.Trait> traits = MorphTraits.traitsOf(type, client.world);

        source.sendFeedback(Text.literal(EntityType.getId(type).toString()).formatted(Formatting.GOLD));
        source.sendFeedback(Text.literal("    " + (traits.isEmpty()
                        ? "no traits"
                        : traits.stream().map(Enum::name).sorted().collect(Collectors.joining(", "))))
                .formatted(Formatting.AQUA));

        // The two that go quiet rather than wrong, called out by name because they are the two
        // anybody is ever actually asking about.
        source.sendFeedback(Text.literal(String.format("    flies=%s  breathesWater=%s",
                        traits.contains(MorphTraits.Trait.FLIGHT),
                        traits.contains(MorphTraits.Trait.AQUATIC)))
                .formatted(Formatting.DARK_AQUA));

        return 1;
    }

    private static String describe(Entity entity) {
        return entity instanceof PlayerEntity player
                ? player.getGameProfile().getName()
                : entity.getType().toString();
    }
}
