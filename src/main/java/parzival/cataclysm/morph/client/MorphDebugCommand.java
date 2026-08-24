package parzival.cataclysm.morph.client;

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

import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTraits;
import parzival.cataclysm.morph.client.render.FormClipProvider;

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
                                .executes(ctx -> toggleClipDiagnostics(ctx.getSource())))));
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
            source.sendFeedback(Text.literal("    " + id + " is not a generated image — nothing to dump")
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

        source.sendFeedback(Text.literal("— morph state as this client sees it —")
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
                        ? "clip logging ON — run one transformation, then turn it off"
                        : "clip logging off")
                .formatted(FormClipProvider.DIAGNOSE ? Formatting.GREEN : Formatting.GRAY));
        return 1;
    }

    private static String describe(Entity entity) {
        return entity instanceof PlayerEntity player
                ? player.getGameProfile().getName()
                : entity.getType().toString();
    }
}
