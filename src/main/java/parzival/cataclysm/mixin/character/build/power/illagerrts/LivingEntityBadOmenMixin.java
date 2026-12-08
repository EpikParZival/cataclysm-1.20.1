package parzival.cataclysm.mixin.character.build.power.illagerrts;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.ability.PillagerAura;

/**
 * Refuses Bad Omen to the Illager and every Pillager Plus member.
 *
 * <p>The aura already makes raid mobs refuse to fight these players, so a raid triggered on
 * one of them was a raid that could never threaten them — it just spawned a standing mob
 * pile that harassed the village while ignoring the person who caused it. Killing a raid
 * captain shouldn't put a target on the back of someone the pillagers answer to.</p>
 *
 * <p>{@code canHaveStatusEffect} is the correct hook rather than clearing the effect on a
 * tick: {@code LivingEntity#addStatusEffect} consults it before applying anything, so the
 * effect is never granted at all. Nothing to strip, no window where the omen briefly exists,
 * and the "Bad Omen" toast never appears.</p>
 *
 * <p>Only Bad Omen is refused. Every other effect, including ones raid mobs inflict, is left
 * alone — this is about raid eligibility, not immunity.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBadOmenMixin {

    @Inject(method = "canHaveStatusEffect", at = @At("HEAD"), cancellable = true)
    private void cataclysm$refuseBadOmenForPillagerAllies(StatusEffectInstance effect,
                                                          CallbackInfoReturnable<Boolean> cir) {
        if (effect.getEffectType() != StatusEffects.BAD_OMEN) {
            return;
        }

        if ((Object) this instanceof ServerPlayerEntity player && PillagerAura.isPillagerAlly(player)) {
            cir.setReturnValue(false);
        }
    }
}
