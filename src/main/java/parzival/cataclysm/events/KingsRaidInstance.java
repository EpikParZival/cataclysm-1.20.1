package parzival.cataclysm.events;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class KingsRaidInstance {
    private final RegistryKey<World> worldKey;
    private final BlockPos center;
    private final UUID ownerUuid;
    private final ServerBossBar bossBar;
    private final Set<UUID> siegeMobUuids = new HashSet<>();

    private final int maxWaves;
    private int currentWave;
    private int ticksUntilNextWave;
    private int currentWaveSpawnCount;
    private int spellReinforcementCooldown;
    private int spellReinforcementsUsed;
    private boolean finished;

    public KingsRaidInstance(RegistryKey<World> worldKey, BlockPos center, UUID ownerUuid, int maxWaves, int initialDelayTicks) {
        this.worldKey = worldKey;
        this.center = center.toImmutable();
        this.ownerUuid = ownerUuid;
        this.maxWaves = maxWaves;
        this.currentWave = 0;
        this.ticksUntilNextWave = initialDelayTicks;
        this.currentWaveSpawnCount = 0;
        this.spellReinforcementCooldown = 0;
        this.spellReinforcementsUsed = 0;
        this.finished = false;
        this.bossBar = new ServerBossBar(
                Text.literal("King's Siege").formatted(Formatting.DARK_RED, Formatting.BOLD),
                BossBar.Color.RED,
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
        return maxWaves;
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
        if (this.ticksUntilNextWave > 0) {
            this.ticksUntilNextWave--;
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
        if (this.spellReinforcementCooldown > 0) {
            this.spellReinforcementCooldown--;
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

    public boolean isFinished() {
        return finished;
    }

    public void finish() {
        this.finished = true;
    }
}