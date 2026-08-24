package parzival.cataclysm.character.type.parzival.cursed_phoenix.effect;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.UUID;

public class CursedPhoenixEffect extends StatusEffect {

    private static final UUID ATTACK_DAMAGE_MODIFIER = UUID.fromString("d9e6f84f-19aa-4a0e-8e2b-abc123456789");
    private static final UUID MOVEMENT_SPEED_MODIFIER = UUID.fromString("aef6c102-76b7-4c3e-8cfa-def123456789");
    private static final UUID KNOCKBACK_RESISTANCE_MODIFIER = UUID.fromString("3b17a0f1-32cd-49ac-b9d7-9c9876ff1234");

    public CursedPhoenixEffect() {
        super(StatusEffectCategory.BENEFICIAL, 0x7C3DD6); // this purple is your base, but you can mess with it later

        this.addAttributeModifier(EntityAttributes.GENERIC_ATTACK_DAMAGE, ATTACK_DAMAGE_MODIFIER.toString(), 1.0, EntityAttributeModifier.Operation.ADDITION);
        this.addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, MOVEMENT_SPEED_MODIFIER.toString(), 0.1, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
        this.addAttributeModifier(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, KNOCKBACK_RESISTANCE_MODIFIER.toString(), 0.2, EntityAttributeModifier.Operation.ADDITION);
    }

    public Optional<Identifier> getSprite() {
        return Optional.of(new Identifier("cataclysm", "mob_effect/cursed_phoenix"));
    }

    @Override
    public void applyUpdateEffect(LivingEntity entity, int amplifier) {
        // Add cool stuff here if you want — fire trails? Screaming souls? Banana peel physics?
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return true;
    }
}
