package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(MinecraftClient.class)
public abstract class PinnedClientMinecraftBlockBreakingMixin {
    @Shadow public net.minecraft.client.network.ClientPlayerEntity player;

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$cancelPinnedHeldBlockBreaking(boolean breaking, CallbackInfo ci) {
        if (player != null && ScythePinning.isPlayerPinned(player)) {
            ci.cancel();
        }
    }
}
