package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.RavagerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer;
import parzival.cataclysm.character.build.power.illagerrts.raid.WarbeastEntity;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;

/** The ground spray and pressure shell share one local clock and one entity-status packet. */
public final class BeastTamerVisuals {
    private static final int SIDES=40, BANDS=12;
    private static final double[][] X=new double[BANDS+1][SIDES+1],Y=new double[BANDS+1][SIDES+1],Z=new double[BANDS+1][SIDES+1];
    static{
        for(int j=0;j<=BANDS;j++)for(int i=0;i<=SIDES;i++){
            double a=2*Math.PI*i/SIDES,b=Math.PI*j/BANDS-Math.PI/2;
            X[j][i]=Math.cos(a)*Math.cos(b);Y[j][i]=Math.sin(b);Z[j][i]=Math.sin(a)*Math.cos(b);
        }
    }
    private record Wave(ClientWorld world,Vec3d at,long born,int seed,double radius){}
    private static final ArrayList<Wave> waves=new ArrayList<>(4);
    private static final RenderLayer NORMAL=layer(false),IRIS=layer(true);
    private static RenderLayer layer(boolean iris){
        var phases=RenderLayer.MultiPhaseParameters.builder().program(iris?RenderPhase.EYES_PROGRAM:RenderPhase.LIGHTNING_PROGRAM)
                .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY).cull(RenderPhase.DISABLE_CULLING).writeMaskState(RenderPhase.COLOR_MASK);
        if(iris)phases.texture(new RenderPhase.Texture(new Identifier("minecraft","textures/misc/white.png"),false,false)).lightmap(RenderPhase.ENABLE_LIGHTMAP);
        return RenderLayer.of("cataclysm_sonic_pressure"+(iris?"_iris":""),iris?VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL:VertexFormats.POSITION_COLOR,
                VertexFormat.DrawMode.QUADS,65536,false,false,phases.build(false));
    }
    private BeastTamerVisuals(){}
    public static void init(){
        RoarGlass.register();
        EntityRendererRegistry.register(BeastTamer.WARBEAST,ctx->new RavagerEntityRenderer(ctx){
            @Override public void scale(RavagerEntity ravager,MatrixStack matrices,float delta){
                super.scale(ravager,matrices,delta);
                matrices.scale(BeastTamer.SCALE,BeastTamer.SCALE,BeastTamer.SCALE);
            }
        });
        BeastTamer.clientRoar=beast->startBellow(beast,WarbeastEntity.ROAR_RADIUS);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{waves.clear();RoarSmoke.puffs.clear();RoarGlass.clear();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            RoarSmoke.tick(client.world);
            if(waves.isEmpty())return;
            for(var it=waves.iterator();it.hasNext();){
                var w=it.next();if(w.world!=client.world||w.world.getTime()-w.born>WarbeastEntity.ROAR_TICKS){it.remove();continue;}
                RoarSmoke.emit(w.world,w.at,w.seed,w.radius,(int)(w.world.getTime()-w.born),client.options.getParticles().getValue());
            }
        });
        WorldRenderEvents.LAST.register(BeastTamerVisuals::render);
    }
    static void startBellow(RavagerEntity beast,double radius){
        if(!(beast.getWorld() instanceof ClientWorld world))return;
        if(waves.size()>=6)waves.remove(0);
        Vec3d at=beast.getBoundingBox().getCenter();
        waves.add(new Wave(world,at,world.getTime(),beast.getId()*31+beast.age,radius));
        CataclysmScreenShakeClient.addShake(at,1.3F,(float)radius+9,12);
        BeastMoments.roar(beast,radius);// Sorcery's strokes over the shell and the dust (2026-12-08)
    }
    private static void render(WorldRenderContext ctx){
        if((waves.isEmpty()&&RoarSmoke.puffs.isEmpty())||IrisCompat.renderingShadowPass())return;
        var eye=ctx.camera().getPos();
        boolean visible=false;
        for(var w:waves)if(w.world==ctx.world()&&eye.squaredDistanceTo(w.at)<=80*80
                &&(ctx.frustum()==null||ctx.frustum().isVisible(Box.of(w.at,2*w.radius+2,2*w.radius+2,2*w.radius+2)))){visible=true;break;}
        if(!visible&&RoarSmoke.puffs.isEmpty())return;
        LateWorldDraw.prepareDepth();
        RoarSmoke.render(ctx);
        if(!visible)return;
        var client=MinecraftClient.getInstance();boolean iris=IrisCompat.shaderPackInUse();
        int previous=com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0);
        boolean glass=!iris&&client.options.getParticles().getValue()!=ParticlesMode.MINIMAL&&RoarGlass.capture();
        var layer=glass?RoarGlass.LAYER:iris?IRIS:NORMAL;
        try{
            var imm=LateWorldDraw.consumers();var out=imm.getBuffer(layer);
            var matrix=ctx.matrixStack().peek().getPositionMatrix();
            var cheap=new IllusionerCaptainVisuals.Geometry(out,matrix,eye,iris,ctx.frustum());
            var right=new org.joml.Vector3f(1,0,0).rotate(ctx.camera().getRotation());
            var up=new org.joml.Vector3f(0,1,0).rotate(ctx.camera().getRotation());
            double sun=ctx.world().getSkyAngleRadians(ctx.tickDelta()),sunx=-Math.sin(sun),suny=Math.cos(sun);
            for(var w:waves){
                if(w.world!=ctx.world()||!cheap.visible(w.at,w.radius+1,80))continue;
                double t=MathHelper.clamp((ctx.world().getTime()-w.born+ctx.tickDelta())/WarbeastEntity.ROAR_TICKS,0,1);
                double radius=.6+(w.radius-.6)*t, fade=Math.min(1,t*5)*Math.min(1,(1-t)*4);
                boolean inside=w.at.squaredDistanceTo(eye)<radius*radius;
                if(inside)fade*=.48;
                if(fade<=.01)continue;
                for(int j=0;j<BANDS;j++)for(int i=0;i<SIDES;i++){
                    double nx=(X[j][i]+X[j+1][i+1])*.5,ny=(Y[j][i]+Y[j+1][i+1])*.5,nz=(Z[j][i]+Z[j+1][i+1])*.5;
                    if(!inside && nx*(eye.x-w.at.x)+ny*(eye.y-w.at.y)+nz*(eye.z-w.at.z)<radius*.93)continue;
                    int flat=0,flatAlpha=0;
                    if(!glass){
                        // In flat facets (2026-12-08: "Yes, it should be pixelated"): each one colour, its middle's.
                        double l=Math.sqrt(nx*nx+ny*ny+nz*nz),cx=nx/l,cy=ny/l,cz=nz/l;
                        double vx=eye.x-(w.at.x+cx*radius),vy=eye.y-(w.at.y+cy*radius),vz=eye.z-(w.at.z+cz*radius);
                        double inv=1/Math.max(.0001,Math.sqrt(vx*vx+vy*vy+vz*vz));vx*=inv;vy*=inv;vz*=inv;
                        double nv=cx*vx+cy*vy+cz*vz,edge=1-Math.min(1,Math.abs(nv)),rx=2*nv*cx-vx,ry=2*nv*cy-vy;
                        double horizon=MathHelper.clamp(1-Math.abs(ry)*4,0,1);
                        double bright=Math.min(1,Math.pow(Math.max(0,rx*sunx+ry*suny),15)*.8+.54*horizon*horizon);
                        double sky=MathHelper.clamp(.5+.70*ry,0,1);
                        flat=((int)(128+66*sky+55*bright)<<16)|((int)(135+72*sky+45*bright)<<8)|(int)(145+76*sky+32*bright);
                        flatAlpha=(int)(fade*(4+52*edge*edge+56*bright));
                    }
                    for(int corner=0;corner<4;corner++){
                        int jj=j+(corner>=2?1:0),ii=i+(corner==1||corner==2?1:0);
                        nx=X[jj][ii];ny=Y[jj][ii];nz=Z[jj][ii];
                        double x=w.at.x+nx*radius,y=w.at.y+ny*radius,z=w.at.z+nz*radius;
                        if(!glass){cheap.vertex(x,y,z,flat,flatAlpha);continue;}
                        double vx=eye.x-x,vy=eye.y-y,vz=eye.z-z,inv=1/Math.max(.0001,Math.sqrt(vx*vx+vy*vy+vz*vz));
                        vx*=inv;vy*=inv;vz*=inv;
                        double nv=nx*vx+ny*vy+nz*vz,edge=1-Math.min(1,Math.abs(nv));
                        double rx=2*nv*nx-vx,ry=2*nv*ny-vy;
                        double bright=Math.pow(Math.max(0,rx*sunx+ry*suny),15)*.8;
                        double horizon=MathHelper.clamp(1-Math.abs(ry)*4,0,1);
                        bright=Math.min(1,bright+.54*horizon*horizon);
                        double sky=MathHelper.clamp(.5+.70*ry,0,1);
                        double sx=nx*right.x+ny*right.y+nz*right.z,sy=nx*up.x+ny*up.y+nz*up.z;
                        out.vertex(matrix,(float)(x-eye.x),(float)(y-eye.y),(float)(z-eye.z))
                                .color((int)(edge*255),(int)(bright*255),(int)(sky*255),(int)(fade*255))
                                .texture((float)sx,(float)sy).next();
                    }
                }
            }
            imm.draw(layer);
        }finally{com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,previous);}
    }
}
