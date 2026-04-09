package parzival.cataclysm.character.type.rafiu.pillager_king.tiers;

import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.item.Items;
import parzival.cataclysm.character.type.rafiu.pillager_king.RaidCallEntityEntry;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

public final class DiamondRoyalRaidTierLogic extends AbstractRoyalRaidTierLogic {
    public DiamondRoyalRaidTierLogic() {
        super(RaidHornTier.DIAMOND);
    }

    @Override
    public float getGatheringHornPitch() {
        return 0.78F;
    }

    @Override
    public float getWaveHornPitch(int wave) {
        return Math.max(0.58F, 0.95F - (wave * 0.05F));
    }

    @Override
    public int getReinforcementCooldownTicks() {
        return 130;
    }

    @Override
    protected double getPlayerScaleStep() {
        return 0.45D;
    }

    @Override
    protected void applyTierSpecificMobTweaks(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry) {
        applyBaselineIllagerResistance(mob);

        if (entry.elite()) {
            applyElitePack(mob, 1, 0);
        }

        if (entry.boss()) {
            applyBossPack(mob, 1, 1, 3);
        }

        if (mob instanceof PillagerEntity pillager) {
            configurePillager(
                    pillager,
                    wave >= 4 ? Items.DIAMOND_HELMET : Items.IRON_HELMET,
                    wave >= 3 ? (wave >= 5 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE) : Items.AIR,
                    wave >= 5 ? Items.IRON_LEGGINGS : Items.AIR,
                    wave >= 5 ? Items.IRON_BOOTS : Items.AIR
            );
        } else if (mob instanceof VindicatorEntity vindicator) {
            configureVindicator(
                    vindicator,
                    wave >= 4 ? Items.DIAMOND_HELMET : Items.IRON_HELMET,
                    wave >= 4 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE,
                    wave >= 3 ? Items.IRON_LEGGINGS : Items.AIR,
                    wave >= 3 ? Items.IRON_BOOTS : Items.AIR
            );
        } else if (mob instanceof EvokerEntity evoker) {
            configureEvoker(
                    evoker,
                    wave >= 5 ? Items.DIAMOND_HELMET : Items.IRON_HELMET,
                    wave >= 4 ? Items.IRON_CHESTPLATE : Items.AIR
            );
            applyBossPack(evoker, wave >= 4 ? 2 : 1, 0, wave >= 4 ? 3 : 2);
        } else if (mob instanceof IllusionerEntity illusioner) {
            configureIllusioner(
                    illusioner,
                    wave >= 5 ? Items.DIAMOND_HELMET : Items.IRON_HELMET,
                    wave >= 4 ? Items.IRON_CHESTPLATE : Items.AIR
            );
            applyBossPack(illusioner, wave >= 5 ? 2 : 1, 0, wave >= 5 ? 3 : 2);
            addEffect(illusioner, net.minecraft.entity.effect.StatusEffects.SPEED, 1);
        } else if (mob instanceof WitchEntity witch) {
            configureWitch(witch, wave >= 4 ? Items.IRON_HELMET : Items.AIR);
            addEffect(witch, net.minecraft.entity.effect.StatusEffects.RESISTANCE, wave >= 4 ? 2 : 1);
            addEffect(witch, net.minecraft.entity.effect.StatusEffects.HEALTH_BOOST, wave >= 4 ? 2 : 1);
        } else if (mob instanceof RavagerEntity ravager) {
            applyRavagerPack(ravager, 1, 1, 3);
        } else if (mob instanceof VexEntity vex) {
            applyVexPack(vex, 1, 0, nearbyPlayers >= 3 ? 2 : 1);
        }
    }
}