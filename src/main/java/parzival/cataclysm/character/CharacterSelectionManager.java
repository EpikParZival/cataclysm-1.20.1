package parzival.cataclysm.character;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import parzival.cataclysm.Cataclysm;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Which character each multi-character player currently has active, and the
 * persistence for it.
 *
 * <p>A player with a single character always plays that one. A player registered
 * to several ({@link CharacterSpellBookRegistry#hasMultiple}) starts on their
 * default (highest / first-registered) and can switch with
 * {@code /character &lt;type&gt;}; the choice is saved to
 * {@code &lt;world&gt;/cataclysm/character_selection.dat} and restored on relog, so
 * it survives logout and server restarts.</p>
 *
 * <p>Only explicit, non-default choices are stored — the file is a sparse override
 * map, so a player who never switches just resolves to their default every time.</p>
 *
 * <p><b>Operators may play anyone</b> (2026-12-07, user's request): an operator ({@link #isOperator}, permission
 * level {@value #OPERATOR_LEVEL}, a full operator's: what {@code /op} gives by default, and the host's in singleplayer
 * with cheats on) can choose any
 * registered character, not only their own. Such a choice is <em>borrowed</em> ({@link #isBorrowed}): it lasts while
 * they are an operator ({@code CharacterSpellBookAssigner} takes it back within a second of them not being one), and
 * it never sets the character's saved look, which stays its own account's ({@code CharacterAppearances}).</p>
 */
public final class CharacterSelectionManager {

    private static final String DATA_FILE = "cataclysm/character_selection.dat";
    private static final String ROOT_KEY = "Selections";

    /** UUID → chosen book key. Sparse: absent = "use the default". */
    private static final Map<UUID, String> SELECTED = new HashMap<>();

    /**
     * The permission level that may play any character: 4, a full operator's, the level {@code /op} and {@code /stop}
     * need (2026-12-07: "do level 4 instead", of 2). On a server whose {@code op-permission-level} is set lower, its
     * operators play only their own.
     */
    public static final int OPERATOR_LEVEL = 4;

    private CharacterSelectionManager() {
    }

    /**
     * The character this UUID is currently playing: their saved choice if it is still a character, their own or one
     * an operator borrowed ({@link #isBorrowed}), otherwise their default. Empty if the UUID has no characters and
     * has chosen none.
     */
    public static Optional<String> getActiveBookKey(UUID uuid) {
        String chosen = SELECTED.get(uuid);
        if (chosen != null) {
            // Resolve to the registry's canonical spelling so display stays
            // consistent regardless of how the choice was stored/typed.
            Optional<String> canonical = CharacterSpellBookRegistry.resolveKey(uuid, chosen);
            if (canonical.isPresent()) {
                return canonical;
            }
            // Not one of theirs: an operator's borrowed choice. Who may still keep it is checked on the player.
            Optional<String> borrowed = CharacterSpellBookRegistry.resolveAnyKey(chosen);
            if (borrowed.isPresent()) {
                return borrowed;
            }
        }
        return CharacterSpellBookRegistry.getDefaultBookKey(uuid);
    }

    /** Whether this player may choose any character: an operator, at {@value #OPERATOR_LEVEL} or above. */
    public static boolean isOperator(ServerPlayerEntity player) {
        return player.hasPermissionLevel(OPERATOR_LEVEL);
    }

    /** Whether this UUID is playing a character that is not one of its own: one an operator chose. */
    public static boolean isBorrowed(UUID uuid) {
        return getActiveBookKey(uuid)
                .map(key -> !CharacterSpellBookRegistry.canPlay(uuid, key))
                .orElse(false);
    }

    /** Characters this UUID may switch between, default first. Keys, for matching. */
    public static List<String> getSelectableBookKeys(UUID uuid) {
        return CharacterSpellBookRegistry.getBookKeys(uuid);
    }

    /** The same roster under the names people know it by, default first. For anything shown. */
    public static List<String> getSelectableNames(UUID uuid) {
        return CharacterSpellBookRegistry.getDisplayNames(uuid);
    }

    /** What this player may choose, under the names people know: every character for an operator, else their own. */
    public static List<String> getSelectableNames(ServerPlayerEntity player) {
        return isOperator(player)
                ? CharacterSpellBookRegistry.allDisplayNames()
                : getSelectableNames(player.getUuid());
    }

    /** Whether this UUID's own roster has the character. Operators may play more: see the player overload. */
    public static boolean canPlay(UUID uuid, String bookKey) {
        return CharacterSpellBookRegistry.canPlay(uuid, bookKey);
    }

    /** Whether this player may play the character: one of their own, or any character for an operator. */
    public static boolean canPlay(ServerPlayerEntity player, String bookKey) {
        return canPlay(player.getUuid(), bookKey)
                || (isOperator(player) && CharacterSpellBookRegistry.resolveAnyKey(bookKey).isPresent());
    }

    /**
     * Records a player's choice and persists it. Returns false if there is no such character; whether they may play
     * it is the caller's to check ({@link #canPlay(ServerPlayerEntity, String)}). Choosing the default drops any
     * stored override rather than writing it, keeping the file sparse.
     */
    public static boolean select(MinecraftServer server, UUID uuid, String bookKey) {
        Optional<String> canonical = CharacterSpellBookRegistry.resolveKey(uuid, bookKey)
                .or(() -> CharacterSpellBookRegistry.resolveAnyKey(bookKey));
        if (canonical.isEmpty()) {
            return false;
        }
        String key = canonical.get();

        boolean isDefault = CharacterSpellBookRegistry.getDefaultBookKey(uuid)
                .map(key::equals).orElse(false);
        if (isDefault) {
            SELECTED.remove(uuid);
        } else {
            SELECTED.put(uuid, key);  // store canonical spelling
        }

        if (server != null) {
            save(server);
        }
        return true;
    }

    /** Drops this UUID's choice, back to their default (or to no character, if they have none), and persists it. */
    public static void clear(MinecraftServer server, UUID uuid) {
        if (SELECTED.remove(uuid) != null && server != null) {
            save(server);
        }
    }

    // -------------------------------------------------------------------------
    // Persistence — mirrors the egg-hunt .dat pattern
    // -------------------------------------------------------------------------

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void load(MinecraftServer server) {
        SELECTED.clear();
        Path path = getDataPath(server);
        if (!Files.exists(path)) {
            return;
        }

        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            NbtCompound selections = root.getCompound(ROOT_KEY);
            for (String uuidString : selections.getKeys()) {
                try {
                    SELECTED.put(UUID.fromString(uuidString), selections.getString(uuidString));
                } catch (IllegalArgumentException malformed) {
                    Cataclysm.LOGGER.warn("Skipping malformed character-selection UUID '{}'", uuidString);
                }
            }
        } catch (IOException e) {
            Cataclysm.LOGGER.error("Failed to load character selections", e);
        }
    }

    public static void save(MinecraftServer server) {
        NbtCompound selections = new NbtCompound();
        for (Map.Entry<UUID, String> entry : SELECTED.entrySet()) {
            selections.putString(entry.getKey().toString(), entry.getValue());
        }

        NbtCompound root = new NbtCompound();
        root.put(ROOT_KEY, selections);

        Path path = getDataPath(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("Failed to save character selections", e);
        }
    }
}
