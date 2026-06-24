package parzival.cataclysm.mixin.loyalty;

import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class LoyaltyPlayerActionDropProtectionMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onPlayerAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventPlayerActionDroppingThrownLoyaltyPlaceholder(PlayerActionC2SPacket packet, CallbackInfo ci) {
        PlayerActionC2SPacket.Action action = packet.getAction();
        boolean dropping = action == PlayerActionC2SPacket.Action.DROP_ITEM || action == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS;
        boolean swappingOffhand = action == PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND;

        if (dropping && LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.getMainHandStack())) {
            this.player.currentScreenHandler.sendContentUpdates();
            ci.cancel();
            return;
        }

        if (swappingOffhand && (LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.getMainHandStack()) || LoyaltySlotReturnHelper.isThrownPlaceholder(this.player.getOffHandStack()))) {
            this.player.currentScreenHandler.sendContentUpdates();
            ci.cancel();
        }
    }
}
