package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.combat.Combo;

/**
 * Paralysed by a stun blast, held still where it caught you: in place of {@code travel}, nothing pulls you down and
 * what was moving you dies away ({@code Sorcery.heldStill}; until 2026-12-12 the ground was ice and you slid on).
 * Caught flying, you plummet instead, and a mob does not think on the way down, so nothing it does holds it up; no fall
 * hurts, only the crash ({@code Sorcery.plummeting}, {@code spareFall}; 2026-12-13). Stunned by the riposte, and in a
 * clash, your own ground is slick, and in a clash slicker as it starts, so you slide when you are thrown apart and walk
 * heavily after ({@code Sorcery.slipperiness}). Runs wherever the body is moved: on the server for mobs, on a player's
 * own client for them.
 *
 * <p>Held, or plummeting, round {@code tickMovement}'s call of {@code travel} as well as at its head: ghasts, phantoms
 * and allays have a {@code travel} of their own that never reaches {@code LivingEntity}'s, and a player's moves them
 * as it flies before it does.</p>
 *
 * <p>And the chain, round every hit on the server: as it begins, how much harder it lands for the move it
 * is and the chain so far ({@code Sorcery.amplify}, or {@code Combo.amplify} for whatever Sorcery does not
 * claim); as it ends, whether it landed, so the chain links (or, for whoever was hit, breaks) and the move
 * does what it does ({@code Sorcery.landed}, {@code Combo.landed}). At the return of {@code damage}, the
 * one place that says whether a hit did anything.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySorceryMixin {

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void cataclysm$heldStill(Vec3d movementInput, CallbackInfo ci) {
        if (Sorcery.heldStill((LivingEntity) (Object) this)) ci.cancel();
    }

    @WrapWithCondition(method = "tickMovement",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;travel(Lnet/minecraft/util/math/Vec3d;)V"))
    private boolean cataclysm$travels(LivingEntity self, Vec3d movementInput) {
        return !Sorcery.heldStill(self);
    }

    @WrapWithCondition(method = "tickMovement",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;tickNewAi()V"))
    private boolean cataclysm$thinks(LivingEntity self) {
        return !(self instanceof MobEntity) || !Sorcery.plummeting(self);
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void cataclysm$spareFall(float fallDistance, float damageMultiplier, DamageSource source,
                                     CallbackInfoReturnable<Boolean> cir) {
        if (Sorcery.spareFall((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method = "travel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getSlipperiness()F"))
    private float cataclysm$onIce(float slipperiness) {
        return Sorcery.slipperiness((LivingEntity) (Object) this, slipperiness);
    }

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float cataclysm$chained(float amount, @Local(argsOnly = true) DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        float sorcery = Sorcery.amplify(self, source, amount);
        // Whatever Sorcery does not claim is the regular chain's to (Combo, everyone's).
        return Sorcery.claims(self) ? sorcery : Combo.amplify(self, source, sorcery);
    }

    @Inject(method = "damage", at = @At("RETURN"))
    private void cataclysm$landed(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Sorcery.landed((LivingEntity) (Object) this, source, cir.getReturnValueZ());
        Combo.landed((LivingEntity) (Object) this, source, cir.getReturnValueZ());
    }
}
