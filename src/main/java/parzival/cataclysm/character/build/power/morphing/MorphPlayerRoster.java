package parzival.cataclysm.character.build.power.morphing;

import com.mojang.authlib.GameProfile;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import parzival.cataclysm.Cataclysm;

/**
 * Everyone who has ever played on this world, offline included.
 *
 * <h2>Read from the save, because that is where the answer is</h2>
 * <p>The form picker could only ever offer players who happened to be <b>online</b>, plus whatever
 * name you typed at it. That is the wrong roster for a disguise: the interesting person to imitate
 * is usually the one who is not here to be seen next to you.</p>
 *
 * <p>A world keeps one {@code <uuid>.dat} per player who has ever joined, so the list is simply the
 * contents of {@code playerdata/}. No tracking to maintain, nothing to keep in step, and it is
 * exactly the set of people this world has data for — which matters for what comes next, since the
 * same files are where a borrowed appearance will be read from.</p>
 *
 * <h2>Names come from the user cache, and some will be missing</h2>
 * <p>The files are named by uuid alone. {@code UserCache} resolves the ones the server has seen,
 * which is normally all of them; anybody it cannot name is dropped rather than listed as a uuid,
 * because a grid of hex strings is not a roster anybody can use.</p>
 *
 * <p>Sorted by <b>most recently played</b> and capped, because a long-running server accumulates
 * thousands of these and a picker is not a database browser. The search box reaches past the cap by
 * name, which is the access pattern that actually matters once a list is that long.</p>
 */
public final class MorphPlayerRoster {

    /** One known player. */
    public record Entry(UUID uuid, String name) {

        public void write(PacketByteBuf buf) {
            buf.writeUuid(uuid);
            buf.writeString(name, 16);
        }

        public static Entry read(PacketByteBuf buf) {
            return new Entry(buf.readUuid(), buf.readString(16));
        }
    }

    /**
     * Most a single roster will carry.
     *
     * <p>Not a limit on who can be imitated — a name typed into the search box is still resolved
     * against the user cache and Mojang. It bounds the packet and the grid, nothing else.</p>
     */
    private static final int MAX_ENTRIES = 200;

    /** Rescanned at most this often; a directory listing is cheap but not free. */
    private static final long CACHE_MILLIS = 30_000L;

    private static List<Entry> cached = List.of();
    private static long cachedAt = 0L;

    private MorphPlayerRoster() {
    }

    /** Everyone this world has a player file for, newest first. */
    public static List<Entry> knownPlayers(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (now - cachedAt < CACHE_MILLIS && !cached.isEmpty()) {
            return cached;
        }

        List<Entry> found = scan(server);
        cached = found;
        cachedAt = now;
        return found;
    }

    /** Dropped so a world change or a reload does not serve the previous world's roster. */
    public static void invalidate() {
        cached = List.of();
        cachedAt = 0L;
    }

    private static List<Entry> scan(MinecraftServer server) {
        File directory = server.getSavePath(WorldSavePath.PLAYERDATA).toFile();
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".dat"));
        if (files == null) return List.of();

        // Newest first, so the cap keeps the people who actually play here rather than whoever
        // happened to join first.
        List<File> ordered = new ArrayList<>(List.of(files));
        ordered.sort(Comparator.comparingLong(File::lastModified).reversed());

        List<Entry> entries = new ArrayList<>();
        for (File file : ordered) {
            if (entries.size() >= MAX_ENTRIES) break;

            UUID uuid = uuidOf(file);
            if (uuid == null) continue;

            Optional<GameProfile> profile = server.getUserCache() == null
                    ? Optional.empty()
                    : server.getUserCache().getByUuid(uuid);

            // Anybody the cache cannot name is dropped: a grid of hex strings is not a roster.
            profile.map(GameProfile::getName)
                    .filter(name -> name != null && !name.isBlank())
                    .ifPresent(name -> entries.add(new Entry(uuid, name)));
        }

        return List.copyOf(entries);
    }

    private static UUID uuidOf(File file) {
        String name = file.getName();
        try {
            return UUID.fromString(name.substring(0, name.length() - ".dat".length()));
        } catch (IllegalArgumentException | IndexOutOfBoundsException malformed) {
            // playerdata holds .dat_old backups and the occasional stray file; not worth a warning.
            return null;
        }
    }

    public static void write(PacketByteBuf buf, List<Entry> entries) {
        buf.writeVarInt(entries.size());
        entries.forEach(entry -> entry.write(buf));
    }

    public static List<Entry> read(PacketByteBuf buf) {
        int count = buf.readVarInt();
        List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(Entry.read(buf));
        }
        return entries;
    }
}
