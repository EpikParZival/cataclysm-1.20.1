package parzival.cataclysm.mixin.character.build.power.illagerrts;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.ability.PillagerAura;

/**
 * Stops raid mobs from ever selecting a Pillager-Plus-protected player as a target.
 *
 * <p>The Pillager Aura used to work purely after the fact: every few ticks it scanned for
 * raid mobs whose {@code getTarget()} was a protected player and cleared it. That never
 * stopped the mob <em>choosing</em> the target, only un-chose it a moment later, so vanilla
 * AI re-acquired on its next pass and the cycle repeated forever. Visibly, a pillager would
 * raise its crossbow, get pulled off mid-charge, lower it, and immediately start again —
 * permanently aiming at someone it could never shoot.</p>
 *
 * <p>Blocking at {@code canTarget} removes the cause instead of the symptom: the target is
 * never selected, so no attack goal ever starts and there is nothing to cancel. The tick
 * scan stays as a backstop for mobs that were already locked on when protection was granted.</p>
 *
 * <p>This is the same fix {@code LivingEntityCanTargetMixin} applies for Ace's Piglin Aura,
 * whose javadoc has described this exact failure mode all along — Rafiu's aura simply never
 * got it. Two mixins on one method is fine; each only answers for its own aura.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPillagerTargetMixin {

    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockRaidTargetingProtected(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof net.minecraft.entity.mob.VexEntity vex && vex.getOwner() instanceof net.minecraft.entity.raid.RaiderEntity owner
                && (parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.defensive(owner)
                && !parzival.cataclysm.character.build.power.illagerrts.raid.RaidOrders.defensiveTarget(owner,target)
                || parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.active(owner)
                || parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.isResident(owner)
                && (!parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.canFight(owner)
                || !parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.validThreat(target)))) {
            cir.setReturnValue(false); return;
        }
        if (parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath.active(self)
                || self instanceof net.minecraft.entity.raid.RaiderEntity raider
                && parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.isActor(raider)
                && !parzival.cataclysm.character.build.power.illagerrts.rts.RtsActors.canFight(raider)
                || PillagerAura.blocksTargeting(self, target)
                ||parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.isRaidSource(self)
                &&parzival.cataclysm.character.build.power.illagerrts.rts.RtsProtection.protects(target)) {
            cir.setReturnValue(false);
        }
    }
}
