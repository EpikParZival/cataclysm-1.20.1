package parzival.cataclysm.mixin.hurling;

import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;

@Mixin(value = ScytheItem.class, remap = false)
public abstract class ArsenalScytheHitEffectsMixin {
    @Inject(method = "playHitSound", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$cancelThrownOrPinningWeaponHitSound(PlayerEntity player, CallbackInfo ci) {
        if (cataclysm$shouldSuppressScytheHitEffect(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "spawnHitParticles", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$cancelThrownOrPinningWeaponHitParticles(PlayerEntity player, CallbackInfo ci) {
        if (cataclysm$shouldSuppressScytheHitEffect(player)) {
            ci.cancel();
        }
    }

    private boolean cataclysm$shouldSuppressScytheHitEffect(PlayerEntity player) {
        return player != null
                && (HurlingBackSlotHelper.isThrownDisabledStack(player.getMainHandStack())
                || HurlingBackSlotHelper.isHoldingDisabledBackWeapon(player)
                || HurlingBackSlotHelper.isBackWeaponDisabled(player));
    }
}
