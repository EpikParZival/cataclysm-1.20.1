package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.ScythePinning;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class PinnedClientBlockBreakingMixin {
    @Shadow @Final private MinecraftClient client;

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedClientAttackBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (client.player != null && ScythePinning.isPlayerPinned(client.player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void cataclysm$blockPinnedClientBlockBreakingProgress(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (client.player != null && ScythePinning.isPlayerPinned(client.player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "breakBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockPinnedClientBreakBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (client.player != null && ScythePinning.isPlayerPinned(client.player)) {
            cir.setReturnValue(false);
        }
    }
}
