package parzival.cataclysm.hurling.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

public final class HurlingConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("cataclysm/scythe_hurling.json");

    private static final long FILE_CHECK_INTERVAL_MILLIS = 2000L;

    private static HurlingConfig INSTANCE;
    private static long lastKnownModifiedMillis = -1L;
    private static long nextFileCheckMillis = 0L;

    public int configVersion = 9;
    public Pinning pinning = new Pinning();
    public Escape escape = new Escape();
    public Stage throwing = Stage.throwingDefaults();
    public Stage stuckInBlock = Stage.stuckDefaults();
    public Stage pinned = Stage.pinnedDefaults();
    public Stage returning = Stage.returningDefaults();

    private HurlingConfig() {
    }

    public static synchronized HurlingConfig get() {
        if (INSTANCE == null || configFileChanged()) {
            INSTANCE = load();
        }
        return INSTANCE;
    }

    public static synchronized void reload() {
        INSTANCE = load();
    }

    private static boolean configFileChanged() {
        // get() is called from render and tick loops; only touch the disk to
        // look for edits every couple of seconds.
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
            long modifiedMillis = modifiedTime.toMillis();
            return modifiedMillis != lastKnownModifiedMillis;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static HurlingConfig load() {
        HurlingConfig config = null;
        try {
            if (Files.exists(CONFIG_PATH)) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                    config = GSON.fromJson(reader, HurlingConfig.class);
                }
            }
        } catch (Exception ignored) {
            config = null;
        }

        if (config == null) {
            config = new HurlingConfig();
        }

        config.sanitize();
        save(config);
        updateLastKnownModifiedTime();
        return config;
    }

    private static void save(HurlingConfig config) {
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
            if (Files.exists(CONFIG_PATH)) {
                lastKnownModifiedMillis = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
            } else {
                lastKnownModifiedMillis = -1L;
            }
        } catch (Exception ignored) {
            lastKnownModifiedMillis = -1L;
        }
    }

    private void sanitize() {
        boolean migrateStageFlags = configVersion < 2;
        boolean migratePinningDefaults = configVersion < 3;
        boolean migratePinnedHeadDefaults = configVersion < 4;
        boolean migrateBodyAndReturnDefaults = configVersion < 5;
        boolean migrateBreakFreeDefaults = configVersion < 6;
        boolean migrateAudibleBreakFreeDefaults = configVersion < 7;
        boolean migrateReturnSpin = configVersion < 8;
        boolean migrateReturnSpinOff = configVersion < 9;

        if (pinning == null) pinning = new Pinning();
        if (escape == null) escape = new Escape();
        if (throwing == null) throwing = Stage.throwingDefaults();
        if (stuckInBlock == null) stuckInBlock = Stage.stuckDefaults();
        if (pinned == null) pinned = Stage.pinnedDefaults();
        if (returning == null) returning = Stage.returningDefaults();

        if (migrateStageFlags) {
            throwing.useEntityYaw = true;
            throwing.useStuckRotation = false;
            stuckInBlock.useEntityYaw = false;
            stuckInBlock.useStuckRotation = true;
            pinned.useEntityYaw = false;
            pinned.useStuckRotation = true;
            returning.useEntityYaw = true;
            returning.useStuckRotation = false;
        }

        if (migratePinningDefaults) {
            pinning.pinnedScytheDistanceFromWall = -0.09D;
            pinning.pinnedEntityWallGap = Math.max(0.06D, pinning.pinnedEntityWallGap);
        }

        if (migratePinnedHeadDefaults) {
            pinning.maximumPinnedHeadTurnDegrees = 30.0D;
            pinning.breakFreeJitterDistance = 0.2D;
            pinning.breakFreeJitterTicks = 3;
        }

        if (migrateBodyAndReturnDefaults) {
            pinning.pinnedEntityWallGap = Math.max(0.10D, pinning.pinnedEntityWallGap);
            pinning.maximumPinnedHeadTurnDegrees = Math.min(30.0D, pinning.maximumPinnedHeadTurnDegrees <= 0.0D ? 30.0D : pinning.maximumPinnedHeadTurnDegrees);
            pinning.maximumPinnedHeadPitchUpDegrees = 80.0D;
            pinning.maximumPinnedHeadPitchDownDegrees = 80.0D;
            returning.useEntityYaw = true;
            returning.useStuckRotation = false;
            returning.spinDegreesPerTick = 0.0F;
        }

        if (migrateBreakFreeDefaults) {
            pinning.maximumScytheLoosenDistance = Math.min(pinning.maximumScytheLoosenDistance, 0.275D);
        }

        if (migrateAudibleBreakFreeDefaults) {
            escape.breakFreeCrunchVolume = Math.max(escape.breakFreeCrunchVolume, 0.85F);
            escape.breakFreeCrunchPitch = 0.85F;
        }

        if (migrateReturnSpin) {
            returning.spinDegreesPerTick = 30.0F;
        }

        if (migrateReturnSpinOff) {
            // Recall spin scrapped: the recall reads through its facing and
            // movement, not a spin.
            returning.spinDegreesPerTick = 0.0F;
        }

        configVersion = 9;
        pinning.sanitize();
        escape.sanitize();
        throwing.sanitize();
        stuckInBlock.sanitize();
        pinned.sanitize();
        returning.sanitize();
    }

    public static final class Pinning {
        public double pinnedScytheDistanceFromWall = 0.23D;
        public double pinnedScytheHeightMultiplier = 0.72D;
        public double pinnedScytheMaxHeightOffset = 1.0D;
        public double pinnedEntityWallGap = -0.14D;
        public double minimumPinnableHeight = 1.5D;
        public double maximumPinnableHeight = 3.0D;
        public double maximumPinnableWidth = 1.0D;
        public double weaponLoosenDistancePerSound = 0.025D;
        public double maximumScytheLoosenDistance = 0.25D;
        public double maximumPinnedHeadTurnDegrees = 30.0D;
        public double maximumPinnedHeadPitchUpDegrees = 25.0D;
        public double maximumPinnedHeadPitchDownDegrees = 40.0D;
        public double pinnedBodyYawNorth = 180.0D;
        public double pinnedBodyYawSouth = 0.0D;
        public double pinnedBodyYawWest = 90.0D;
        public double pinnedBodyYawEast = -90.0D;
        public double breakFreeJitterDistance = 0.2D;
        public int breakFreeJitterTicks = 3;

        private void sanitize() {
            pinnedScytheDistanceFromWall = clamp(pinnedScytheDistanceFromWall, -1.0D, 3.0D);
            pinnedScytheHeightMultiplier = clamp(pinnedScytheHeightMultiplier, 0.0D, 2.0D);
            pinnedScytheMaxHeightOffset = clamp(pinnedScytheMaxHeightOffset, 0.0D, 4.0D);
            pinnedEntityWallGap = clamp(pinnedEntityWallGap, -1.0D, 0.35D);
            minimumPinnableHeight = clamp(minimumPinnableHeight, 0.0D, 10.0D);
            maximumPinnableHeight = Math.max(minimumPinnableHeight, clamp(maximumPinnableHeight, 0.0D, 10.0D));
            maximumPinnableWidth = clamp(maximumPinnableWidth, 0.05D, 10.0D);
            weaponLoosenDistancePerSound = clamp(weaponLoosenDistancePerSound, 0.0D, 1.0D);
            maximumScytheLoosenDistance = clamp(maximumScytheLoosenDistance, 0.0D, 3.0D);
            maximumPinnedHeadTurnDegrees = clamp(maximumPinnedHeadTurnDegrees, 0.0D, 90.0D);
            maximumPinnedHeadPitchUpDegrees = clamp(maximumPinnedHeadPitchUpDegrees, 0.0D, 90.0D);
            maximumPinnedHeadPitchDownDegrees = clamp(maximumPinnedHeadPitchDownDegrees, 0.0D, 90.0D);
            pinnedBodyYawNorth = normalizeDegrees((float) pinnedBodyYawNorth);
            pinnedBodyYawSouth = normalizeDegrees((float) pinnedBodyYawSouth);
            pinnedBodyYawWest = normalizeDegrees((float) pinnedBodyYawWest);
            pinnedBodyYawEast = normalizeDegrees((float) pinnedBodyYawEast);
            breakFreeJitterDistance = clamp(breakFreeJitterDistance, 0.0D, 0.35D);
            breakFreeJitterTicks = clamp(breakFreeJitterTicks, 0, 40);
        }
    }

    public static final class Escape {
        public int jumpsToEscape = 30;
        public int jumpSoundInterval = 5;
        public float firstNotePitch = 0.65F;
        public float notePitchStep = 0.25F;
        public float escapedNotePitch = 1.75F;
        public double pinnedScytheSearchRange = 128.0D;
        public boolean playBreakFreeCrunchSound = true;
        public float breakFreeCrunchVolume = 0.85F;
        public float breakFreeCrunchPitch = 0.85F;
        public boolean playBreakFreeWorldSound = true;
        public float breakFreeIntervalWorldSoundVolume = 0.75F;
        public float breakFreeIntervalWorldSoundPitch = 1.15F;
        public float breakFreeFinalWorldSoundVolume = 1.0F;
        public float breakFreeFinalWorldSoundPitch = 0.7F;

        private void sanitize() {
            jumpsToEscape = clamp(jumpsToEscape, 1, 200);
            jumpSoundInterval = clamp(jumpSoundInterval, 1, jumpsToEscape);
            firstNotePitch = clamp(firstNotePitch, 0.5F, 2.0F);
            notePitchStep = clamp(notePitchStep, 0.0F, 1.0F);
            escapedNotePitch = clamp(escapedNotePitch, 0.5F, 2.0F);
            pinnedScytheSearchRange = clamp(pinnedScytheSearchRange, 8.0D, 512.0D);
            breakFreeCrunchVolume = clamp(breakFreeCrunchVolume, 0.0F, 2.0F);
            breakFreeCrunchPitch = clamp(breakFreeCrunchPitch, 0.5F, 2.0F);
            breakFreeIntervalWorldSoundVolume = clamp(breakFreeIntervalWorldSoundVolume, 0.0F, 2.0F);
            breakFreeIntervalWorldSoundPitch = clamp(breakFreeIntervalWorldSoundPitch, 0.5F, 2.0F);
            breakFreeFinalWorldSoundVolume = clamp(breakFreeFinalWorldSoundVolume, 0.0F, 2.0F);
            breakFreeFinalWorldSoundPitch = clamp(breakFreeFinalWorldSoundPitch, 0.5F, 2.0F);
        }
    }

    public static final class Stage {
        public boolean useEntityYaw;
        public boolean useStuckRotation = true;
        public double translateX;
        public double translateY;
        public double translateZ;
        public float baseYaw;
        public float basePitch;
        public float baseRoll;
        public float yawOffset;
        public float pitchOffset;
        public float rollOffset;
        public float spinDegreesPerTick;
        public float scale = 1.0F;

        public static Stage throwingDefaults() {
            Stage stage = new Stage();
            stage.useEntityYaw = true;
            stage.useStuckRotation = false;
            stage.spinDegreesPerTick = 40.0F;
            return stage;
        }

        public static Stage stuckDefaults() {
            Stage stage = new Stage();
            stage.useStuckRotation = true;
            return stage;
        }

        public static Stage pinnedDefaults() {
            Stage stage = new Stage();
            stage.useStuckRotation = true;
            return stage;
        }

        public static Stage returningDefaults() {
            Stage stage = new Stage();
            stage.useEntityYaw = true;
            stage.useStuckRotation = false;
            stage.spinDegreesPerTick = 0.0F;
            return stage;
        }

        private void sanitize() {
            translateX = clamp(translateX, -5.0D, 5.0D);
            translateY = clamp(translateY, -5.0D, 5.0D);
            translateZ = clamp(translateZ, -5.0D, 5.0D);
            baseYaw = normalizeDegrees(baseYaw);
            basePitch = normalizeDegrees(basePitch);
            baseRoll = normalizeDegrees(baseRoll);
            yawOffset = normalizeDegrees(yawOffset);
            pitchOffset = normalizeDegrees(pitchOffset);
            rollOffset = normalizeDegrees(rollOffset);
            spinDegreesPerTick = clamp(spinDegreesPerTick, -360.0F, 360.0F);
            scale = clamp(scale, 0.05F, 10.0F);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private static float normalizeDegrees(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return 0.0F;
        while (value > 180.0F) value -= 360.0F;
        while (value < -180.0F) value += 360.0F;
        return value;
    }
}
