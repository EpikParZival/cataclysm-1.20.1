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

public final class NetheriteRoyalRaidTierLogic extends AbstractRoyalRaidTierLogic {
    public NetheriteRoyalRaidTierLogic() {
        super(RaidHornTier.NETHERITE);
    }

    @Override
    public float getGatheringHornPitch() {
        return 0.70F;
    }

    @Override
    public float getWaveHornPitch(int wave) {
        return Math.max(0.55F, 0.92F - (wave * 0.05F));
    }

    @Override
    public int getReinforcementCooldownTicks() {
        return 100;
    }

    @Override
    protected double getPlayerScaleStep() {
        return 0.55D;
    }

    @Override
    protected void applyTierSpecificMobTweaks(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry) {
        applyBaselineIllagerResistance(mob);

        if (entry.elite()) {
            applyElitePack(mob, 1, 0);
        }

        if (entry.boss()) {
            applyBossPack(mob, 2, 2, 4);
        }

        addEffect(mob, net.minecraft.entity.effect.StatusEffects.ABSORPTION, entry.boss() ? 2 : 1);

        if (mob instanceof PillagerEntity pillager) {
            configurePillager(
                    pillager,
                    Items.DIAMOND_HELMET,
                    wave >= 3 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE,
                    wave >= 4 ? Items.IRON_LEGGINGS : Items.AIR,
                    wave >= 4 ? Items.IRON_BOOTS : Items.AIR
            );
        } else if (mob instanceof VindicatorEntity vindicator) {
            configureVindicator(
                    vindicator,
                    Items.DIAMOND_HELMET,
                    Items.DIAMOND_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.IRON_BOOTS
            );
        } else if (mob instanceof EvokerEntity evoker) {
            configureEvoker(evoker, Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE);
            applyBossPack(evoker, 2, 0, 3);
        } else if (mob instanceof IllusionerEntity illusioner) {
            configureIllusioner(illusioner, Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE);
            applyBossPack(illusioner, 2, 0, 3);
            addEffect(illusioner, net.minecraft.entity.effect.StatusEffects.SPEED, 1);
        } else if (mob instanceof WitchEntity witch) {
            configureWitch(witch, Items.IRON_HELMET);
            addEffect(witch, net.minecraft.entity.effect.StatusEffects.RESISTANCE, 2);
            addEffect(witch, net.minecraft.entity.effect.StatusEffects.HEALTH_BOOST, 2);
        } else if (mob instanceof RavagerEntity ravager) {
            applyRavagerPack(ravager, 2, 1, 4);
        } else if (mob instanceof VexEntity vex) {
            applyVexPack(vex, 1, 1, nearbyPlayers >= 3 ? 3 : 2);
        }
    }
}