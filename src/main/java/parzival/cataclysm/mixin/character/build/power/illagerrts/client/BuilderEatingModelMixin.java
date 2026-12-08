package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla illager arms lack an eating pose; active item use is already synced. */
@Mixin(IllagerEntityModel.class)
public class BuilderEatingModelMixin {
    @Shadow @Final private ModelPart head;
    @Shadow @Final private ModelPart arms;
    @Shadow @Final private ModelPart rightArm;
    @Shadow @Final private ModelPart leftArm;

    @Inject(method="setAngles(Lnet/minecraft/entity/mob/IllagerEntity;FFFFF)V",at=@At("TAIL"))
    private void cataclysm$eatBread(IllagerEntity entity,float limbAngle,float limbDistance,float age,float headYaw,float headPitch,CallbackInfo ci) {
        if(!entity.isUsingItem()||!entity.getActiveItem().isOf(Items.BREAD))return;
        arms.visible=false;rightArm.visible=leftArm.visible=true;
        boolean right=entity.getMainArm()==Arm.RIGHT;
        ModelPart hand=right?rightArm:leftArm;
        hand.pitch=-1.45F+head.pitch*0.35F+MathHelper.sin(age*1.2F)*0.08F;
        hand.yaw=head.yaw+(right?-0.3F:0.3F);
        hand.roll=right?0.12F:-0.12F;
    }
}
