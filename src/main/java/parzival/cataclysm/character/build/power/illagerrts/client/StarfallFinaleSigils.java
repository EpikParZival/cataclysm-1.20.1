package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

/** Flat grimoire seals. Their lettering and metalwork lie on the aperture plane, even when aimed down. */
final class StarfallFinaleSigils {
    private static final double TAU=2*Math.PI;
    private static final Vec3d X=new Vec3d(1,0,0), Z=new Vec3d(0,0,1), UP=new Vec3d(0,1,0);
    private static final String TEXT="let the last star fall   through the gates of heaven   ";
    private static final double[] COS=new double[65],SIN=new double[65];
    static{
        for(int i=0;i<64;i++){ COS[i]=Math.cos(TAU*i/64); SIN[i]=Math.sin(TAU*i/64); }
        COS[64]=1;
    }
    private static final class Face{
        Vec3d at,right,across,normal;
        double radius,size,sin,cos;
        StarfallDomainSurface ground;
        int slots,rgb,opacity,start;
    }
    private final Face[] faces=new Face[72];
    private int count;
    StarfallFinaleSigils(){for(int i=0;i<faces.length;i++)faces[i]=new Face();}
    void reset(){count=0;}
    void ground(StarfallDomainSurface surface,Vec3d center,double radius,double size,double phase,float alpha){
        add(center,X,Z,UP,radius,size,phase,0xBDDFFF,alpha,64,0,surface);
    }
    void seal(Geometry g,Vec3d at,Vec3d normal,double r,double phase,int rgb,float alpha,int slots){
        if(r<.1||alpha<.02F)return;
        Vec3d right=Math.abs(normal.y)>.96?X.subtract(normal.multiply(normal.x)).normalize():UP.crossProduct(normal).normalize();
        Vec3d across=normal.crossProduct(right).normalize();
        boolean large=slots>16;
        // A rotating astrolabe inside the rune band and four bright points on the outer rail.
        g.ring(at,normal,r,.012+r*.008,alpha);
        g.ring(at,normal,r*.71,.008+r*.005,alpha*.85F);
        g.ring(at,normal,r*.34,.006+r*.004,alpha*.66F);
        for(int i=0;i<4;i++){
            double a=phase+i*TAU/4,opposite=a+TAU/4;
            Vec3d p=point(at,right,across,a,r*.62),q=point(at,right,across,opposite,r*.62);
            g.filament(p,q,.009+r*.0029,alpha*.74F);
            Vec3d inside=point(at,right,across,a+TAU/8,r*.32);
            g.filament(p,inside,.009+r*.0022,alpha*.53F);
            g.filament(inside,q,.009+r*.0022,alpha*.53F);
            Vec3d out=point(at,right,across,a,r*1.12);
            g.filament(point(at,right,across,a-.055,r*.985),out,.015+r*.004,alpha*.96F);
            g.filament(out,point(at,right,across,a+.055,r*.985),.015+r*.004,alpha*.96F);
        }
        add(at,right,across,normal,r*.855,r*(large?.19:.22),-phase,rgb,alpha,slots,large?24:5,null);
    }
    private static Vec3d point(Vec3d at,Vec3d r,Vec3d u,double phase,double size){
        double x=size*Math.cos(phase),y=size*Math.sin(phase);
        return at.add(r.x*x+u.x*y,r.y*x+u.y*y,r.z*x+u.z*y);
    }
    private void add(Vec3d at,Vec3d right,Vec3d across,Vec3d normal,double r,double size,double phase,int rgb,float alpha,
                     int slots,int start,StarfallDomainSurface ground){
        if(count==faces.length)return;
        var f=faces[count++];f.at=at;f.right=right;f.across=across;f.normal=normal;
        f.radius=r;f.size=size;f.sin=Math.sin(phase);f.cos=Math.cos(phase);
        f.rgb=rgb;f.opacity=(int)(255*alpha);f.slots=slots;f.start=start;f.ground=ground;
    }
    void draw(VertexConsumerProvider.Immediate consumers,Matrix4f matrix,Vec3d eye){
        if(count==0)return;
        var vertices=consumers.getBuffer(StarfallInscriptions.LETTERS);
        for(int i=0;i<count;i++) drawFace(faces[i],vertices,matrix,eye);
        consumers.draw(StarfallInscriptions.LETTERS);
        // No face retains a previous world's terrain cache.
        for(int i=0;i<count;i++)faces[i].ground=null;
    }
    private static void drawFace(Face f,VertexConsumer out,Matrix4f m,Vec3d eye){
        Vec3d r=f.right,v=f.across,n=f.normal;
        for(int i=0;i<f.slots;i++){
            int glyph=TEXT.charAt((f.start+i)%TEXT.length());if(glyph==' ')continue;
            int k=i*64/f.slots;
            double co=COS[k]*f.cos-SIN[k]*f.sin,si=SIN[k]*f.cos+COS[k]*f.sin;
            double dx=r.x*co+v.x*si,dy=r.y*co+v.y*si,dz=r.z*co+v.z*si;
            double ux=(-r.x*si+v.x*co)*f.size*.49,uy=(-r.y*si+v.y*co)*f.size*.49,uz=(-r.z*si+v.z*co)*f.size*.49;
            double hx=dx*f.size*.5,hy=dy*f.size*.5,hz=dz*f.size*.5;
            double x=f.at.x+dx*f.radius,y=f.at.y+dy*f.radius,z=f.at.z+dz*f.radius;
            if(f.ground!=null)y=f.ground.height(x,z)+.13;
            x-=eye.x;y-=eye.y;z-=eye.z;
            float u0=((glyph&15)+.01F)/16,u1=((glyph&15)+.99F)/16,
                    v0=((glyph>>4)+.01F)/16,v1=((glyph>>4)+.99F)/16;
            if(x*n.x+y*n.y+z*n.z>0){float flip=u0;u0=u1;u1=flip;}
            vertex(out,m,x-ux+hx,y-uy+hy,z-uz+hz,u0,v0,n,f);
            vertex(out,m,x+ux+hx,y+uy+hy,z+uz+hz,u1,v0,n,f);
            vertex(out,m,x+ux-hx,y+uy-hy,z+uz-hz,u1,v1,n,f);
            vertex(out,m,x-ux-hx,y-uy-hy,z-uz-hz,u0,v1,n,f);
        }
    }
    private static void vertex(VertexConsumer out,Matrix4f m,double x,double y,double z,float u,float v,Vec3d n,Face f){
        out.vertex(m,(float)x,(float)y,(float)z).color(f.rgb>>16&255,f.rgb>>8&255,f.rgb&255,f.opacity)
                .texture(u,v).overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal((float)n.x,(float)n.y,(float)n.z).next();
    }
}
