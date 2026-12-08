package parzival.cataclysm.character.build.power.illagerrts.rts;

import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import net.fabricmc.loader.api.FabricLoader;
import parzival.cataclysm.Cataclysm;

public final class RtsConfig {
    public int effectRadius = 64;
    public int villageRadius = 64;
    public int populationGrowthTicks = 2400;
    public int maxPassivePopulation = 100;
    public int areaBlocksPerPopulation = 128;
    public int materialsPerPopulation = 50;
    public int villagerKillsPerPopulation = 2;
    public int maxPopulation = 2000;
    public int passiveMaterialsPopulation = 1000;
    public int passiveMaterialsTicks = 400;
    public int maxResidentsPerArea = 24;
    public int[] raidCosts = {0, 25, 50, 100, 150};
    public int[] raidPopulation = {0, 10, 25, 50, 100};
    public int[] raidWaves = {3, 4, 5, 6, 7};
    public double[] raidSize = {0.6, 0.8, 1.0, 1.25, 1.5};
    public static RtsConfig INSTANCE = new RtsConfig();

    public static void load() {
        var path = FabricLoader.getInstance().getConfigDir().resolve("cataclysm-illager-rts.json");
        var gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(path)) {
                String json = Files.readString(path);
                RtsConfig loaded = gson.fromJson(json, RtsConfig.class);
                // Upgrade the previous default cap once, preserving custom limits.
                if (loaded != null && !com.google.gson.JsonParser.parseString(json).getAsJsonObject().has("passiveMaterialsPopulation")
                        && loaded.maxPopulation == 200) loaded.maxPopulation = 2000;
                if (loaded == null || loaded.effectRadius < 1 || loaded.effectRadius > 128
                        || loaded.villageRadius < 16 || loaded.villageRadius > 128
                        || loaded.populationGrowthTicks < 20 || loaded.areaBlocksPerPopulation < 1
                        || loaded.materialsPerPopulation < 1 || loaded.villagerKillsPerPopulation < 1
                        || loaded.maxResidentsPerArea < 1 || loaded.maxResidentsPerArea > 64
                        || loaded.passiveMaterialsPopulation < 1 || loaded.passiveMaterialsTicks < 20
                        || loaded.maxPopulation < 1 || loaded.maxPassivePopulation < 0
                        || loaded.raidPopulation.length != 5 || loaded.raidCosts.length != 5 || loaded.raidWaves.length != 5 || loaded.raidSize.length != 5) throw new IllegalArgumentException("Invalid RTS settings");
                for (int i = 0; i < 5; i++) if (loaded.raidCosts[i] < 0 || loaded.raidWaves[i] < 1
                        || loaded.raidWaves[i] > 7 || loaded.raidSize[i] <= 0 || loaded.raidSize[i] > 4) throw new IllegalArgumentException("Invalid raid tier");
                INSTANCE = loaded;
                Files.writeString(path, gson.toJson(INSTANCE));
            } else Files.writeString(path, gson.toJson(INSTANCE));
        } catch (Exception e) { Cataclysm.LOGGER.warn("Could not load RTS settings; using defaults", e); }
    }
}
