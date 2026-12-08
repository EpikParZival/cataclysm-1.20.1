package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.*;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;

/** Each accepted strike gets one local burst. Only the final hit draws any replacement geometry. */
final class WardCrownBreak {
    private static final RenderLayer GLOW=glow(false),IRIS_GLOW=glow(true);
    static RenderLayer glowLayer(boolean iris){return iris?IRIS_GLOW:GLOW;}
    private static RenderLayer glow(boolean iris){
        var phases=RenderLayer.MultiPhaseParameters.builder().program(iris?RenderPhase.EYES_PROGRAM:RenderPhase.LIGHTNING_PROGRAM)
            .transparency(RenderPhase.LIGHTNING_TRANSPARENCY).cull(RenderPhase.DISABLE_CULLING).writeMaskState(RenderPhase.COLOR_MASK);
        if(iris)phases.texture(new RenderPhase.Texture(WardTotemModel.WHITE,false,false)).lightmap(RenderPhase.ENABLE_LIGHTMAP);
        return RenderLayer.of("cataclysm_crown_flash"+(iris?"_iris":""),iris?VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL:VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,4096,false,false,phases.build(false));
    }
    private static final int LIGHT=LightmapTextureManager.MAX_LIGHT_COORDINATE;
    private static final ListOfRays RAYS=new ListOfRays();
    private static final class ListOfRays {
        final Vec3d[] directions=new Vec3d[13];
        ListOfRays(){
            for(int i=0;i<directions.length;i++){
                double y=1-2*(i+.5)/directions.length,r=Math.sqrt(1-y*y),a=i*2.39996323;
                directions[i]=new Vec3d(r*Math.cos(a),y,r*Math.sin(a));
            }
        }
    }
    private record Strike(int caster,long opening,Vec3d center,Vec3d surface,long tick,int stage,boolean reduced){}
    private static final ArrayList<Strike> active=new ArrayList<>(12);
    static boolean active(){return !active.isEmpty();}
    static void clear(){active.clear();}
    static void add(int caster,long opening,Vec3d center,Vec3d contact,long now,int stage){
        if(stage<1||stage>3)return;
        // A faster follow-up hit replaces the preceding light pulse for this crown.
        active.removeIf(e->e.caster==caster&&e.opening==opening);
        if(active.size()>=16)active.remove(0);
        active.add(new Strike(caster,opening,center,WardTotemModel.surfaceContact(center,contact,now),now,stage,MinecraftClient.getInstance().options.getHideLightningFlashes().getValue()));
    }
    static void tick(long now){active.removeIf(e->now-e.tick>=duration(e.stage));}
    private static int duration(int stage){return stage==3?31:stage==2?13:10;}
    static void render(WorldRenderContext ctx){
        if(!active())return;
        var m=ctx.matrixStack();var eye=ctx.camera().getPos();var out=LateWorldDraw.consumers();
        double now=ctx.world().getTime()+ctx.tickDelta();
        for(int pass=0;pass<3;pass++){
            boolean iris=IrisCompat.shaderPackInUse();var layer=pass==0?WardTotemModel.PIECES:pass==1?WardTotemModel.CRACK_PIECES:iris?IRIS_GLOW:GLOW;VertexConsumer buffer=null;
            for(var e:active){
                double age=now-e.tick;
                // Only the third strike detaches the fragments at their impact location.
                Vec3d at=e.stage==3?e.center:DuskbinderWardVisuals.crownCenter(e.caster,e.opening,e.center);
                if(age<0||age>=duration(e.stage)||eye.squaredDistanceTo(at)>80*80||pass<2&&e.stage!=3||pass==2&&e.reduced&&e.stage<3)continue;
                if(buffer==null){LateWorldDraw.prepareDepth();buffer=out.getBuffer(layer);}
                m.push();m.translate(at.x-eye.x,at.y-eye.y,at.z-eye.z);
                WardTotemModel.turn(m,e.stage==3?e.tick:now);
                if(pass<2){
                    float alpha=(float)MathHelper.clamp((31-age)/10,0,1);
                    WardTotemModel.draw(m,buffer,2,LIGHT,age,alpha,pass==1);
                }else {
                    if(e.stage==3)WardTotemModel.crackLight(m,buffer,2,now,age,iris,e.reduced,eye.squaredDistanceTo(at)>28*28);
                    if(!e.reduced){
                        m.translate(e.surface.x,e.surface.y,e.surface.z);
                        rays(m,buffer,e.stage,age,iris);
                    }
                }
                m.pop();
            }
            if(buffer!=null)out.draw(layer);
        }
    }

    private static void rays(MatrixStack m,VertexConsumer out,int stage,double age,boolean iris){
        double f=MathHelper.clamp(age/(stage==3?15.:duration(stage)),0,1);
        if(f>=1)return;
        float alpha=(float)(Math.sin(Math.PI*Math.min(1,(f+.06)*2))*.3+(1-f)*.70);
        int count=stage==1?4:stage==2?8:13;
        for(int i=0;i<count;i++){
            Vec3d dir=RAYS.directions[i*5%13];
            // Start the beams at the gold carving and open them away from its silhouette.
            Vec3d foot=Vec3d.ZERO;
            Vec3d side=dir.crossProduct(Math.abs(dir.y)>.82?new Vec3d(1,0,0):new Vec3d(0,1,0)).normalize();
            Vec3d up=dir.crossProduct(side);
            double len=(stage==1?.63:stage==2?1.18:2.1)*(.68+.32*(i%3)/2)*(.16+.84*Math.sqrt(f));
            double width=(stage==1?.029:stage==2?.048:.072)*(1-f*.67);
            Vec3d ring=foot.add(dir.multiply(len*.44)), tip=foot.add(dir.multiply(len));
            int rgb=i%3==0?0x98FFD0:0xFFE898;
            blade(m,out,side,width*1.72,alpha*.49f,foot,ring,tip,rgb,iris);
            blade(m,out,side,width*.42,alpha,foot,ring,tip,0xFFFAE3,iris);
            blade(m,out,up,width*.85,alpha*.80f,foot,ring,tip,0xFFF0AD,iris);
        }
    }
    private static void blade(MatrixStack m,VertexConsumer o,Vec3d side,double width,float a,Vec3d root,Vec3d ring,Vec3d tip,int rgb,boolean iris){
        Vec3d d=side.multiply(width);
        vertex(m,o,root,rgb,a,iris);vertex(m,o,ring.add(d),rgb,a*.92f,iris);vertex(m,o,tip,rgb,0,iris);vertex(m,o,ring.subtract(d),rgb,a*.92f,iris);
    }
    private static void vertex(MatrixStack m,VertexConsumer o,Vec3d p,int rgb,float opacity,boolean iris){
        var e=m.peek();
        o.vertex(e.getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z).color(rgb>>16&255,rgb>>8&255,rgb&255,(int)(255*opacity));
        if(iris)o.texture(.5f,.5f).overlay(OverlayTexture.DEFAULT_UV).light(LIGHT).normal(e.getNormalMatrix(),0,1,0);
        o.next();
    }
    private WardCrownBreak(){}
}
