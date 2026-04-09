package parzival.cataclysm.character.type.rafiu.pillager_king;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class RoyalRaidInstance {
    private final RegistryKey<World> worldKey;
    private final BlockPos center;
    private final UUID ownerUuid;
    private final RaidHornTier tier;
    private final RaidCallProfile profile;
    private final ServerBossBar bossBar;
    private final Set<UUID> siegeMobUuids = new HashSet<>();

    private int currentWave;
    private int ticksUntilNextWave;
    private int currentWaveSpawnCount;
    private int spellReinforcementCooldown;
    private int spellReinforcementsUsed;
    private boolean towersPlaced;
    private boolean finished;

    public RoyalRaidInstance(RegistryKey<World> worldKey,
                             BlockPos center,
                             UUID ownerUuid,
                             RaidHornTier tier,
                             RaidCallProfile profile,
                             int initialDelayTicks) {
        this.worldKey = worldKey;
        this.center = center.toImmutable();
        this.ownerUuid = ownerUuid;
        this.tier = tier;
        this.profile = profile;
        this.currentWave = 0;
        this.ticksUntilNextWave = initialDelayTicks;
        this.currentWaveSpawnCount = 0;
        this.spellReinforcementCooldown = 0;
        this.spellReinforcementsUsed = 0;
        this.towersPlaced = false;
        this.finished = false;
        this.bossBar = new ServerBossBar(
                Text.literal(profile.getSiegeName()).formatted(tier.getFormatting(), Formatting.BOLD),
                tier.getBossBarColor(),
                BossBar.Style.NOTCHED_12
        );
        this.bossBar.setPercent(0.0F);
    }

    public RegistryKey<World> getWorldKey() {
        return worldKey;
    }

    public BlockPos getCenter() {
        return center;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public RaidHornTier getTier() {
        return tier;
    }

    public RaidCallProfile getProfile() {
        return profile;
    }

    public ServerBossBar getBossBar() {
        return bossBar;
    }

    public Set<UUID> getSiegeMobUuids() {
        return siegeMobUuids;
    }

    public void addSiegeMob(UUID uuid) {
        siegeMobUuids.add(uuid);
    }

    public void clearSiegeMobs() {
        siegeMobUuids.clear();
    }

    public int getRemainingSiegeMobs() {
        return siegeMobUuids.size();
    }

    public boolean hasActiveSiegeMobs() {
        return !siegeMobUuids.isEmpty();
    }

    public int getMaxWaves() {
        return profile.getMaxWaves();
    }

    public int getCurrentWave() {
        return currentWave;
    }

    public void incrementWave() {
        this.currentWave++;
    }

    public int getTicksUntilNextWave() {
        return ticksUntilNextWave;
    }

    public void setTicksUntilNextWave(int ticksUntilNextWave) {
        this.ticksUntilNextWave = ticksUntilNextWave;
    }

    public void decrementTicksUntilNextWave() {
        if (ticksUntilNextWave > 0) {
            ticksUntilNextWave--;
        }
    }

    public int getCurrentWaveSpawnCount() {
        return currentWaveSpawnCount;
    }

    public void setCurrentWaveSpawnCount(int currentWaveSpawnCount) {
        this.currentWaveSpawnCount = currentWaveSpawnCount;
    }

    public void addToCurrentWaveSpawnCount(int amount) {
        this.currentWaveSpawnCount += amount;
    }

    public int getSpellReinforcementCooldown() {
        return spellReinforcementCooldown;
    }

    public void setSpellReinforcementCooldown(int spellReinforcementCooldown) {
        this.spellReinforcementCooldown = spellReinforcementCooldown;
    }

    public void decrementSpellReinforcementCooldown() {
        if (spellReinforcementCooldown > 0) {
            spellReinforcementCooldown--;
        }
    }

    public int getSpellReinforcementsUsed() {
        return spellReinforcementsUsed;
    }

    public void resetSpellReinforcementsUsed() {
        this.spellReinforcementsUsed = 0;
    }

    public void incrementSpellReinforcementsUsed() {
        this.spellReinforcementsUsed++;
    }

    public boolean hasPlacedTowers() {
        return towersPlaced;
    }

    public void markTowersPlaced() {
        this.towersPlaced = true;
    }

    public boolean isFinished() {
        return finished;
    }

    public void finish() {
        this.finished = true;
    }
}
