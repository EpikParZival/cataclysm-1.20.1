package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.compat.IrisCompat;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import parzival.cataclysm.character.build.power.illagerrts.raid.WardTotemEntity;

/** The real target rotates around its hitbox centre independently of the observer. */
public final class WardTotemRenderer extends EntityRenderer<WardTotemEntity> {
    public WardTotemRenderer(EntityRendererFactory.Context context) {super(context);}
    @Override public void render(WardTotemEntity entity,float yaw,float delta,MatrixStack m,VertexConsumerProvider out,int light){
        m.push();
        if(entity.getWorld().getEntityById(entity.getCasterEntityId()) instanceof EvokerEntity captain){
            Vec3d offset=captain.getLerpedPos(delta).subtract(entity.getLerpedPos(delta));
            m.translate(offset.x,offset.y+entity.getCrownOffsetY(),offset.z);
        }else m.translate(0,entity.getHeight()*.5,0);
        WardTotemModel.turn(m,entity.getWorld().getTime()+delta);
        WardTotemModel.draw(m,out.getBuffer(WardTotemModel.BODY),entity.getHitStage(),
            LightmapTextureManager.pack( Math.max(10,LightmapTextureManager.getBlockLightCoordinates(light)), LightmapTextureManager.getSkyLightCoordinates(light)), -1,1,false);
        int stage=entity.getHitStage();
        if(stage>0){
            WardTotemModel.draw(m,out.getBuffer(WardTotemModel.CRACK),stage,light,-1,1,true);
            double d=dispatcher.getSquaredDistanceToCamera(entity);
            if(d<=48*48&&!IrisCompat.renderingShadowPass()){
                boolean iris=IrisCompat.shaderPackInUse();
                WardTotemModel.crackLight(m,out.getBuffer(WardCrownBreak.glowLayer(iris)),stage,entity.getWorld().getTime()+delta,
                    -1,iris,MinecraftClient.getInstance().options.getHideLightningFlashes().getValue(),d>28*28);
            }
        }
        m.pop();
        super.render(entity,yaw,delta,m,out,light);
    }
    @Override public Identifier getTexture(WardTotemEntity e){return WardTotemModel.TEXTURE;}
}
