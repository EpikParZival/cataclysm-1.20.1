package parzival.cataclysm.character.build.power.morphing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.mojang.authlib.GameProfile;
import java.util.Locale;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.PowerSlots;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTargets;
import parzival.cataclysm.character.build.power.morphing.MorphVariants;

/**
 * The form each shapeshifter has queued up — what the second power key will turn them into.
 *
 * <p>Held separately from {@code MorphManager} on purpose: <b>picking a form and wearing one are
 * different facts.</b> A morph ends on death and on {@code /morph off}; a choice should survive
 * both, or every death costs you a trip back through the menu to say the same thing again.</p>
 *
 * <h2>Selections are validated here, not where they are used</h2>
 * <p>{@link #SHAPESHIFT_SELECT} is the one place a client gets to name a form, so it is the one
 * place that has to distrust it. An entity has to pass {@link MorphTargets#isAllowed} — the same
 * gate {@code /morph mob} uses — and a block has to be one something actually draws
 * ({@link MorphTargets#isAllowed(net.minecraft.block.BlockState)}). {@code PLAYER} forms are refused
 * outright: the menu never offers them, and accepting an arbitrary {@code GameProfile} off the wire
 * would let a client wear a face the server never agreed to.</p>
 *
 * <p>Persisted on the {@code DragonEggTracker} pattern — debounced writes plus a save on stop,
 * rather than trusting {@code SERVER_STOPPED} alone, which discord-mc-chat can abort.</p>
 */
public final class ShapeshiftSelection {

    /** C2S: "this is the form I picked." Payload is a {@link MorphState}. */
    public static final Identifier SHAPESHIFT_SELECT = Cataclysm.id("shapeshift_select");

    /**
     * C2S: "I picked this player, by name." Carries a <b>name</b> and never a profile.
     *
     * <p>The name is a request; the {@link GameProfile} it resolves to is the server's answer.
     * Letting a client hand over a finished profile would let it pair any uuid with any name — the
     * skin cache keys on the uuid, so that is a licence to wear a face while claiming somebody
     * else's identity in anything that reads the name.</p>
     */
    public static final Identifier SHAPESHIFT_SELECT_PLAYER = Cataclysm.id("shapeshift_select_player");

    /**
     * C2S: "what does this name look like?" Answered with {@link #PREVIEW_RESULT_ID}.
     *
     * <p>The same lookup as {@link #SHAPESHIFT_SELECT_PLAYER} without committing to anything, so
     * the picker can show a face before you choose it. Deliberately a separate packet: a preview
     * must never change what you are about to turn into.</p>
     */
    public static final Identifier SHAPESHIFT_PREVIEW_PLAYER = Cataclysm.id("shapeshift_preview_player");

    private static final Identifier PREVIEW_RESULT_ID = Cataclysm.id("shapeshift_preview_result");

    /** Vanilla's own username rule: 1-16 of letters, digits and underscore. */
    private static final int MAX_NAME_LENGTH = 16;

    private static final String DATA_FILE = "cataclysm/shapeshift_selection.dat";
    private static final int SAVE_DEBOUNCE_TICKS = 20 * 10;

    private static final Map<UUID, MorphState> SELECTIONS = new HashMap<>();

    private static boolean dirty = false;
    private static long nextSaveTick = 0L;

