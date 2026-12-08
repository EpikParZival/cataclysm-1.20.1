package parzival.cataclysm.mixin.character.build.domain.vampire;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.domain.overlay.vampire.UndeadAura;

/**
 * The half of the undead aura {@code canTarget} cannot cover: a target handed to a mob rather than chosen by
 * it. Group revenge ({@code RevengeGoal#callSameTypeForRevenge}), a zombie's reinforcements and a zombified
 * piglin rallying its horde all call {@code setTarget} directly, and the attack goals that follow never ask
 * {@code canTarget} again. Refused here, the helpers simply keep whatever they were doing.
 *
 * <p>Cancelled rather than set to null, so a mob busy with someone else is not distracted from them.</p>
 */
@Mixin(MobEntity.class)
public abstract class MobEntityUndeadAuraSetTargetMixin {

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noHelpAgainstScott(LivingEntity target, CallbackInfo ci) {
        if (target != null && UndeadAura.blocksTargeting((MobEntity) (Object) this, target)) {
            ci.cancel();
        }
    }
}
