package parzival.cataclysm.character.type.rafiu.royalraid.tiers;

import net.minecraft.entity.mob.MobEntity;
import parzival.cataclysm.character.type.rafiu.royalraid.RaidCallEntityEntry;
import parzival.cataclysm.character.type.rafiu.royalraid.raidhorn.RaidHornTier;

public interface RoyalRaidTierLogic {
    RaidHornTier getTier();

    float getGatheringHornPitch();

    float getWaveHornPitch(int wave);

    double getPlayerScale(int nearbyPlayers);

    int getReinforcementCooldownTicks();

    void prepareSiegeMob(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry);
}