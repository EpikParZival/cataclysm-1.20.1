package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.combat.Combo;

/**
 * Paralysed by a stun blast, whatever you stand on is ice: the ground's slipperiness in {@code travel} is
 * ice's, so you slide on the way you were going. The effect has already taken your own speed, so nothing
 * steers. In a clash, your own ground is slick too, and slicker as it starts, so you slide when you are
 * thrown apart and walk heavily after ({@code Sorcery.slipperiness}). Runs wherever the body is moved: on
 * the server for mobs, on a player's own client for them.
 *
 * <p>And the chain, round every hit on the server: as it begins, how much harder it lands for the move it
 * is and the chain so far ({@code Sorcery.amplify}, or {@code Combo.amplify} for whatever Sorcery does not
 * claim); as it ends, whether it landed, so the chain links (or, for whoever was hit, breaks) and the move
 * does what it does ({@code Sorcery.landed}, {@code Combo.landed}). At the return of {@code damage}, the
 * one place that says whether a hit did anything.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySorceryMixin {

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
