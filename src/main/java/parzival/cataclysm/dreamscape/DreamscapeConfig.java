package parzival.cataclysm.dreamscape;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import parzival.cataclysm.Cataclysm;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code config/cataclysm/dreamscape.json}, read when the server starts and on {@code /dreamscape reload}. */
public final class DreamscapeConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("cataclysm/dreamscape.json");

    private static DreamscapeConfig instance = new DreamscapeConfig();

    /** Whether a night's sleep can lead into a dream at all. Commands work either way. */
    public boolean dreaming = true;

    /** Chance that a night slept through ends in a dream: 0.04 is about one night in twenty-five. */
    public double sleepChance = 0.04D;

    /** The longest a dream lasts before the dreamer wakes on their own. */
    public double maxMinutes = 15.0D;

    static DreamscapeConfig get() {
        return instance;
    }

    long maxTicks() {
        return Math.round(maxMinutes * 60.0D * 20.0D);
    }

    static void load() {
        DreamscapeConfig config = null;
        try {
            if (Files.exists(PATH)) {
                try (Reader reader = Files.newBufferedReader(PATH)) {
                    config = GSON.fromJson(reader, DreamscapeConfig.class);
                }
            }
        } catch (Exception e) {
            Cataclysm.LOGGER.warn("[Dreamscape] {} could not be read, using defaults", PATH, e);
        }
        if (config == null) config = new DreamscapeConfig();
        if (Double.isNaN(config.sleepChance) || config.sleepChance < 0.0D) config.sleepChance = 0.04D;
        if (Double.isNaN(config.maxMinutes) || config.maxMinutes <= 0.0D) config.maxMinutes = 15.0D;
        instance = config;

        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception ignored) {
        }
    }
}
