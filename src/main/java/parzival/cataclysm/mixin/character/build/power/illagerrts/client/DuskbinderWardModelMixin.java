package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.DuskbinderVisuals;

/** A client pose only. The caster retains its real spell, cooldown and vanilla AI during a channel. */
@Mixin(IllagerEntityModel.class)
public abstract class DuskbinderWardModelMixin {
    @Shadow @Final private ModelPart arms;
    @Shadow @Final private ModelPart rightArm;
    @Shadow @Final private ModelPart leftArm;

    @Inject(method="setAngles(Lnet/minecraft/entity/mob/IllagerEntity;FFFFF)V",at=@At("TAIL"))
    private void cataclysm$defendWard(IllagerEntity entity,float walk,float stride,float age,float yaw,float pitch,CallbackInfo ci){
        if(!(entity instanceof EvokerEntity evoker))return;
        float strength=DuskbinderVisuals.wardDefence(evoker,MathHelper.clamp(age-entity.age,0,1));
        if(strength<.02F)return;
        arms.visible=false;
        leftArm.visible=rightArm.visible=true;
        float lift=-2.76F+.036F*MathHelper.sin(age*.31F);
        rightArm.pitch=MathHelper.lerp(strength,rightArm.pitch,lift);
        leftArm.pitch=MathHelper.lerp(strength,leftArm.pitch,lift);
        rightArm.roll=MathHelper.lerp(strength,rightArm.roll,-.46F);
        leftArm.roll=MathHelper.lerp(strength,leftArm.roll,.46F);
        rightArm.yaw=MathHelper.lerp(strength,rightArm.yaw,-.08F);
        leftArm.yaw=MathHelper.lerp(strength,leftArm.yaw,.08F);
    }
}
