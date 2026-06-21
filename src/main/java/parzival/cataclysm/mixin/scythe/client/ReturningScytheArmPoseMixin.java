package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(ClientPlayerEntity.class)
public abstract class ReturningScytheArmPoseMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("HEAD"))
    private void cataclysm$keepRecallArmRaised(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;

        Hand hand = cataclysm$getRecallPoseHand(player);
        if (hand == null) return;

        player.setCurrentHand(hand);
        ScytheBackSlotHelper.tickReturnArmPose(player.getStackInHand(hand));
    }

    private Hand cataclysm$getRecallPoseHand(ClientPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        if (ScytheBackSlotHelper.isThrownDisabledStack(main) || ScytheBackSlotHelper.shouldKeepReturnArmPose(main)) {
            return Hand.MAIN_HAND;
        }

        ItemStack offhand = player.getOffHandStack();
        if (ScytheBackSlotHelper.isThrownDisabledStack(offhand) || ScytheBackSlotHelper.shouldKeepReturnArmPose(offhand)) {
            return Hand.OFF_HAND;
        }

        return null;
    }
}
