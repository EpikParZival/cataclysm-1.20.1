package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;

@Mixin(PlayerEntityRenderer.class)
public abstract class ReturningHurledWeaponPlayerModelPoseMixin {
    @Inject(method = "setModelPose", at = @At("TAIL"), require = 0)
    private void cataclysm$raiseArmForReturningScythe(AbstractClientPlayerEntity player, CallbackInfo ci) {
        Arm arm = cataclysm$getRecallPoseArm(player);
        if (arm == null) return;

        PlayerEntityModel model = cataclysm$getPlayerModel();
        if (arm == Arm.RIGHT) {
            model.rightArmPose = BipedEntityModel.ArmPose.THROW_SPEAR;
        } else {
            model.leftArmPose = BipedEntityModel.ArmPose.THROW_SPEAR;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Unique
    private PlayerEntityModel cataclysm$getPlayerModel() {
        return (PlayerEntityModel) ((LivingEntityRenderer) (Object) this).getModel();
    }

    @Unique
    private Arm cataclysm$getRecallPoseArm(AbstractClientPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        if (HurlingBackSlotHelper.shouldUseRecallArmPose(main)) {
            return player.getMainArm();
        }

        ItemStack offhand = player.getOffHandStack();
        if (HurlingBackSlotHelper.shouldUseRecallArmPose(offhand)) {
            return player.getMainArm().getOpposite();
        }

        if (HurlingBackSlotHelper.isHoldingDisabledBackWeapon(player)
                && HurlingBackSlotHelper.shouldUseRecallArmPose(HurlingBackSlotHelper.getBackWeapon(player))) {
            return player.getMainArm();
        }

        return null;
    }
}