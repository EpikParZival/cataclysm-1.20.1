package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.mob.EvokerFangsEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EvokerFangsEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

@Mixin(EvokerFangsEntityRenderer.class)
public abstract class DuskbinderFangsRendererMixin {
    @Inject(method="render(Lnet/minecraft/entity/mob/EvokerFangsEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",at=@At("HEAD"))
    private void cataclysm$jawOpen(EvokerFangsEntity e,float yaw,float dt,MatrixStack m,VertexConsumerProvider v,int light,CallbackInfo ci){
        if(Duskbinder.giant(e)){m.push();m.scale(3.9F,3.55F,3.9F);}
    }
    @Inject(method="render(Lnet/minecraft/entity/mob/EvokerFangsEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",at=@At("RETURN"))
    private void cataclysm$jawClose(EvokerFangsEntity e,float yaw,float dt,MatrixStack m,VertexConsumerProvider v,int light,CallbackInfo ci){
        if(Duskbinder.giant(e))m.pop();
    }
}
