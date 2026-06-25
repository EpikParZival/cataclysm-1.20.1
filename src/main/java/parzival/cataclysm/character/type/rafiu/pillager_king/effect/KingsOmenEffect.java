package parzival.cataclysm.character.type.rafiu.pillager_king.effect;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.util.Identifier;

import java.util.Optional;

public class KingsOmenEffect extends StatusEffect {
    public static final int ROYAL_RAID_AMPLIFIER = 0;
    public static final int PRINCES_RAID_AMPLIFIER = 1;
    public static final int KINGS_RAID_AMPLIFIER = 2;

    public static final int MIN_RAID_AMPLIFIER = ROYAL_RAID_AMPLIFIER;
    public static final int MAX_RAID_AMPLIFIER = KINGS_RAID_AMPLIFIER;

    public KingsOmenEffect() {
        super(StatusEffectCategory.BENEFICIAL, 0x6E0E10);
    }

    public Optional<Identifier> getSprite() {
        return Optional.of(new Identifier("cataclysm", "mob_effect/kings_omen"));
    }

    public static int normalizeRaidAmplifier(int amplifier) {
        if (amplifier < MIN_RAID_AMPLIFIER) {
            return MIN_RAID_AMPLIFIER;
        }
        return Math.min(amplifier, MAX_RAID_AMPLIFIER);
    }

    public static boolean isRoyalRaid(int amplifier) {
        return normalizeRaidAmplifier(amplifier) == ROYAL_RAID_AMPLIFIER;
    }

    public static boolean isPrincesRaid(int amplifier) {
        return normalizeRaidAmplifier(amplifier) == PRINCES_RAID_AMPLIFIER;
    }

    public static boolean isKingsRaid(int amplifier) {
        return normalizeRaidAmplifier(amplifier) == KINGS_RAID_AMPLIFIER;
    }

    @Override
    public void applyUpdateEffect(LivingEntity entity, int amplifier) {
        // Intentionally empty.
        // This effect is a Spell Engine marker/status bridge.
        // Java-side raid code should detect the effect, read the amplifier,
        // trigger the correct raid tier, and then remove the effect.
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return false;
    }
}