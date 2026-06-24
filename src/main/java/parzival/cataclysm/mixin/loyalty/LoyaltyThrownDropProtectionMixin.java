package parzival.cataclysm.mixin.loyalty;

import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ServerPlayerEntity.class)
public abstract class LoyaltyThrownDropProtectionMixin {
    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventDroppingThrownLoyaltyPlaceholder(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        if (LoyaltySlotReturnHelper.isThrownPlaceholder(player.getMainHandStack())) {
            player.currentScreenHandler.sendContentUpdates();
            cir.setReturnValue(false);
        }
    }
}
