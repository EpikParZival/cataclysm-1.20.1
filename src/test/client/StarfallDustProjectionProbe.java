import java.util.Random;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.client.CaptainBlastDust;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallBeamRelease;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.*;

/** Client-classpath regression probe. Run with check_starfall_dust.py. No renderer or GL context required. */
public final class StarfallDustProjectionProbe {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static double visible(Vec3d origin,Vec3d eye,Vec3d point,double bound,double age){
        return CaptainBlastDust.starfallVisibility(origin,eye,point,bound,age);
    }
    private static Vec3d around(Vec3d o,double angle,double radius,double height){
        return o.add(radius*Math.cos(angle),height,radius*Math.sin(angle));
    }
    // Independent geometric witness: sample actual rays through a camera-facing card. If an
    // opaque part of the laser lies behind even one point of the card, that card could obscure it.
    private static boolean coversBeam(Vec3d o,Vec3d eye,Vec3d point,double bound,double elapsed){
        Vec3d centerRay=point.subtract(eye).normalize();
        Vec3d right=centerRay.crossProduct(new Vec3d(0,1,0)).normalize();
        Vec3d up=right.crossProduct(centerRay).normalize();
        double beamRadius=FINISH_RADIUS*StarfallBeamRelease.radiusScale(IMPACT+elapsed);
        for(int k=-1;k<12;k++){
            double angle=2*Math.PI*k/12;
            Vec3d spot=k<0?point:point.add(right.multiply(bound*.86*Math.cos(angle))).add(up.multiply(bound*.86*Math.sin(angle)));
            Vec3d ray=spot.subtract(eye).normalize();
            for(int t=1;t<=200;t+=2){
                double y=spot.y+t*ray.y-o.y;
                if(y<=.2 || y>=SKY_HEIGHT || Math.hypot(spot.x+t*ray.x-o.x,spot.z+t*ray.z-o.z)>=beamRadius-.30)continue;
                for(int part=0;part<3;part++){
                    double a=.14+(SKY_HEIGHT-.14)*StarfallBeamRelease.partLow(IMPACT+elapsed,part);
                    double b=.14+(SKY_HEIGHT-.14)*StarfallBeamRelease.partHigh(IMPACT+elapsed,part);
                    if(StarfallBeamRelease.partBrightness(IMPACT+elapsed,part)>.001 && y>a+.15 && y<b-.15)return true;
                }
            }
        }
        return false;
    }
    public static void main(String[] args){
        var rng=new Random(184654921L);var origin=new Vec3d(3481.35,98.50,-8307.75);
        int emission=0,proven=0,edgeOnly=0,free=0;
        for(int age=0;age<=100;age++)for(int seed=0;seed<=64;seed++){
            double r=CaptainBlastDust.starfallEmissionRadius(age/100.,seed/64.);
            check(r>=FINISH_RADIUS*1.08+3.99 && r<FINISH_RADIUS*1.60,
                    "Actual emission left the exterior dust ring at phase "+age+", sample "+seed+": "+r);
            emission++;
        }
        // Measure the displacement of already-born plumes, rather than fresh spawn radii.
        for(int grit=0;grit<=64;grit++){
            double seed=grit/64.,prev=0;
            check(CaptainBlastDust.starfallPuffTravel(4,seed)>=8.4,"Weak radial burst at four ticks");
            check(CaptainBlastDust.starfallPuffTravel(10,seed)>=16.6,"Weak radial burst at ten ticks");
            for(int t=1;t<=50;t++){
                double next=CaptainBlastDust.starfallPuffTravel(t,seed);
                check(next>prev,"A previously emitted plume reversed or stopped at tick "+t);
                if(t>=35)check(next-prev<.40,"Smoke did not settle into a slow tail");
                prev=next;
            }
        }
        for(int i=0;i<3600;i++){
            double theta=rng.nextDouble()*2*Math.PI, elapsed=new double[]{0,6,12,30,46,65,78,105,116,126,139}[i%11];
            var eye=around(origin,theta,46+rng.nextDouble()*73,rng.nextDouble()*46+.8);
            var point=around(origin,theta+(rng.nextDouble()-.5)*Math.PI*2,
                    32+rng.nextDouble()*15,.4+rng.nextDouble()*12);
            double bound=.25+rng.nextDouble()*4.25;
            double v=visible(origin,eye,point,bound,elapsed);
            check(Double.isFinite(v)&&v>=0&&v<=1,"Invalid opacity "+v);
            if(coversBeam(origin,eye,point,bound,elapsed)){
                proven++;
                if(!coversBeam(origin,eye,point,0,elapsed))edgeOnly++;
                check(v<1e-8,"A foreground card intersects a live laser segment: visibility="+v+" age="+elapsed+" eye="+eye+" point="+point+" bound="+bound);
            }else if(v>.95)free++;
        }
        check(proven>180 && edgeOnly>35 && free>400,"Insufficient independent coverage: "+proven+" hits, "+edgeOnly+" edge-only, "+free+" clear");
        var inside=origin.add(0,4,0);var side=origin.add(39,3,0);
        check(visible(origin,inside,side,2,4)>.99,"A camera inside the shaft must still see surrounding exterior dust");
        check(visible(origin,inside,origin.add(31,2,0),2.5,4)==0,"No card edge may physically enter the footprint, even with an inside camera");
        check(visible(origin,origin.add(78,2,0),side,2,4)==0,"Low cameras must not see a foreground dust card across the live core");
        check(visible(origin,origin.add(78,2,0),side,2,DEATH-IMPACT+1)>.99,"The expired beam must no longer mask genuinely exterior dust");
        // A fired, thin section still masks real dust. Its local dark frames release the mask.
        int[] firstDark={105,116,126};
        for(int part=0;part<3;part++){
            int t=firstDark[part];double age=IMPACT+t;
            double y=.14+(SKY_HEIGHT-.14)*.5*(StarfallBeamRelease.partLow(age,part)+StarfallBeamRelease.partHigh(age,part));
            Vec3d eye=origin.add(78,y,0),point=origin.add(39,y,0);
            check(visible(origin,eye,point,.10,t-2)==0,"A lit segment failed to mask a foreground cloud");
            check(visible(origin,eye,point,.10,t)>.99,"A dark segment still masked a foreground cloud");
        }
        System.out.printf("PASS: existing plumes move %.2f–%.2f blocks at four ticks and %.2f–%.2f at ten; all three dark segments release their optical masks.%n",
                CaptainBlastDust.starfallPuffTravel(4,0),CaptainBlastDust.starfallPuffTravel(4,1),
                CaptainBlastDust.starfallPuffTravel(10,0),CaptainBlastDust.starfallPuffTravel(10,1));
        System.out.printf("PASS: %d emission samples, %d proven foreground intersections (%d card-edge only), %d unmasked controls.%n",emission,proven,edgeOnly,free);
    }
}
