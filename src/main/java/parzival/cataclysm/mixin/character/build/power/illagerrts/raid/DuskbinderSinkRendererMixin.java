package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.StarfallSoulSink;

@Mixin(EntityRenderDispatcher.class)
public abstract class DuskbinderSinkRendererMixin {
    @Inject(method="render",at=@At("HEAD"))
    private void cataclysm$dip(Entity e,double x,double y,double z,float yaw,float dt,MatrixStack m,VertexConsumerProvider v,int light,CallbackInfo ci){
        double amt=StarfallSoulSink.renderDepth(e,dt);if(amt>0){m.push();m.translate(0,-amt,0);}
    }
    @Inject(method="render",at=@At("RETURN"))
    private void cataclysm$rise(Entity e,double x,double y,double z,float yaw,float dt,MatrixStack m,VertexConsumerProvider v,int light,CallbackInfo ci){
        if(StarfallSoulSink.renderDepth(e,dt)>0)m.pop();
    }
}
