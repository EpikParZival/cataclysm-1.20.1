package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.MorphInstincts;

/**
 * The half {@code canTarget} cannot cover: a target handed to a mob rather than chosen by it.
 *
 * <p>Hitting one zombie in a pack calls {@code callSameTypeForRevenge}, which reaches into every zombie
 * nearby and <em>sets</em> their target outright — no predicate, no {@code canTarget}, no chance to
 * object. Without this, punching one member of a group in a costume brings the whole group, which is
 * the opposite of the rule: the mob you hit knows who you are, and the ones who only heard about it
 * do not.</p>
 *
 * <p>Cancelled rather than nulled, so a mob already busy with somebody else is not distracted from
 * them. The same shape as {@code MobEntityUndeadAuraSetTargetMixin}, for the same reason.</p>
 */
@Mixin(MobEntity.class)
public abstract class MobEntityMorphTargetMixin {

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void cataclysm$notHandedACostume(LivingEntity target, CallbackInfo ci) {
        if (target != null && MorphInstincts.hidden((MobEntity) (Object) this, target)) {
            ci.cancel();
        }
    }
}
