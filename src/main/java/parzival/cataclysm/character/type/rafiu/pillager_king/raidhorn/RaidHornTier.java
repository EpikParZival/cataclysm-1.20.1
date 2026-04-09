package parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.util.Formatting;

public enum RaidHornTier {
    GOLD(
            "golden_raid_horn",
            "Royal Raid",
            Formatting.GOLD,
            BossBar.Color.YELLOW,
            20 * 60,
            0,
            2,
            18,
            28,
            3,
            70,
            90
    ),
    DIAMOND(
            "diamond_raid_horn",
            "Prince's Raid",
            Formatting.AQUA,
            BossBar.Color.BLUE,
            20 * 90,
            1,
            3,
            20,
            34,
            4,
            70,
            85
    ),
    NETHERITE(
            "netherite_raid_horn",
            "King's Raid",
            Formatting.DARK_GRAY,
            BossBar.Color.RED,
            20 * 120,
            2,
            4,
            22,
            40,
            5,
            70,
            80
    );

    private final String itemId;
    private final String displayName;
    private final Formatting formatting;
    private final BossBar.Color bossBarColor;
    private final int cooldownTicks;
    private final int pendingAmplifier;
    private final int towerCount;
    private final int minSpawnRadius;
    private final int maxSpawnRadius;
    private final int maxWaves;
    private final int initialDelayTicks;
    private final int betweenWaveDelayTicks;

    RaidHornTier(String itemId,
                 String displayName,
                 Formatting formatting,
                 BossBar.Color bossBarColor,
                 int cooldownTicks,
                 int pendingAmplifier,
                 int towerCount,
                 int minSpawnRadius,
                 int maxSpawnRadius,
                 int maxWaves,
                 int initialDelayTicks,
                 int betweenWaveDelayTicks) {
        this.itemId = itemId;
        this.displayName = displayName;
        this.formatting = formatting;
        this.bossBarColor = bossBarColor;
        this.cooldownTicks = cooldownTicks;
        this.pendingAmplifier = pendingAmplifier;
        this.towerCount = towerCount;
        this.minSpawnRadius = minSpawnRadius;
        this.maxSpawnRadius = maxSpawnRadius;
        this.maxWaves = maxWaves;
        this.initialDelayTicks = initialDelayTicks;
        this.betweenWaveDelayTicks = betweenWaveDelayTicks;
    }

    public String getItemId() {
        return itemId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Formatting getFormatting() {
        return formatting;
    }

    public BossBar.Color getBossBarColor() {
        return bossBarColor;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public int getPendingAmplifier() {
        return pendingAmplifier;
    }

    public int getTowerCount() {
        return towerCount;
    }

    public int getMinSpawnRadius() {
        return minSpawnRadius;
    }

    public int getMaxSpawnRadius() {
        return maxSpawnRadius;
    }

    public int getMaxWaves() {
        return maxWaves;
    }

    public int getInitialDelayTicks() {
        return initialDelayTicks;
    }

    public int getBetweenWaveDelayTicks() {
        return betweenWaveDelayTicks;
    }

    public boolean isGold() {
        return this == GOLD;
    }

    public boolean isDiamond() {
        return this == DIAMOND;
    }

    public boolean isNetherite() {
        return this == NETHERITE;
    }

    public static RaidHornTier fromAmplifier(int amplifier) {
        for (RaidHornTier tier : values()) {
            if (tier.pendingAmplifier == amplifier) {
                return tier;
            }
        }
        return GOLD;
    }
}
