package parzival.cataclysm.mixin.combat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.combat.Combo;

/**
 * How charged a swing is, as it begins, before vanilla starts the attack indicator over ({@code Combo.swing}):
 * only a charged swing is a move of the chain.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityComboMixin {

    @Inject(method = "attack", at = @At("HEAD"))
    private void cataclysm$swingCharge(Entity target, CallbackInfo ci) {
        Combo.swing((PlayerEntity) (Object) this);
    }
}
