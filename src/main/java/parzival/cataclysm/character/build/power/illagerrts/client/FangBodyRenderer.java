package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.FangBodyCurve;

/** Four flat faces per link, folded together at a shared rim when the jaw banks. */
final class FangBodyRenderer {
    // A fixed number of links keeps the markings and the collars attached to the same part of
    // the body as it stretches. Each link has a low square collar and a narrower stone shaft.
    private static final int LINKS = 7, PLANES = LINKS * 2 + 1;
    private static final double COLLAR_END = .32;
    private static final Vec3d X = new Vec3d(1,0,0), Y = new Vec3d(0,1,0);
    private static final Vec3d[] SPINE = new Vec3d[PLANES];
    private static final double[] DISTANCE = new double[PLANES];

    // These three arrays belong to the render thread and are never retained by an attack.
    private static final Vec3d[] SHAFT = new Vec3d[4], COLLAR = new Vec3d[4], PREVIOUS = new Vec3d[4];

    static void draw(MatrixStack.Entry entry, VertexConsumer out, Vec3d eye, Vec3d root, Vec3d normal,
                     Vec3d socket, Vec3d forward, Vec3d lateral, double phase, double thickness, int light) {
        if (thickness < .025 || root.squaredDistanceTo(socket) < .008) return;
        for (int i=0; i<PLANES; i++) {
            double u=(i/2+((i&1)==0?0:COLLAR_END))/LINKS;
            DISTANCE[i]=u;
            SPINE[i]=FangBodyCurve.center(root,normal,socket,forward,lateral,u,phase);
        }
        Vec3d side=lateral, previousTangent=normal;
        for(int i=0;i<PLANES;i++){
            boolean atJoint=(i&1)==0, end=i==PLANES-1;
            double u=DISTANCE[i];
            Vec3d center=SPINE[i].subtract(eye);
            Vec3d tangent=i==0?normal:end?forward:SPINE[i+1].subtract(SPINE[i-1]).normalize();
            if(tangent.lengthSquared()<.01)tangent=previousTangent;
            // Transport the rectangular frame without referring to world-up so a ceiling strike
            // keeps its four faces through the bend, including when its neck is almost vertical.
            side=side.subtract(tangent.multiply(side.dotProduct(tangent)));
            if(side.lengthSquared()<.0001)side=tangent.crossProduct(Math.abs(tangent.y)>.8?X:Y);
            side=side.normalize();
            Vec3d up=tangent.crossProduct(side).normalize();
            previousTangent=tangent;
            double half=(.54+.19*Math.sin(Math.PI*u)+.18*u)*thickness;
            corners(SHAFT,center,side,up,half,half*.89);
            // The very last section ends at a narrower socket inside the back of the vanilla jaw.
            double collar=half*(end?1:1.19);
            corners(COLLAR,center,side,up,collar,collar*.93);
            if(i==0){
                cap(entry,out,COLLAR,true,light);
            } else if(atJoint){
                faces(entry,out,PREVIOUS,SHAFT,13.2f,21.82f,light);
                if(!end)faces(entry,out,SHAFT,COLLAR,19.1f,20.8f,light);
            } else {
                faces(entry,out,PREVIOUS,COLLAR,10.15f,13.2f,light);
                faces(entry,out,COLLAR,SHAFT,19.1f,20.8f,light);
            }
            if(end)cap(entry,out,SHAFT,false,light);
            else System.arraycopy(atJoint?COLLAR:SHAFT,0,PREVIOUS,0,4);
        }
    }

    private static void corners(Vec3d[] r,Vec3d center,Vec3d side,Vec3d up,double w,double h){
        Vec3d a=side.multiply(w), b=up.multiply(h);
        r[0]=center.add(a).add(b);      r[1]=center.subtract(a).add(b);
        r[2]=center.subtract(a).subtract(b); r[3]=center.add(a).subtract(b);
    }

    private static void faces(MatrixStack.Entry e,VertexConsumer out,Vec3d[] back,Vec3d[] front,
                              float v0,float v1,int light){
        for(int j=0;j<4;j++){
            int k=(j+1)&3;
            // One of the four original opaque 10 x 12 evoker_fangs base panels per flank.
            quad(e,out,back[j],back[k],front[k],front[j],
                    (j*10+.12f)/64,(j*10+9.88f)/64,v0/32,v1/32,light);
        }
    }

    private static void cap(MatrixStack.Entry e,VertexConsumer out,Vec3d[] p,boolean back,int light){
        quad(e,out,p[0],p[back?3:1],p[2],p[back?1:3],.12f/64,9.88f/64,10.12f/32,21.88f/32,light);
    }

    private static void quad(MatrixStack.Entry e,VertexConsumer out,Vec3d a,Vec3d b,Vec3d c,Vec3d d,
                             float u0,float u1,float v0,float v1,int light){
        // A single face normal leaves a sharp crease on all four longitudinal edges.
        Vec3d n=c.subtract(a).crossProduct(d.subtract(b)).normalize();
        vertex(e,out,a,n,u0,v0,light); vertex(e,out,b,n,u1,v0,light);
        vertex(e,out,c,n,u1,v1,light); vertex(e,out,d,n,u0,v1,light);
    }

    private static void vertex(MatrixStack.Entry e,VertexConsumer out,Vec3d p,Vec3d n,float u,float v,int light) {
        out.vertex(e.getPositionMatrix(),(float)p.x,(float)p.y,(float)p.z).color(255,255,255,255)
                .texture(u,v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(e.getNormalMatrix(),(float)n.x,(float)n.y,(float)n.z).next();
    }
    private FangBodyRenderer() {}
}
