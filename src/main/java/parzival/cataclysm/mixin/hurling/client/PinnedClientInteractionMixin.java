package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.hurling.HurlingPinning;

@Mixin(MinecraftClient.class)
public abstract class PinnedClientInteractionMixin {
    @Shadow @Nullable public ClientPlayerEntity player;

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedClientAttack(CallbackInfoReturnable<Boolean> cir) {
        if (player != null && HurlingPinning.isPlayerPinned(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedClientUse(CallbackInfo ci) {
        if (player != null && HurlingPinning.isPlayerPinned(player)) {
            ci.cancel();
        }
    }
    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedClientHeldAttack(boolean breaking, CallbackInfo ci) {
        if (player != null && HurlingPinning.isPlayerPinned(player)) {
            ci.cancel();
        }
    }

}
