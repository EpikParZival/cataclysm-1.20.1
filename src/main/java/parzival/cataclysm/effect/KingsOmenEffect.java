package parzival.cataclysm.effect;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.util.Identifier;

import java.util.Optional;

public class KingsOmenEffect extends StatusEffect {

    public KingsOmenEffect() {
        super(StatusEffectCategory.BENEFICIAL, 0x6E0E10);
    }

    public Optional<Identifier> getSprite() {
        return Optional.of(new Identifier("cataclysm", "mob_effect/kings_omen"));
    }

    @Override
    public void applyUpdateEffect(LivingEntity entity, int amplifier) {
        // Custom behavior can go here later if you want.
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return false;
    }
}