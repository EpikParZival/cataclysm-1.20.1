package parzival.cataclysm.character.type.rafiu.pillager_king.tiers;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import parzival.cataclysm.character.type.rafiu.pillager_king.RaidCallEntityEntry;
import parzival.cataclysm.character.type.rafiu.pillager_king.raidhorn.RaidHornTier;

public abstract class AbstractRoyalRaidTierLogic implements RoyalRaidTierLogic {
    private static final int LONG_DURATION = 20 * 120;

    private final RaidHornTier tier;

    protected AbstractRoyalRaidTierLogic(RaidHornTier tier) {
        this.tier = tier;
    }

    @Override
    public RaidHornTier getTier() {
        return tier;
    }

    @Override
    public double getPlayerScale(int nearbyPlayers) {
        return 1.0D + (Math.max(0, nearbyPlayers - 1) * getPlayerScaleStep());
    }

    @Override
    public void prepareSiegeMob(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry) {
        if (entry.customName() != null && !entry.customName().isBlank()) {
            mob.setCustomName(Text.literal(entry.customName()));
            mob.setCustomNameVisible(entry.boss());
        }

        applyCommonWaveBuffs(mob, wave, nearbyPlayers, entry);
        applyTierSpecificMobTweaks(mob, wave, nearbyPlayers, entry);
    }

    protected abstract double getPlayerScaleStep();

    protected abstract void applyTierSpecificMobTweaks(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry);

    protected void applyCommonWaveBuffs(MobEntity mob, int wave, int nearbyPlayers, RaidCallEntityEntry entry) {
        if (wave >= 2) {
            addEffect(mob, StatusEffects.RESISTANCE, 0);
        }

        if (wave >= 3) {
            addEffect(mob, StatusEffects.STRENGTH, 0);
        }

        if (wave >= 4) {
            addEffect(mob, StatusEffects.SPEED, 0);
        }

        if (wave >= 5 || nearbyPlayers >= 3) {
            addEffect(mob, StatusEffects.HEALTH_BOOST, 1);
        }

        if (entry.boss()) {
            addEffect(mob, StatusEffects.GLOWING, 0, 20 * 20);
        }
    }

    protected void addEffect(MobEntity mob, net.minecraft.entity.effect.StatusEffect effect, int amplifier) {
        addEffect(mob, effect, amplifier, LONG_DURATION);
    }

    protected void addEffect(MobEntity mob, net.minecraft.entity.effect.StatusEffect effect, int amplifier, int duration) {
        mob.addStatusEffect(new StatusEffectInstance(effect, duration, amplifier));
    }

    protected void applyBossPack(MobEntity mob, int resistance, int strength, int healthBoost) {
        addEffect(mob, StatusEffects.RESISTANCE, resistance);
        addEffect(mob, StatusEffects.STRENGTH, strength);
        addEffect(mob, StatusEffects.HEALTH_BOOST, healthBoost);
    }

    protected void applyElitePack(MobEntity mob, int strength, int speed) {
        addEffect(mob, StatusEffects.STRENGTH, strength);
        addEffect(mob, StatusEffects.SPEED, speed);
    }

    protected void equipArmor(MobEntity mob, Item head, Item chest, Item legs, Item feet) {
        if (head != Items.AIR) {
            mob.equipStack(EquipmentSlot.HEAD, new ItemStack(head));
        }
        if (chest != Items.AIR) {
            mob.equipStack(EquipmentSlot.CHEST, new ItemStack(chest));
        }
        if (legs != Items.AIR) {
            mob.equipStack(EquipmentSlot.LEGS, new ItemStack(legs));
        }
        if (feet != Items.AIR) {
            mob.equipStack(EquipmentSlot.FEET, new ItemStack(feet));
        }
    }

    protected void configurePillager(PillagerEntity pillager, Item head, Item chest, Item legs, Item feet) {
        pillager.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        equipArmor(pillager, head, chest, legs, feet);
    }

    protected void configureVindicator(VindicatorEntity vindicator, Item head, Item chest, Item legs, Item feet) {
        vindicator.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        equipArmor(vindicator, head, chest, legs, feet);
    }

    protected void configureEvoker(EvokerEntity evoker, Item head, Item chest) {
        equipArmor(evoker, head, chest, Items.AIR, Items.AIR);
    }

    protected void configureIllusioner(IllusionerEntity illusioner, Item head, Item chest) {
        illusioner.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        equipArmor(illusioner, head, chest, Items.AIR, Items.AIR);
    }

    protected void configureWitch(WitchEntity witch, Item head) {
        equipArmor(witch, head, Items.AIR, Items.AIR, Items.AIR);
    }

    protected void applyBaselineIllagerResistance(MobEntity mob) {
        if (mob instanceof IllagerEntity illager) {
            addEffect(illager, StatusEffects.RESISTANCE, 0);
        }
    }

    protected void applyRavagerPack(RavagerEntity ravager, int resistance, int strength, int healthBoost) {
        addEffect(ravager, StatusEffects.RESISTANCE, resistance);
        addEffect(ravager, StatusEffects.STRENGTH, strength);
        addEffect(ravager, StatusEffects.HEALTH_BOOST, healthBoost);
    }

    protected void applyVexPack(VexEntity vex, int speed, int strength, int healthBoost) {
        addEffect(vex, StatusEffects.SPEED, speed);
        addEffect(vex, StatusEffects.STRENGTH, strength);
        addEffect(vex, StatusEffects.HEALTH_BOOST, healthBoost);
    }
}