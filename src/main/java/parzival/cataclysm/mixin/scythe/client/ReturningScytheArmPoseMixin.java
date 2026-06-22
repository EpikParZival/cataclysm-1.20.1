package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ClientPlayerEntity.class)
public abstract class ReturningScytheArmPoseMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$tickReturnPoseWithoutUsingItem(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;

        tickPose(player.getMainHandStack());
        tickPose(player.getOffHandStack());
        tickPose(ScytheBackSlotHelper.getBackWeapon(player));
    }

    private void tickPose(ItemStack stack) {
        if (ScytheBackSlotHelper.shouldKeepReturnArmPose(stack)) {
            ScytheBackSlotHelper.tickReturnArmPose(stack);
        }
    }
}
