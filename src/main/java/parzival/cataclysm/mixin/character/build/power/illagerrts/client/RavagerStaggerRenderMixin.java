package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.RavagerStunVisuals;

@Mixin(LivingEntityRenderer.class)
abstract class RavagerStaggerRenderMixin {
    @Inject(method="setupTransforms",at=@At("TAIL"))
    private void cataclysm$staggerPose(LivingEntity e,MatrixStack m,float animationProgress,float yaw,float tickDelta,CallbackInfo ci){
        RavagerStunVisuals.pose(e,m,tickDelta);
    }
}
