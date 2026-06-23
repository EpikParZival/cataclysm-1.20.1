package parzival.cataclysm.mixin.scythe;

import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(value = ScytheItem.class, remap = false)
public abstract class ArsenalScytheHitEffectsMixin {
    @Inject(method = "playHitSound", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$cancelThrownOrPinnedScytheHitSound(PlayerEntity player, CallbackInfo ci) {
        if (cataclysm$shouldSuppressScytheHitEffect(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "spawnHitParticles", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$cancelThrownOrPinnedScytheHitParticles(PlayerEntity player, CallbackInfo ci) {
        if (cataclysm$shouldSuppressScytheHitEffect(player)) {
            ci.cancel();
        }
    }

    private boolean cataclysm$shouldSuppressScytheHitEffect(PlayerEntity player) {
        return player != null
                && (ScytheBackSlotHelper.isThrownDisabledStack(player.getMainHandStack())
                || ScytheBackSlotHelper.isHoldingDisabledBackWeapon(player)
                || ScytheBackSlotHelper.isBackWeaponDisabled(player));
    }
}
