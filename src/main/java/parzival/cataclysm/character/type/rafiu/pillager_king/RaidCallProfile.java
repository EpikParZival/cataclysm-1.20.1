package parzival.cataclysm.character.type.rafiu.pillager_king;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

import java.util.List;

public final class RaidCallProfile {
    private final RaidHornTier tier;
    private final String siegeName;
    private final List<String> waveNames;
    private final List<List<RaidCallEntityEntry>> waves;
    private final EntityType<? extends MobEntity> reinforcementEntityType;

    private RaidCallProfile(RaidHornTier tier,
                            String siegeName,
                            List<String> waveNames,
                            List<List<RaidCallEntityEntry>> waves,
                            EntityType<? extends MobEntity> reinforcementEntityType) {
        this.tier = tier;
        this.siegeName = siegeName;
        this.waveNames = waveNames;
        this.waves = waves;
        this.reinforcementEntityType = reinforcementEntityType;
    }

    public RaidHornTier getTier() {
        return tier;
    }

    public String getSiegeName() {
        return siegeName;
    }

    public int getMaxWaves() {
        return waves.size();
    }

    public int getInitialDelayTicks() {
        return tier.getInitialDelayTicks();
    }

    public int getBetweenWaveDelayTicks() {
        return tier.getBetweenWaveDelayTicks();
    }

    public String getWaveName(int waveNumber) {
        int index = Math.max(1, Math.min(waveNumber, waveNames.size())) - 1;
        return waveNames.get(index);
    }

    public List<RaidCallEntityEntry> getWaveEntries(int waveNumber) {
        int index = Math.max(1, Math.min(waveNumber, waves.size())) - 1;
        return waves.get(index);
    }

    public EntityType<? extends MobEntity> getReinforcementEntityType() {
        return reinforcementEntityType;
    }

    public int getMaxSpellReinforcementsForWave(int waveNumber) {
        return switch (tier) {
            case GOLD -> waveNumber >= 3 ? 1 : 0;
            case DIAMOND -> waveNumber >= 3 ? (waveNumber >= 4 ? 2 : 1) : 0;
            case NETHERITE -> switch (waveNumber) {
                case 1, 2 -> 0;
                case 3 -> 2;
                case 4 -> 3;
                default -> 4;
            };
        };
    }

    public int getReinforcementCountForWave(int waveNumber, int nearbyPlayers) {
        return switch (tier) {
            case GOLD -> 1 + (nearbyPlayers >= 3 ? 1 : 0);
            case DIAMOND -> 2 + (nearbyPlayers >= 3 ? 1 : 0);
            case NETHERITE -> 2 + (nearbyPlayers >= 2 ? 1 : 0) + (nearbyPlayers >= 4 ? 1 : 0);
        };
    }

    public static RaidCallProfile forTier(RaidHornTier tier) {
        return switch (tier) {
            case GOLD -> new RaidCallProfile(
                    tier,
                    "Royal Siege",
                    List.of(
                            "Royal Vanguard",
                            "Breaching Party",
                            "Royal Reckoning"
                    ),
                    List.of(
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 4, false, false),
                                    new RaidCallEntityEntry(EntityType.PILLAGER, null, 3, false, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 5, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BANNER_CAPTAIN, "Banner Captain", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BLACKPOWDER_BREACHER, "Blackpowder Breacher", 1, true, false),
                                    new RaidCallEntityEntry(EntityType.PILLAGER, null, 3, false, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 6, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BANNER_CAPTAIN, "Banner Captain", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_ALCHEMIST, "Royal Alchemist", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BLACKPOWDER_BREACHER, "Blackpowder Breacher", 1, true, false),
                                    new RaidCallEntityEntry(EntityType.PILLAGER, null, 4, false, false)
                            )
                    ),
                    EntityType.PILLAGER
            );
            case DIAMOND -> new RaidCallProfile(
                    tier,
                    "Prince's Siege",
                    List.of(
                            "Prince's Vanguard",
                            "Royal Advance",
                            "Prince Arrives",
                            "Prince's Wrath"
                    ),
                    List.of(
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 4, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 2, true, false),
                                    new RaidCallEntityEntry(EntityType.PILLAGER, null, 3, false, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 5, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 3, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_ALCHEMIST, "Royal Alchemist", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BLACKPOWDER_BREACHER, "Blackpowder Breacher", 1, true, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.PILLAGER_PRINCE, "Pillager Prince", 1, true, true),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 4, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_VEX, "Royal Vex", 2, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 1, true, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.PILLAGER_PRINCE, "Pillager Prince", 1, true, true),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 5, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 6, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_ALCHEMIST, "Royal Alchemist", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BLACKPOWDER_BREACHER, "Blackpowder Breacher", 1, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 1, true, false)
                            )
                    ),
                    CataclysmEntities.ROYAL_VEX
            );
            case NETHERITE -> new RaidCallProfile(
                    tier,
                    "King's Siege",
                    List.of(
                            "Royal Muster",
                            "Prince's Advance",
                            "Arcane Pressure",
                            "King's Legion",
                            "Rafiu's Wrath"
                    ),
                    List.of(
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 5, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BANNER_CAPTAIN, "Banner Captain", 1, true, false),
                                    new RaidCallEntityEntry(EntityType.PILLAGER, null, 4, false, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 4, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_ALCHEMIST, "Royal Alchemist", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BLACKPOWDER_BREACHER, "Blackpowder Breacher", 2, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 1, true, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.PILLAGER_PRINCE, "Pillager Prince", 1, true, true),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 5, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_VEX, "Royal Vex", 3, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 1, true, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.KINGS_ILLUSIONER, "King's Illusioner", 1, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 7, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 4, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_ALCHEMIST, "Royal Alchemist", 1, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 1, true, false)
                            ),
                            List.of(
                                    new RaidCallEntityEntry(CataclysmEntities.PILLAGER_PRINCE, "Rafiu, King of the Raid", 1, true, true),
                                    new RaidCallEntityEntry(CataclysmEntities.PILLAGER_PRINCE, "Pillager Prince", 1, true, true),
                                    new RaidCallEntityEntry(CataclysmEntities.PRINCES_GUARD, "Prince's Guard", 6, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_PILLAGER_GUARD, "Royal Pillager Guard", 8, false, false),
                                    new RaidCallEntityEntry(CataclysmEntities.BANNER_CAPTAIN, "Banner Captain", 2, true, false),
                                    new RaidCallEntityEntry(CataclysmEntities.ROYAL_VEX, "Royal Vex", 4, true, false),
                                    new RaidCallEntityEntry(EntityType.RAVAGER, null, 2, true, false)
                            )
                    ),
                    CataclysmEntities.ROYAL_VEX
            );
        };
    }
}
