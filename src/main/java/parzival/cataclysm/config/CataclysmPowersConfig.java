package parzival.cataclysm.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.Map;
/**
 * Master on/off switch for every character power.
 *
 * <p>Lives at {@code config/cataclysm/powers.json} and is re-read from disk a couple of
 * seconds after it changes, so a power can be killed mid-session without a restart —
 * flip the flag, save, and the next tick that asks stops firing. Same hot-reload
 * approach as {@link parzival.cataclysm.hurling.config.HurlingConfig}.</p>
 *
 * <p>The file self-populates: {@link #isEnabled(String, boolean)} writes any key it
 * hasn't seen before back out with its default, so newly added powers appear in the
 * JSON the first time they're checked rather than having to be documented separately.
 * Keys are namespaced {@code <character>.<power>} to keep them grouped when sorted.</p>
 *
 * <p><b>This is a global kill switch, not a per-player one.</b> Disabling
 * {@code grand.scorched_earth} disables it for everyone holding Grand's book. Per-player
 * revocation already exists separately for Rafiu via
 * {@code PillagerKingPower.grantAccess/revokeAccess} if that's the shape you want here.</p>
 */
public final class CataclysmPowersConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("cataclysm/powers.json");

    /** get() is hit from tick loops; only stat the file every couple of seconds. */
    private static final long FILE_CHECK_INTERVAL_MILLIS = 2000L;

    private static CataclysmPowersConfig INSTANCE;
    private static long lastKnownModifiedMillis = -1L;
    private static long nextFileCheckMillis = 0L;

    public int configVersion = 69;

    /**
     * Power key to enabled flag. LinkedHashMap so the file keeps a stable, readable
     * order instead of reshuffling every time it's rewritten.
     */
    public Map<String, Boolean> powers = new LinkedHashMap<>();

    /**
     * Cooldown for Grand's Scorched Earth, in hours. Set to 0 to remove it entirely —
     * which is the only practical way to test a power whose real cooldown is two days.
     */
    public double grandScorchedEarthCooldownHours = 48.0D;

    // Scott's blood, as agreed with his player: healing is free and blood is a boost that runs out
    // (see GrandVampireBlood). Every number here is read live, so balance can be tuned mid-session.

    /** Free regeneration: one health point every this many seconds, blood or no blood. */
    public double scottRegenSeconds = 2.0D;

    /** Regeneration while the blood boost runs. */
    public double scottBoostRegenSeconds = 1.0D;

    /** Extra attack damage while the blood boost runs. */
    public double scottBoostAttackDamage = 2.0D;

    /** Extra movement speed while the blood boost runs, in percent. */
    public double scottBoostSpeedPercent = 10.0D;

    /** The boost burns one point of blood every this many seconds. 0 keeps it burning nothing. */
    public double scottBoostBurnSeconds = 30.0D;

    /** Bat form burns one point of blood every this many seconds. 0 makes flight free. */
    public double scottBatFormBurnSeconds = 2.0D;

    private CataclysmPowersConfig() {
    }

    public static synchronized CataclysmPowersConfig get() {
        if (INSTANCE == null || configFileChanged()) {
            INSTANCE = load();
        }
        return INSTANCE;
    }

    public static synchronized void reload() {
        INSTANCE = load();
    }

    /**
     * Whether a power may run. Unknown keys are recorded with {@code defaultEnabled}
     * and persisted, so the config grows itself as powers are added.
     */
    public static boolean isEnabled(String key, boolean defaultEnabled) {
        CataclysmPowersConfig config = get();
        Boolean value = config.powers.get(key);
        if (value != null) {
            return value;
        }

        synchronized (CataclysmPowersConfig.class) {
            // Re-check inside the lock: another thread may have added it already.
            if (!config.powers.containsKey(key)) {
                config.powers.put(key, defaultEnabled);
                save(config);
                updateLastKnownModifiedTime();
            }
        }
        return config.powers.getOrDefault(key, defaultEnabled);
    }

    /** Convenience for the common case of a power that ships on. */
    public static boolean isEnabled(String key) {
        return isEnabled(key, true);
    }

    private static boolean configFileChanged() {
        long now = System.currentTimeMillis();
        if (now < nextFileCheckMillis) {
            return false;
        }
        nextFileCheckMillis = now + FILE_CHECK_INTERVAL_MILLIS;

        try {
            if (!Files.exists(CONFIG_PATH)) {
                return lastKnownModifiedMillis != -1L;
            }
            FileTime modifiedTime = Files.getLastModifiedTime(CONFIG_PATH);
            return modifiedTime.toMillis() != lastKnownModifiedMillis;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static CataclysmPowersConfig load() {
        CataclysmPowersConfig config = null;
        try {
            if (Files.exists(CONFIG_PATH)) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                    config = GSON.fromJson(reader, CataclysmPowersConfig.class);
                }
            }
        } catch (Exception ignored) {
            // A malformed file must not take the server down — fall back to defaults,
            // which are then written back over the broken copy.
            config = null;
        }

        if (config == null) {
            config = new CataclysmPowersConfig();
        }

        config.sanitize();
        save(config);
        updateLastKnownModifiedTime();
        return config;
    }

    private static void save(CataclysmPowersConfig config) {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(config, writer);
            }
        } catch (Exception ignored) {
        }
    }

    private static void updateLastKnownModifiedTime() {
        try {
            lastKnownModifiedMillis = Files.exists(CONFIG_PATH)
                    ? Files.getLastModifiedTime(CONFIG_PATH).toMillis()
                    : -1L;
        } catch (Exception ignored) {
            lastKnownModifiedMillis = -1L;
        }
    }

    private void sanitize() {
        if (powers == null) {
            powers = new LinkedHashMap<>();
        }
        if (Double.isNaN(grandScorchedEarthCooldownHours) || grandScorchedEarthCooldownHours < 0.0D) {
            grandScorchedEarthCooldownHours = 48.0D;
        }
        // An interval of zero would mean "every tick" for a heal, so the heals fall back to their
        // defaults; for the burns zero is meaningful ("burns nothing") and is kept.
        scottRegenSeconds = positiveOr(scottRegenSeconds, 2.0D);
        scottBoostRegenSeconds = positiveOr(scottBoostRegenSeconds, 1.0D);
        scottBoostAttackDamage = nonNegativeOr(scottBoostAttackDamage, 2.0D);
        scottBoostSpeedPercent = nonNegativeOr(scottBoostSpeedPercent, 10.0D);
        scottBoostBurnSeconds = nonNegativeOr(scottBoostBurnSeconds, 30.0D);
        scottBatFormBurnSeconds = nonNegativeOr(scottBatFormBurnSeconds, 2.0D);
        // Drop null values a hand-edited file might contain rather than NPE later.
        powers.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null);

        // Seed the known powers so the file is discoverable on first run instead of
        // starting empty and filling in only as each power happens to be checked.
        for (String key : Keys.ALL) {
            powers.putIfAbsent(key, true);
        }

        configVersion = 1;
    }

    private static double positiveOr(double value, double fallback) {
        return Double.isNaN(value) || value <= 0.0D ? fallback : value;
    }

    private static double nonNegativeOr(double value, double fallback) {
        return Double.isNaN(value) || value < 0.0D ? fallback : value;
    }

    /** Canonical power keys. Add here when adding a power so it seeds into the file. */
    public static final class Keys {

        public static final String GRAND_SCORCHED_EARTH = "grand.scorched_earth";
        public static final String GRAND_SWIFT_SWIMMING = "grand.swift_swimming";
        public static final String GRAND_CANCER_ATTACK = "grand.cancer_attack";

        public static final String SCOTT_NYCTOPHILIA = "scott.nyctophilia";
        public static final String SCOTT_UNDEAD_AURA = "scott.undead_aura";
        public static final String SCOTT_THRESHOLD_CURSE = "scott.threshold_curse";
        /**
         * Off means voice at a door is only a knock again, even with the speech pack installed: nothing is
         * recognised and the speech model is never loaded.
         */
        public static final String SCOTT_THRESHOLD_SPEECH = "scott.threshold_speech";
        /** Off means Scott's blood is plain Bewitchment again: paid healing, hunger, the death ward. */
        public static final String SCOTT_GRAND_VAMPIRE_BLOOD = "scott.grand_vampire_blood";

        static final String[] ALL = {
                GRAND_SCORCHED_EARTH,
                GRAND_SWIFT_SWIMMING,
                GRAND_CANCER_ATTACK,
                SCOTT_NYCTOPHILIA,
                SCOTT_UNDEAD_AURA,
                SCOTT_THRESHOLD_CURSE,
                SCOTT_THRESHOLD_SPEECH,
                SCOTT_GRAND_VAMPIRE_BLOOD,
        };

        private Keys() {
        }
    }
}