    private ShapeshiftSelection() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(ShapeshiftSelection::loadState);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            saveState(server);
            SELECTIONS.clear();
            dirty = false;
        });

        ServerTickEvents.END_SERVER_TICK.register(ShapeshiftSelection::tickSave);

        ServerPlayNetworking.registerGlobalReceiver(SHAPESHIFT_SELECT, (server, player, handler, buf, responseSender) -> {
            // Decoded on the network thread — the buffer does not outlive this callback.
            MorphState picked = MorphState.read(buf);
            server.execute(() -> select(player, picked));
        });

        ServerPlayNetworking.registerGlobalReceiver(SHAPESHIFT_PREVIEW_PLAYER,
                (server, player, handler, buf, responseSender) -> {
                    String name = buf.readString(MAX_NAME_LENGTH);
                    server.execute(() -> previewPlayerByName(player, name));
                });

        ServerPlayNetworking.registerGlobalReceiver(SHAPESHIFT_SELECT_PLAYER,
                (server, player, handler, buf, responseSender) -> {
                    String name = buf.readString(MAX_NAME_LENGTH);
                    server.execute(() -> selectPlayerByName(player, name));
                });
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    public static MorphState get(UUID uuid) {
        MorphState state = SELECTIONS.getOrDefault(uuid, MorphState.NONE);
        // A block chosen before it was ruled out is still in the save file, and the power key would
        // otherwise go on wearing it. See MorphTargets#isAllowed(BlockState).
        if (state.kind() == MorphState.Kind.BLOCK && !MorphTargets.isAllowed(state.blockState())) {
            return MorphState.NONE;
        }
        return state;
    }

    /**
     * Records a player's choice, if it is one they are allowed to make.
     *
     * @return false if the form was refused; the caller is not told which rule it broke, because the
     *         only way to reach this with a bad form is to have written the packet by hand
     */
    public static boolean select(ServerPlayerEntity player, MorphState state) {
        if (!isSelectable(player, state)) {
            Cataclysm.LOGGER.warn("[Shapeshift] {} tried to select {}, which isn't selectable",
                    player.getGameProfile().getName(), state);
            return false;
        }

        SELECTIONS.put(player.getUuid(), state);
        markDirty();

        // The picker sends player forms by name, so they arrive through commitPlayerForm rather than
        // here — but this is the other door into the same room, and a form that came through it
        // deserves the same head start.
        parzival.cataclysm.character.build.power.morphing.MorphNetworking.broadcastPreload(player, state);
        return true;
    }

    /**
     * Resolves a username to a real profile and selects it.
     *
     * <p>Three sources, cheapest first: somebody online, then the server's {@code UserCache}, then
     * Mojang. The last is what makes "Notch" work on a server he has never touched and is not
     * whitelisted on — the lookup asks the session service, not the player list. It is also why
     * this is asynchronous: that call goes over the network and must not be made on the server
     * thread, so the result is handed back through {@code server.execute} rather than acted on
     * wherever the callback happens to land.</p>
     */
    public static void selectPlayerByName(ServerPlayerEntity player, String name) {
        if (!PowerSlots.owns(player, ShapeshiftAbility.INSTANCE)) return;

        String trimmed = name.trim();
        if (!isPlausibleUsername(trimmed)) {
            player.sendMessage(Text.translatable("message.cataclysm.shapeshift.bad_name")
                    .formatted(Formatting.RED), true);
            return;
        }

        MinecraftServer server = player.getServer();
        if (server == null) return;

        // A character before an account, because a character is what the picker offers. A character's
        // face is its own (see CharacterFaces) and never goes near the user cache or Mojang, neither of
        // which has heard of Grand.
        java.util.Optional<String> character =
                parzival.cataclysm.character.CharacterFaces.canonicalKey(trimmed);
        if (character.isPresent()) {
            commitPlayerForm(player, parzival.cataclysm.character.CharacterFaces.profile(character.get()));
            return;
        }

        // Online is both the cheapest answer and the only one guaranteed current, since a cached
        // profile can hold a name its owner has since changed.
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(trimmed);
        if (online != null) {
            commitPlayerForm(player, online.getGameProfile());
            return;
        }

        server.getUserCache().findByNameAsync(trimmed, found -> server.execute(() -> {
            if (found.isEmpty()) {
                player.sendMessage(Text.translatable("message.cataclysm.shapeshift.unknown_player", trimmed)
                        .formatted(Formatting.RED), true);
                return;
            }

            commitPlayerForm(player, found.get());
        }));
    }

    /**
     * Looks a name up and reports the uuid back, changing nothing.
     *
     * <p>Gated on owning the power like the real selection is — the lookup reaches Mojang, and an
     * un-gated one would be a name-checking oracle any client could drive.</p>
     */
    public static void previewPlayerByName(ServerPlayerEntity player, String name) {
        if (!PowerSlots.owns(player, ShapeshiftAbility.INSTANCE)) return;

        String trimmed = name.trim();
        if (!isPlausibleUsername(trimmed)) return;

        MinecraftServer server = player.getServer();
        if (server == null) return;

        java.util.Optional<String> character =
                parzival.cataclysm.character.CharacterFaces.canonicalKey(trimmed);
        if (character.isPresent()) {
            sendPreview(player, trimmed,
                    parzival.cataclysm.character.CharacterFaces.faceUuid(character.get()));
            return;
        }

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(trimmed);
        if (online != null) {
            sendPreview(player, trimmed, online.getGameProfile().getId());
            return;
        }

        server.getUserCache().findByNameAsync(trimmed, found -> server.execute(() ->
                sendPreview(player, trimmed, found.map(GameProfile::getId).orElse(null))));
    }

    private static void sendPreview(ServerPlayerEntity player, String name, java.util.UUID id) {
        PacketByteBuf buf = net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create();
        buf.writeString(name);
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeUuid(id);
        }
        ServerPlayNetworking.send(player, PREVIEW_RESULT_ID, buf);
    }

    private static void commitPlayerForm(ServerPlayerEntity player, GameProfile profile) {
        MorphState chosen = MorphState.ofPlayer(profile);
        SELECTIONS.put(player.getUuid(), chosen);
        markDirty();

        // Everyone who can see this player starts fetching the skin now, while the menu is still
        // open, rather than when the change begins. See MorphNetworking#MORPH_PRELOAD.
        parzival.cataclysm.character.build.power.morphing.MorphNetworking.broadcastPreload(player, chosen);

        player.sendMessage(Text.translatable("message.cataclysm.shapeshift.selected", profile.getName())
                .formatted(Formatting.LIGHT_PURPLE), true);
    }

    /**
     * Filters obvious rubbish before it reaches the network. Not a guarantee the account exists —
     * that is what the lookup is for — just a refusal to send free-text at Mojang on request.
     */
    private static boolean isPlausibleUsername(String name) {
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) return false;

        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
            if (!allowed) return false;
        }

        return true;
    }

    private static boolean isSelectable(ServerPlayerEntity player, MorphState state) {
        // The power itself, first. Without this anybody can write into the selection map — which
        // grants nothing, since only ShapeshiftAbility.onSecondary ever reads it and that is behind
        // the same book gate, but it is a stranger's data in a file we persist forever.
        if (!PowerSlots.owns(player, ShapeshiftAbility.INSTANCE)) return false;

        return isAllowedForm(state, player.getWorld());
    }

    /**
     * Whether {@code state} is a form anybody may be turned into, the power aside: a mob that is
     * allowed with a variant it really has, or a visible block. Kjenta's chosen forms are checked by
     * the same rule ({@code ChaosMorph}).
     */
    public static boolean isAllowedForm(MorphState state, net.minecraft.world.World world) {
        return switch (state.kind()) {
            // The variant has to exist for that mob, or a hand-written packet could put any
            // string into the save file and into every watching client's form.
            case ENTITY -> MorphTargets.isAllowed(state.entityType(), world)
                    && (state.variant() == null
                        || MorphVariants.byKey(state.entityType(), world, state.variant()) != null);
            // Anything nobody can see is a useless costume and a cheat: an invisible body with a
            // solid hitbox. Air, barrier, light, structure void, fluids. See MorphTargets.
            case BLOCK -> MorphTargets.isAllowed(state.blockState());
            // Deliberately unreachable from the menu; see the class javadoc.
            case PLAYER -> false;
            case NONE -> true;
        };
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    private static void markDirty() {
        dirty = true;
    }

    private static void tickSave(MinecraftServer server) {
        if (!dirty || server.getTicks() < nextSaveTick) return;

        saveState(server);
        dirty = false;
        nextSaveTick = server.getTicks() + SAVE_DEBOUNCE_TICKS;
    }

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void loadState(MinecraftServer server) {
        SELECTIONS.clear();
        // Static state outlives a server in single-player; without this reset the next world's
        // saves are blocked until its tick counter catches up with the last one's.
        nextSaveTick = 0L;

        Path path = getDataPath(server);
        if (!Files.exists(path)) return;

        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            for (String key : root.getKeys()) {
                try {
                    MorphState state = MorphState.fromNbt(root.getCompound(key));
                    if (state.isActive()) {
                        SELECTIONS.put(UUID.fromString(key), state);
                    }
                } catch (IllegalArgumentException malformed) {
                    Cataclysm.LOGGER.warn("[Shapeshift] Skipping malformed selection '{}'", key);
                }
            }

            Cataclysm.LOGGER.info("[Shapeshift] Restored {} form selection(s)", SELECTIONS.size());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Shapeshift] Failed to load selections from {}", path, e);
        }
    }

    public static void saveState(MinecraftServer server) {
        NbtCompound root = new NbtCompound();
        SELECTIONS.forEach((uuid, state) -> root.put(uuid.toString(), state.toNbt()));

        Path path = getDataPath(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Shapeshift] Failed to save selections to {}", path, e);
        }
    }
}
