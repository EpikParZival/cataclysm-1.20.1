package parzival.cataclysm.character.build.power.illagerrts.client;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import static parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain.*;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

/** Local return paths. The endpoint is the captain's current interpolated chest, even while walking. */
final class StarfallRecall {
    private static final Vec3d UP=new Vec3d(0,1,0);
    static double smooth(double t){t=MathHelper.clamp(t,0,1);return t*t*(3-2*t);}
    private static Vec3d curve(Vec3d a,Vec3d b,Vec3d c,Vec3d d,double k){
        double t=MathHelper.clamp(k,0,1),v=1-t;
        return new Vec3d(v*v*v*a.x+3*v*v*t*b.x+3*v*t*t*c.x+t*t*t*d.x,
                v*v*v*a.y+3*v*v*t*b.y+3*v*t*t*c.y+t*t*t*d.y,
                v*v*v*a.z+3*v*v*t*b.z+3*v*t*t*c.z+t*t*t*d.z);
    }
    static void returnBow(Geometry g,Vec3d start,Vec3d chest,Vec3d aim,double t,boolean large,boolean detail){
        double s=smooth(t);
        Vec3d step=wardSide(aim),c1=start.subtract(aim.multiply(large?1.8:.61)).add(0,large?.85:.30,0);
        Vec3d c2=chest.add(step.multiply(large?2.45:.90)).add(0,large?2.1:.82,0);
        Vec3d grip=curve(start,c1,c2,chest,s);
        float a=(float)MathHelper.clamp((1-t)*5,0,1);
        Vec3d forward=aim.rotateY((float)(s*(large?1.55:1.04)));
        double size=(large?4.1:.94)*(1-s);
        if(size>.07&&g.visible(grip,size+1,88))
            StarfallArmory.bow(g,grip,forward,size,.08+.26*(1-s),a,large,detail);
        if(t>.02&&detail){
            Vec3d end=grip;
            for(int i=1;i<=5;i++){
                double back=Math.max(0,s-i*.065);
                Vec3d next=curve(start,c1,c2,chest,back);
                if(next.squaredDistanceTo(end)>.0001)g.glow(next,end,(large?.085:.045)*(1-i*.11),a*(1-i*.12F));
                end=next;
            }
        }
        if(t>.70 && t<1)StarfallArmory.flash(g,chest,.1+.30*Math.sin((t-.7)*Math.PI/.3),a*.8F);
    }
    static void settle(Geometry g,Vec3d chest,double t){
        if(t<0||t>=1)return;
        g.ring(chest,UP,.12+.5*smooth(t),.026,(float)((1-t)*.65));
    }
    static void currents(Geometry g,StarfallDomainSurface surface,Vec3d chest,double r,double dx,double dz,double t){
        if(r<.04||t>=1)return;
        float a=(float)(Math.min(1,t*9)*Math.min(1,(1-t)*5));
        for(int i=0;i<3;i++){
            double angle=i*Math.PI*2/3+t*1.35;
            Vec3d start=surface.rim(angle,r,.16,dx,dz),c1=start.add(-Math.sin(angle)*r*.20,.33,Math.cos(angle)*r*.20);
            Vec3d c2=chest.add(Math.cos(angle+.8)*1.3,1.3,Math.sin(angle+.8)*1.3);
            // Three short inward streaks give direction without filling or obscuring the retreating floor.
            double lead=Math.min(1,.12+t*.98);
            Vec3d end=curve(start,c1,c2,chest,lead);
            for(int j=1;j<=4;j++){
                Vec3d p=curve(start,c1,c2,chest,Math.max(0,lead-.058*j));
                if(end.squaredDistanceTo(p)>.0001)g.glow(p,end,.052*(1-j*.11),a*(1-j*.12F));
                end=p;
            }
        }
    }
    private StarfallRecall(){}
}
