package parzival.cataclysm.character.type.rafiu.pillager_king.tiers;

import net.minecraft.entity.mob.MobEntity;
import parzival.cataclysm.character.type.rafiu.pillager_king.RaidCallEntityEntry;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

public interface RoyalRaidTierLogic {
    RaidHornTier getTier();

    float getGatheringHornPitch();

    float getWaveHornPitch(int wave);

    double getPlayerScale(int nearbyPlayers);

    int getReinforcementCooldownTicks();

    void prepareSiegeMob(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry);
}