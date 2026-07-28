package parzival.cataclysm.character.type.grand.war_god.scorched_earth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import parzival.cataclysm.config.CataclysmPowersConfig;

/**
 * Wall-clock cooldown for {@link ScorchedEarth}, persisted to disk.
 *
 * <p>Spell Engine's own {@code cost.cooldown_duration} cannot do this job. Its
 * {@code SpellCooldownManager} is a plain {@code Map<Identifier, Entry>} plus an int tick
 * counter, built per-player, with <b>no NBT serialisation anywhere</b> — so its cooldowns
 * reset on relog and on server restart, and don't advance while a player is offline. For a
 * 48-hour cooldown that's worthless: anyone could relog to clear it.</p>
 *
 * <p>So we track it ourselves against {@link System#currentTimeMillis()}, written out the
 * moment the power fires. Consequences that follow from using wall-clock time, all of them
 * intended:</p>
 * <ul>
 *   <li>It ticks down while the player is offline and while the server is stopped.</li>
 *   <li>It survives restarts and crashes, because the write happens on use rather than on
 *       a clean shutdown.</li>
 *   <li>Moving the system clock backwards extends it; moving it forwards clears it. The
 *       stored value is sanity-checked against "in the future" to limit clock-fiddling.</li>
 * </ul>
 *
 * <p>The spell's JSON {@code cooldown_duration} is still set, purely so Spell Engine draws
 * the on-screen cooldown indicator. This class is the authoritative gate.</p>
 */
public final class ScorchedEarthCooldown {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path STORE_PATH = FabricLoader.getInstance().getConfigDir()
            .resolve("cataclysm/grand_scorched_earth_cooldowns.json");

    /**
     * Cooldown length, read from {@code powers.json} every time rather than cached, so
     * lowering it for a test session takes effect without a restart. 0 disables it.
     */
    private static long cooldownMillis() {
        double hours = CataclysmPowersConfig.get().grandScorchedEarthCooldownHours;
        return (long) (hours * 60.0D * 60.0D * 1000.0D);
    }

    private static Map<UUID, Long> lastUsed;

    private ScorchedEarthCooldown() {
    }

    /** Milliseconds still to wait, or 0 when the power is ready. */
    public static synchronized long remainingMillis(UUID playerId) {
        long cooldown = cooldownMillis();
        if (cooldown <= 0L) return 0L;

        Long used = store().get(playerId);
        if (used == null) return 0L;

        long now = System.currentTimeMillis();

        // A timestamp in the future means the clock moved backwards (or the file was
        // hand-edited). Treat it as "used right now" rather than locking the power out
        // for an unbounded stretch.
        if (used > now) {
            used = now;
            store().put(playerId, used);
            save();
        }

        long elapsed = now - used;
        return elapsed >= cooldown ? 0L : cooldown - elapsed;
    }

    public static boolean isReady(UUID playerId) {
        return remainingMillis(playerId) <= 0L;
    }

    /** Starts the cooldown and writes it out immediately, so a crash can't refund it. */
    public static synchronized void markUsed(UUID playerId) {
        store().put(playerId, System.currentTimeMillis());
        save();
    }

    /** Clears one player's cooldown — for admin commands or testing. */
    public static synchronized void clear(UUID playerId) {
        if (store().remove(playerId) != null) {
            save();
        }
    }

    /** Human-readable "1h 12m" style remainder for the on-use message. */
    public static String formatRemaining(long millis) {
        long totalMinutes = TimeUnit.MILLISECONDS.toMinutes(millis);
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours > 0L) {
            return hours + "h " + minutes + "m";
        }
        if (minutes > 0L) {
            return minutes + "m";
        }
        // Under a minute — say something rather than "0m".
        return Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(millis)) + "s";
    }

    private static Map<UUID, Long> store() {
        if (lastUsed == null) {
            lastUsed = load();
        }
        return lastUsed;
    }

    private static Map<UUID, Long> load() {
        Map<UUID, Long> loaded = new HashMap<>();
        try {
            if (Files.exists(STORE_PATH)) {
                try (Reader reader = Files.newBufferedReader(STORE_PATH)) {
                    Store parsed = GSON.fromJson(reader, Store.class);
                    if (parsed != null && parsed.lastUsedEpochMillis != null) {
                        parsed.lastUsedEpochMillis.forEach((key, value) -> {
                            if (key == null || value == null) return;
                            try {
                                loaded.put(UUID.fromString(key), value);
                            } catch (IllegalArgumentException ignored) {
                                // Skip malformed UUID keys rather than failing the load.
                            }
                        });
                    }
                }
            }
        } catch (Exception ignored) {
            // A corrupt file must not block the power permanently; start clean.
        }
        return loaded;
    }

    private static void save() {
        try {
            Files.createDirectories(STORE_PATH.getParent());
            Store out = new Store();
            out.lastUsedEpochMillis = new HashMap<>();
            store().forEach((key, value) -> out.lastUsedEpochMillis.put(key.toString(), value));
            try (Writer writer = Files.newBufferedWriter(STORE_PATH)) {
                GSON.toJson(out, writer);
            }
        } catch (Exception ignored) {
        }
    }

    /** On-disk shape. UUIDs are stored as strings so the JSON stays hand-editable. */
    private static final class Store {
        Map<String, Long> lastUsedEpochMillis;
    }
}
