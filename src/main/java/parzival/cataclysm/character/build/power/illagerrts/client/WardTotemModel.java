package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;

/** An extrusion of the vanilla Totem of Undying sprite, exactly one of its sixteen design pixels thick. */
final class WardTotemModel {
    static final Identifier TEXTURE=new Identifier("minecraft","textures/item/totem_of_undying.png");
    static final Identifier WHITE=new Identifier("minecraft","textures/misc/white.png");
    static final RenderLayer BODY=RenderLayer.getEntityCutout(TEXTURE), PIECES=RenderLayer.getEntityTranslucent(TEXTURE),
        CRACK=RenderLayer.getEntityCutout(WHITE), CRACK_PIECES=RenderLayer.getEntityTranslucent(WHITE);
    private static final ItemStack TOTEM=new ItemStack(Items.TOTEM_OF_UNDYING);
    private static final float PIXEL=1.10F/16F, FRONT=-.5F, BACK=.5F;
    private static final int LIGHT=LightmapTextureManager.MAX_LIGHT_COORDINATE;
    private record Face(float[] pos,float[] uv,int nx,int ny,int nz,boolean cut){}
    private record Crack(float[] pos,int nz,int stage,int color){}
    private record Slit(int stage,int piece,Vec3d center,Vec3d tangent,double length){}
    private static final List<Slit> slits=new ArrayList<>(7);
    private static final class Piece {
        final List<Face> faces=new ArrayList<>();
        final List<Crack> cracks=new ArrayList<>();
    }
    private static final float[] UV={0,0,0,0,0,0,0,0};
    private static SpriteContents current;
    private static Piece[] pieces;
    // The seams follow a crooked route between actual texels. The wing tips and base separate on release.
    private static final int[] SPLIT={8,8,7,8,8,9,8,7,8,7,7,8,9,8,8,8};
    private static int part(int x,int y){
        int row=MathHelper.clamp(y,0,15);
        if(y>=8&&y<=11 && x<4+(y==11?1:0))return 2;
        if(y>=8&&y<=11 && x>=12-(y==11?1:0))return 3;
        return (y<8?0:4)+(x<SPLIT[row]?0:1);
    }
    private static void ensureMesh(){
        SpriteContents sprite=MinecraftClient.getInstance().getItemRenderer().getModel(TOTEM,null,null,0).getParticleSprite().getContents();
        if(sprite==current&&pieces!=null)return;
        current=sprite;slits.clear();pieces=new Piece[6];for(int i=0;i<6;i++)pieces[i]=new Piece();
        int width=sprite.getWidth(),height=sprite.getHeight();
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            if(!solid(sprite,x,y))continue;
            int group=part((int)(16*(x+.5)/width),(int)(16*(y+.5)/height));
            float u0=x/(float)width,u1=(x+1)/(float)width,v0=y/(float)height,v1=(y+1)/(float)height;
            float left=8-16*u0,right=8-16*u1,top=8.5f-16*v0,bottom=8.5f-16*v1;
            var p=pieces[group];
            p.faces.add(new Face(new float[]{left,top,FRONT,left,bottom,FRONT,right,bottom,FRONT,right,top,FRONT},
                new float[]{u0,v0,u0,v1,u1,v1,u1,v0},0,0,-1,false));
            p.faces.add(new Face(new float[]{left,top,BACK,right,top,BACK,right,bottom,BACK,left,bottom,BACK},
                new float[]{u0,v0,u1,v0,u1,v1,u0,v1},0,0,1,false));
            side(sprite,x,y,-1,0,group,left,top,left,bottom,1,0,(u0+u1)/2,(v0+v1)/2);
            side(sprite,x,y,0,1,group,left,bottom,right,bottom,0,-1,(u0+u1)/2,(v0+v1)/2);
            side(sprite,x,y,1,0,group,right,bottom,right,top,-1,0,(u0+u1)/2,(v0+v1)/2);
            side(sprite,x,y,0,-1,group,right,top,left,top,0,1,(u0+u1)/2,(v0+v1)/2);
        }
        // Rasterize the fine veins to the sprite alpha and assign each strip to the texel's breaking piece.
        vein(1,6.6,1.3, 6.18,2.4, 7.07,3.22, 6.48,4.0, 7.52,5.0, 7.22,6.15, 8.16,7.23);
        vein(1,7.07,3.22, 5.85,3.53, 5.15,4.52, 4.25,4.3);
        vein(1,7.22,6.15, 8.8,5.87, 9.18,5.13);
        vein(2,8.16,7.23, 8.9,8.17, 7.97,9.20, 8.36,10.05, 7.57,11.02, 8.18,11.92, 7.71,12.76, 8.4,13.54, 7.9,15.85);
        vein(2,8.9,8.17, 10.1,7.64, 10.87,8.35, 12.02,8.05, 12.57,9.12, 14.72,9.52);
        vein(2,7.97,9.20, 6.28,8.94, 5.73,9.74, 4.31,9.30, 3.74,10.02, 2.06,9.72);
        vein(2,8.18,11.92, 9.04,12.07, 9.57,12.92, 10.67,13.04);
    }
    private static boolean solid(SpriteContents s,int x,int y){return x>=0&&y>=0&&x<s.getWidth()&&y<s.getHeight()&&!s.isPixelTransparent(0,x,y);}
    private static void side(SpriteContents s,int x,int y,int dx,int dy,int group,float x0,float y0,float x1,float y1,int nx,int ny,float u,float v){
        int ax=x+dx,ay=y+dy;boolean internal=solid(s,ax,ay);
        if(internal&&group==part((int)(16*(ax+.5)/s.getWidth()),(int)(16*(ay+.5)/s.getHeight())))return;
        pieces[group].faces.add(new Face(new float[]{x0,y0,FRONT,x0,y0,BACK,x1,y1,BACK,x1,y1,FRONT},
            new float[]{u,v,u,v,u,v,u,v},nx,ny,0,internal));
    }

    private static void vein(int stage,double... path){
        Slit best=null;double score=Double.NEGATIVE_INFINITY;
        for(int j=2;j<path.length;j+=2){
            double ax=path[j-2],ay=path[j-1],dx=path[j]-ax,dy=path[j+1]-ay,len=Math.hypot(dx,dy);
            int steps=(int)Math.ceil(len*8); // Only used to clip lines once, on mesh bake.
            int first=0,previous=-2;
            for(int i=0;i<=steps;i++){
                double f=(i+.5)/steps,px=ax+dx*f,py=ay+dy*f;
                int group=i==steps||!solid(current,(int)Math.floor(px*current.getWidth()/16),(int)Math.floor(py*current.getHeight()/16))?-1:part((int)px,(int)py);
                if(group==previous)continue;
                if(previous>=0){
                    double x=8-ax,y=8.5-ay,fa=first/(double)steps,fb=i/(double)steps;
                    // Pick a real, uninterrupted stretch of each visible vein for its light fan.
                    double span=len*(fb-fa);
                    double quality=Math.min(1.3,span)-.1*Math.abs(j-path.length*.57);
                    if(quality>score){
                        double mid=(fa+fb)*.5;
                        best=new Slit(stage,previous,new Vec3d(x-dx*mid,y-dy*mid,0),
                            new Vec3d(-dx/len,-dy/len,0),span);
                        score=quality;
                    }
                    for(int z:new int[]{-1,1}){
                        stripe(previous,stage,z,x-dx*fa,y-dy*fa,x-dx*fb,y-dy*fb,dy/len,-dx/len,.11F,0x51331B,.004F);
                        stripe(previous,stage,z,x-dx*fa,y-dy*fa,x-dx*fb,y-dy*fb,dy/len,-dx/len,.049F,0xFFF4A2,.010F);
                    }
                }
                previous=group;first=i;
            }
        }
        if(best!=null)slits.add(best);
    }
    private static void stripe(int group,int stage,int nz,double ax,double ay,double bx,double by,double sx,double sy,float width,int rgb,float offset){
        float z=nz*(BACK+offset),x=(float)(sx*width),y=(float)(sy*width);
        float[] f={(float)ax+x,(float)ay+y,z,(float)ax-x,(float)ay-y,z,(float)bx-x,(float)by-y,z,(float)bx+x,(float)by+y,z};
        // The vertex order follows the original sprite on both faces.
        if(nz<0)for(int k=0;k<3;k++){float q=f[k+3];f[k+3]=f[k+9];f[k+9]=q;}
        pieces[group].cracks.add(new Crack(f,nz,stage,rgb));
    }
    private static float yaw(double t){return (float)((t%3600)*.70+24);}
    static void turn(MatrixStack m,double t){m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw(t)));}
    /** A compact targeting box is easier to hit edge-on. Map that contact back to the real textured surface. */
    static Vec3d surfaceContact(Vec3d center,Vec3d hit,long now) {
        ensureMesh();
        double angle=Math.toRadians(yaw(now)),cos=Math.cos(angle),sin=Math.sin(angle);
        Vec3d v=hit.subtract(center);
        double x=(v.x*cos-v.z*sin)/PIXEL,y=v.y/PIXEL,z=v.x*sin+v.z*cos;
        double best=Double.POSITIVE_INFINITY,bx=0,by=0;
        int w=current.getWidth(),h=current.getHeight();
        for(int row=0;row<h;row++)for(int col=0;col<w;col++){
            if(!solid(current,col,row))continue;
            double unitX=16./w,unitY=16./h,px=8-col*unitX,py=8.5-row*unitY;
            double cx=MathHelper.clamp(x,px-unitX*.96,px-unitX*.04),cy=MathHelper.clamp(y,py-unitY*.96,py-unitY*.04);
            double distance=(cx-x)*(cx-x)+(cy-y)*(cy-y);
            if(distance<best){best=distance;bx=cx;by=cy;}
        }
        // A tiny bias avoids coplanar depth fighting without introducing a visible gap at the base.
        return new Vec3d(bx*PIXEL,by*PIXEL,(z>1E-5?.516:-.516)*PIXEL);
    }
    static void draw(MatrixStack m,VertexConsumer out,int stage,int light,double age,float opacity,boolean cracks){
        ensureMesh();
        if(cracks&&stage==0)return;
        m.push();m.scale(PIXEL,PIXEL,PIXEL);
        for(int i=0;i<pieces.length;i++){
            m.push();
            movePiece(m,i,age);
            if(cracks){
                for(var cut:pieces[i].cracks)if(stage>=cut.stage)
                    quad(out,m,0,0,cut.nz,cut.color,LIGHT,opacity,cut.pos,UV);
            }else{
                for(var face:pieces[i].faces)if(!face.cut||age>=0)
                    quad(out,m,face.nx,face.ny,face.nz,0xFFFFFF,light,opacity,face.pos,face.uv);
            }
            m.pop();
        }
        m.pop();
    }
    private static void movePiece(MatrixStack m,int i,double age){
    if(age>=0){
        int side=i%2==0?-1:1;
        float fly=(float)MathHelper.clamp(age/25,0,1.25);
        double pivot=i<2?3.5:i<4?-.5:-4;
        m.translate(side*(i==2||i==3?11:6)*fly,(i<2?8:i<4?5:3)*fly-22*fly*fly,side*(i<2?3:-2)*fly);
        m.translate(0,pivot,0);m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side*(i<4?80:46)*fly));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((i<2?-60:75)*fly));m.translate(0,-pivot,0);
    }
    }

    /** The gold fan, crossing jade veil and smaller white core use the exact shield crack rendering. */
    static void crackLight(MatrixStack m,VertexConsumer out,int stage,double time,double breakAge,
                           boolean iris,boolean reduced,boolean distant){
        if(stage<=0 || breakAge>=9)return;
        ensureMesh();
        double life=breakAge<0?1:Math.max(0,1-breakAge/9);
        m.push();m.scale(PIXEL,PIXEL,PIXEL);
        for(int i=0;i<slits.size();i++){
            var slit=slits.get(i);
            if(stage<slit.stage || distant&&(i&1)!=0)continue;
            double az=i*2.39996323+.80;
            // The broadening fan tilts across the plate, exposing its route from the narrow cut even head-on.
            double amplitude=reduced?1:.96+.04*Math.sin(time*.077+i*1.83);
            double intensity=life*(reduced?.39:.93);
            double length=(stage==1?6.6:12.5)*(.82+.18*Math.cos(az))*amplitude;
            double spread=(stage==1?.76:1.55)*amplitude;
            m.push();movePiece(m,slit.piece,breakAge);
            var g=new IllusionerCaptainVisuals.Geometry(out,m.peek().getPositionMatrix(),Vec3d.ZERO,iris,null);
            for(int sign:new int[]{-1,1}){
                var root=slit.center.add(0,0,(BACK+.017)*sign);
                Vec3d axis=new Vec3d(Math.cos(az)*.82,Math.sin(az)*.82,.73*sign).normalize();
                var across=axis.crossProduct(slit.tangent).normalize();
                WardGlass.crackLight(g,root,axis,slit.tangent,across,length,
                    Math.min(.38,slit.length*.37),.026,spread,stage==1?.5:.92,intensity);
            }
            m.pop();
        }
        m.pop();
    }
    private static void quad(VertexConsumer out,MatrixStack m,int nx,int ny,int nz,int rgb,int light,float alpha,float[] p,float[] uv){
        var e=m.peek();int a=(int)(255*alpha),r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        for(int i=0;i<4;i++)out.vertex(e.getPositionMatrix(),p[3*i],p[3*i+1],p[3*i+2]).color(r,g,b,a)
            .texture(uv[2*i],uv[2*i+1]).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e.getNormalMatrix(),nx,ny,nz).next();
    }
    private WardTotemModel(){}
}
