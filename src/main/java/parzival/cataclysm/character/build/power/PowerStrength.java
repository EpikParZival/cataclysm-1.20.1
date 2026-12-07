package parzival.cataclysm.character.build.power;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * How strong a character's powers are right now (2026-12-06, the user's rule: "the lower your levels the weaker your
 * powers are"). Experience is every power's mana, and its level is how much stands behind a cast: at
 * {@code fullStrengthLevel} and above, full strength; below it, weaker, down to {@code strengthAtZero} with no levels
 * at all. Square-rooted, so the first levels count for the most (with the defaults: level 10 is 0.66, level 30 is
 * 0.77, level 60 is 0.89). Anything that is not a player (the sparring echoes, mobs) is always at full strength.
 *
 * <p>Read by Sorcery for now: every hit of its own, the solo beam, and how hard a beam pushes in a clash. The other
 * powers are to follow.</p>
 *
 * <p>{@code config/cataclysm/power_strength.json}, re-read while the game runs.</p>
 */
public final class PowerStrength {

    private PowerStrength() {
    }

    /** 0 to 1: how much of a power's full strength {@code entity} has behind it now. */
    public static float of(LivingEntity entity) {
        if (!(entity instanceof PlayerEntity player)) return 1.0F;
        Config config = config();
        float share = MathHelper.clamp(player.experienceLevel / (float) config.fullStrengthLevel, 0.0F, 1.0F);
        return MathHelper.lerp(MathHelper.sqrt(share), config.strengthAtZero, 1.0F);
    }

    public static final class Config {
        /** At this level and above, powers are at full strength. */
        public int fullStrengthLevel = 100;
        /** With no levels at all, this share of full strength. */
        public float strengthAtZero = 0.5F;

        void sanitize() {
            fullStrengthLevel = Math.max(1, fullStrengthLevel);
            strengthAtZero = MathHelper.clamp(strengthAtZero, 0.0F, 1.0F);
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("cataclysm/power_strength.json");
    private static Config config;
    private static long configModified = -1L;
    private static long nextConfigCheck;

    static Config config() {
        long time = System.currentTimeMillis();
        if (config != null && time < nextConfigCheck) return config;
        nextConfigCheck = time + 2000L;
        try {
            long modified = Files.exists(CONFIG_PATH) ? Files.getLastModifiedTime(CONFIG_PATH).toMillis() : -1L;
            if (config != null && modified == configModified) return config;
            Config read = null;
            if (modified >= 0L) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                    read = GSON.fromJson(reader, Config.class);
                }
            }
            if (read == null) read = new Config();
            read.sanitize();
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(read, writer);
            }
            configModified = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
            config = read;
        } catch (Exception failed) {
            if (config == null) {
                config = new Config();
                config.sanitize();
            }
        }
        return config;
    }
}
