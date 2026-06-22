package parzival.cataclysm.mixin.scythe.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;

@Mixin(PlayerEntityRenderer.class)
public abstract class ReturningScythePlayerModelPoseMixin {
    @Shadow
    public abstract PlayerEntityModel<AbstractClientPlayerEntity> getModel();

    @Inject(method = "setModelPose", at = @At("TAIL"), require = 0)
    private void cataclysm$raiseArmForReturningScythe(AbstractClientPlayerEntity player, CallbackInfo ci) {
        Arm arm = getRecallPoseArm(player);
        if (arm == null) return;

        PlayerEntityModel<AbstractClientPlayerEntity> model = getModel();
        if (arm == Arm.RIGHT) {
            model.rightArmPose = BipedEntityModel.ArmPose.THROW_SPEAR;
        } else {
            model.leftArmPose = BipedEntityModel.ArmPose.THROW_SPEAR;
        }
    }

    private Arm getRecallPoseArm(AbstractClientPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        if (ScytheBackSlotHelper.shouldUseRecallArmPose(main)) {
            return player.getMainArm();
        }

        ItemStack offhand = player.getOffHandStack();
        if (ScytheBackSlotHelper.shouldUseRecallArmPose(offhand)) {
            return player.getMainArm().getOpposite();
        }

        if (ScytheBackSlotHelper.isHoldingDisabledBackWeapon(player)
                && ScytheBackSlotHelper.shouldUseRecallArmPose(ScytheBackSlotHelper.getBackWeapon(player))) {
            return player.getMainArm();
        }

        return null;
    }
}
