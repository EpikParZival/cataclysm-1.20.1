package parzival.cataclysm.character;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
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
 */
public final class CharacterSelectionManager {

    private static final String DATA_FILE = "cataclysm/character_selection.dat";
    private static final String ROOT_KEY = "Selections";

    /** UUID → chosen book key. Sparse: absent = "use the default". */
    private static final Map<UUID, String> SELECTED = new HashMap<>();

    private CharacterSelectionManager() {
    }

    /**
     * The character this UUID is currently playing: their saved choice if it's still
     * valid, otherwise their default. Empty only if the UUID has no characters.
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
        }
        return CharacterSpellBookRegistry.getDefaultBookKey(uuid);
    }

    /** Characters this UUID may switch between, default first. Keys, for matching. */
    public static List<String> getSelectableBookKeys(UUID uuid) {
        return CharacterSpellBookRegistry.getBookKeys(uuid);
    }

    /** The same roster under the names people know it by, default first. For anything shown. */
    public static List<String> getSelectableNames(UUID uuid) {
        return CharacterSpellBookRegistry.getDisplayNames(uuid);
    }

    public static boolean canPlay(UUID uuid, String bookKey) {
        return CharacterSpellBookRegistry.canPlay(uuid, bookKey);
    }

    /**
     * Records a player's choice and persists it. Returns false if the player isn't
     * allowed that character. Choosing the default drops any stored override rather
     * than writing it, keeping the file sparse.
     */
    public static boolean select(MinecraftServer server, UUID uuid, String bookKey) {
        Optional<String> canonical = CharacterSpellBookRegistry.resolveKey(uuid, bookKey);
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
