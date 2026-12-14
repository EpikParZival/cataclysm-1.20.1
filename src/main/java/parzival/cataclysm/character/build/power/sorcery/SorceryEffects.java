package parzival.cataclysm.character.build.power.sorcery;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.AttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.PowerSync;

/**
 * Sorcery's four status effects.
 *
 * <ul>
 *   <li><b>Sorcery</b> ({@code cataclysm:sorcery}): Sorcery on the first hotbar slot, whoever has it,
 *       with or without a character book, in their character's colours if they have one. For testing,
 *       and for giving it out. {@code /effect give @s cataclysm:sorcery infinite}.</li>
 *   <li><b>Stunned</b>: a stun blast's paralysis. No walking (movement speed to nothing), no jumping and
 *       no looking round (the client's input, {@code KeyboardInputSorceryMixin} and
 *       {@code EntitySorceryMixin}), held still where it was struck, in the air too, nothing pulling it down
 *       ({@code Sorcery.heldStill}, from {@code LivingEntitySorceryMixin}; it slid on as if on ice until 2026-12-12),
 *       its limbs locked as it was struck ({@code LivingEntityRendererSorceryMixin}); no casting.</li>
 *   <li><b>Held</b>: a parry's hold, while the parrier answers. Rooted (no walking, no knockback), free to
 *       look round and fight back; five jumps break it.</li>
 *   <li><b>Pinned</b> (2026-12-07): on whoever a beam of one's own is on, for as long as it is (a few ticks at a time,
 *       renewed). Stuck where they stand: no walking, no jumping ({@code KeyboardInputSorceryMixin}), no knockback;
 *       free to look round and fight back, so they can parry it into a clash.</li>
 * </ul>
 */
public final class SorceryEffects {

    public static final StatusEffect SORCERY = new Effect(StatusEffectCategory.BENEFICIAL, 0xB48CFF, true);
    public static final StatusEffect STUNNED = new Effect(StatusEffectCategory.HARMFUL, 0x9FD8FF, false)
            .addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, "5b0c7a1e-3f2d-4e8a-9c61-0d7e2b4a8f01",
                    -1.0D, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
    public static final StatusEffect HELD = new Effect(StatusEffectCategory.HARMFUL, 0xC8A0FF, false)
            .addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, "5b0c7a1e-3f2d-4e8a-9c61-0d7e2b4a8f02",
                    -1.0D, EntityAttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, "5b0c7a1e-3f2d-4e8a-9c61-0d7e2b4a8f03",
                    1.0D, EntityAttributeModifier.Operation.ADDITION);
    public static final StatusEffect PINNED = new Effect(StatusEffectCategory.HARMFUL, 0xFFE0A0, false)
            .addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, "5b0c7a1e-3f2d-4e8a-9c61-0d7e2b4a8f04",
                    -1.0D, EntityAttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, "5b0c7a1e-3f2d-4e8a-9c61-0d7e2b4a8f05",
                    1.0D, EntityAttributeModifier.Operation.ADDITION);

    private SorceryEffects() {
    }

    public static void register() {
        Registry.register(Registries.STATUS_EFFECT, Cataclysm.id("sorcery"), SORCERY);
        Registry.register(Registries.STATUS_EFFECT, Cataclysm.id("stunned"), STUNNED);
        Registry.register(Registries.STATUS_EFFECT, Cataclysm.id("held"), HELD);
        Registry.register(Registries.STATUS_EFFECT, Cataclysm.id("pinned"), PINNED);
    }

    /** A status effect with nothing to do each tick; Sorcery's tells the player's client at once when it comes and goes. */
    private static final class Effect extends StatusEffect {

        private final boolean grants;

        Effect(StatusEffectCategory category, int colour, boolean grants) {
            super(category, colour);
            this.grants = grants;
        }

        @Override
        public void onApplied(LivingEntity entity, AttributeContainer attributes, int amplifier) {
            super.onApplied(entity, attributes, amplifier);
            if (this.grants && entity instanceof ServerPlayerEntity player) PowerSync.sync(player);
        }

        @Override
        public void onRemoved(LivingEntity entity, AttributeContainer attributes, int amplifier) {
            super.onRemoved(entity, attributes, amplifier);
            // Gone this tick, so the slot it gave is told gone on the next sync rather than now, while the
            // effect is still in the map; a second later at most.
        }
    }
}
