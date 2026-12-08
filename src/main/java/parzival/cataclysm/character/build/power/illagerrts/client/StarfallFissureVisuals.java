package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.Frustum;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures.Path;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallFissures.Vent;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;

/** Warning and light share one immutable server polyline, its terrain heights and its breaks. */
final class StarfallFissureVisuals {
    static final Trace[] EMPTY = {};
    private static final double BIAS = 0.020, RADIUS = StarfallFissures.VENT_RADIUS;
    private static final int CLOSING = 6;
    private StarfallFissureVisuals() {}

    static Trace[] prepare(List<Path> paths) {
        int count = 0;
        for (Path path : paths) if (!path.vents().isEmpty()) count++;
        if (count == 0) return EMPTY;
        Trace[] traces = new Trace[count];
        int i = 0;
        for (Path path : paths) if (!path.vents().isEmpty()) traces[i++] = new Trace(path);
        return traces;
    }

    static final class Trace {
        private final Path path;
        private final Box bounds;
        private final Segment[] segments;
        private final Cap[] caps;
        Trace(Path path) {
            this.path = path;
            List<Vent> vents = path.vents();
            Vec3d first = vents.get(0).foot();
            double minX = first.x, maxX = minX, minY = first.y, maxY = minY, minZ = first.z, maxZ = minZ;
            List<Segment> line = new ArrayList<>();
            List<Cap> ends = new ArrayList<>();
            double u = 0;
            for (int i = 0; i < vents.size(); i++) {
                Vent v = vents.get(i);
                Vec3d foot = v.foot();
                minX = Math.min(minX, foot.x); maxX = Math.max(maxX, foot.x);
                minY = Math.min(minY, foot.y); maxY = Math.max(maxY, foot.y + v.height());
                minZ = Math.min(minZ, foot.z); maxZ = Math.max(maxZ, foot.z);
                boolean before = i>0 && path.connects(i-1), after = i+1<vents.size() && path.connects(i);
                if (after) {
                    Vent next=vents.get(i+1);
                    Segment segment=new Segment(v,next,u,!before,i+2>=vents.size() || !path.connects(i+1));
                    line.add(segment);
                    u+=segment.length;
                }
                if (before && !after) ends.add(new Cap(v,vents.get(i-1).foot(),false));
                if (!before && after) ends.add(new Cap(v,vents.get(i+1).foot(),false));
                if (!before && !after) ends.add(new Cap(v,foot,true));
            }
            segments=line.toArray(Segment[]::new);
            caps=ends.toArray(Cap[]::new);
            bounds = new Box(minX-RADIUS, minY, minZ-RADIUS, maxX+RADIUS, maxY+0.06, maxZ+RADIUS);
        }
        /** The server's path this traces, for {@link StarfallMoments}. */
        Path path() { return path; }
        double distance2(Vec3d eye) {
            double x = eye.x - MathHelper.clamp(eye.x, bounds.minX, bounds.maxX);
            double y = eye.y - MathHelper.clamp(eye.y, bounds.minY, bounds.maxY);
            double z = eye.z - MathHelper.clamp(eye.z, bounds.minZ, bounds.maxZ);
            return x*x + y*y + z*z;
        }
    }

    /** The dark bed and luminous details must draw exactly the same chosen paths, even at the effect cap. */
    static final class Frame {
        private final Trace[] traces = new Trace[6];
        private final double[] ages = new double[6], distances = new double[6];
        private int size;
        void reset() {
            for (int i=0; i<size; i++) traces[i]=null;
            size=0;
        }
        boolean empty() { return size==0; }
        void offer(Trace[] incoming, double age, Vec3d eye, Frustum frustum) {
            for (Trace t : incoming) {
                if (age < t.path.warning() || age >= t.path.ends() + CLOSING) continue;
                double d2 = t.distance2(eye);
                if (d2 > 80*80 || frustum != null && !frustum.isVisible(t.bounds)) continue;
                int index=size;
                while (index>0 && d2 < distances[index-1]) index--;
                if (index >= traces.length) continue;
                int end=Math.min(size,traces.length-1);
                for (int i=end; i>index; i--) {
                    traces[i]=traces[i-1]; ages[i]=ages[i-1]; distances[i]=distances[i-1];
                }
                traces[index]=t; ages[index]=age; distances[index]=d2; size=Math.min(traces.length,size+1);
            }
        }
        void draw(Geometry g, boolean dark) {
            for (int i=0; i<size; i++) drawTrace(g,traces[i],ages[i],dark,i<3 && distances[i]<36*36);
        }
    }

    /** Segment normals, distances and the phases along the energy threads never change during a cast. */
    private static final class Segment {
        final Vent from, to;
        final Vec3d a, b;
        final double nx,nz,length,u0,u1,sinA,cosA,sinB,cosB,jagA,jagB,lipA,lipB;
        final boolean filament,capA,capB;
        final double slant;
        Segment(Vent from,Vent to,double u,boolean capA,boolean capB) {
            this.capA=capA; this.capB=capB;
            this.from=from;this.to=to;a=from.foot();b=to.foot();
            double dx=b.x-a.x,dz=b.z-a.z;
            length=Math.hypot(dx,dz);double inv=1/Math.max(1e-6,length);
            nx=-dz*inv;nz=dx*inv;u0=u;u1=u+length;
            sinA=Math.sin(u0*0.49);cosA=Math.cos(u0*0.49);
            sinB=Math.sin(u1*0.49);cosB=Math.cos(u1*0.49);
            jagA=capA?0:noise(a); jagB=capB?0:noise(b);
            lipA=capA?1:0.73+0.15*Math.abs(jagA); lipB=capB?1:0.73+0.15*Math.abs(jagB);
            filament=((int)Math.floor(u0/length))%3!=1;
            slant=jagA<0?-1:1;
        }
        // Spatial noise is evaluated once per cast. Adjacent spans share the value at their joint.
        private static double noise(Vec3d v) {
            long x=Math.round(v.x*256),z=Math.round(v.z*256);
            long h=(x*0x9E3779B97F4A7C15L)^(z*0xC2B2AE3D27D4EB4FL); h^=h>>>29;
            h*=0x165667B19E3779F9L; h^=h>>>32;
            return (h & 1023)/511.5-1;
        }
    }

    /** Round off each exposed span at its own endpoint, never across an unexposed interval. */
    private static final class Cap {
        final Vent vent;
        final int sides;
        final double[] dx,dz,ax,az;
        Cap(Vent vent,Vec3d inside,boolean island) {
            this.vent=vent;sides=island?16:8;
            dx=new double[sides+1];dz=new double[sides+1];
            ax=new double[sides+1];az=new double[sides+1];
            Vec3d f=vent.foot();
            double tangent=island?0:Math.atan2(f.z-inside.z,f.x-inside.x);
            double ux=Math.cos(tangent),uz=Math.sin(tangent);
            for (int i=0;i<=sides;i++) {
                double angle=(island?0:tangent-Math.PI/2)+i*Math.PI/8;
                dx[i]=Math.cos(angle);dz[i]=Math.sin(angle);
                double along=dx[i]*ux+dz[i]*uz;
                ax[i]=island?dx[i]:ux*along;az[i]=island?dz[i]:uz*along;
            }
        }
        // Keep the tip on the same boundary while the sides of the fissure open.
        double x(int i,double width,double reach) { return dx[i]*width+ax[i]*(reach-width); }
        double z(int i,double width,double reach) { return dz[i]*width+az[i]*(reach-width); }
    }

    private static void drawTrace(Geometry g,Trace trace,double age,boolean dark,boolean detail) {
        Path path=trace.path;
        double warn=age-path.warning(), remain=MathHelper.clamp((path.ends()+CLOSING-age)/CLOSING,0,1);
        double split=smooth((age-path.erupt()+12)/12)*remain;
        double surge=age-path.erupt(), t=surge*0.36;
        double phaseSin=Math.sin(t),phaseCos=Math.cos(t);
        // The impact flashes only inside this curtain. No full-screen flash or extra particle emitters.
        double flash=surge>=0?Math.max(0,1-surge/4):0;
        double lift=surge*0.125-Math.floor(surge*0.125);
        int alpha=(int)(255*remain), pulse=(int)(alpha*(0.86+0.12*Math.sin(warn*(0.38+0.012*Math.min(warn,24)))));
        for (Segment s : trace.segments) {
            double spread=(0.24+0.76*split)*RADIUS;
            double leftA=spread*s.lipA,rightA=spread*(s.capA?1:1.55-s.lipA);
            double leftB=spread*s.lipB,rightB=spread*(s.capB?1:1.55-s.lipB);
            double jagA=s.jagA*RADIUS*(0.24-0.13*split),jagB=s.jagB*RADIUS*(0.24-0.13*split);
            if (dark) {
                ribbon(g,s,jagA-leftA,jagB-leftB,jagA+rightA,jagB+rightB,0.003,0x263470,alpha);
                ribbon(g,s,jagA-leftA*0.82,jagB-leftB*0.82,jagA+rightA*0.82,jagB+rightB*0.82,
                        0.008,0x020514,alpha);
            } else {
                double edge=RADIUS*(0.06+0.035*split);
                ribbon(g,s,jagA-leftA,jagB-leftB,jagA-leftA+edge,jagB-leftB+edge,0.024,0x449DFF,pulse);
                ribbon(g,s,jagA+rightA-edge,jagB+rightB-edge,jagA+rightA,jagB+rightB,0.024,0x63DFFF,pulse);
                double wire=RADIUS*(0.07+0.035*(1-split)+0.13*flash);
                ribbon(g,s,jagA-wire,jagB-wire,jagA+wire,jagB+wire,0.025,0xCEFBFF,alpha);
                if (detail && s.filament && split>0.08) {
                    double branch=s.slant*0.60*spread;
                    ribbon(g,s,jagA-0.035,jagB+branch-0.012,jagA+0.035,jagB+branch+0.012,0.027,0x65C6FF,pulse);
                }
            }
            double a=path.heightAt(s.from,age),b=path.heightAt(s.to,age);
            if (a>0 || b>0) curtain(g,s,a,b,phaseSin,phaseCos,lift,flash,dark,detail);
        }
        for (Cap c : trace.caps) {
            double h=path.heightAt(c.vent,age);
            cap(g,c,h,split,alpha,dark,detail);
        }
    }

    private static double smooth(double x) { x=MathHelper.clamp(x,0,1); return x*x*(3-2*x); }

    /** A band of the crack on the ground, in tiles of the grid (2026-12-08: "pixelate it, also with the floor"). */
    private static void ribbon(Geometry g,Segment s,double leftA,double leftB,double rightA,double rightB,
                               double lift,int color,int alpha) {
        g.tiles(s.a.x,s.a.y+BIAS+lift,s.a.z,s.b.x,s.b.y+BIAS+lift,s.b.z,s.nx,s.nz,leftA,rightA,leftB,rightB,color,alpha);
    }

    private static void curtain(Geometry g,Segment s,double heightA,double heightB,double sn,double cs,
                                double lift,double flash,boolean dark,boolean detail) {
        double ay=s.a.y+Math.min(BIAS,heightA*0.025),by=s.b.y+Math.min(BIAS,heightB*0.025);
        // Keep the exact sampled roof clearance at both ends, linearly interpolated over the whole quad.
        double ha=s.a.y+heightA-ay,hb=s.b.y+heightB-by;
        if (dark) {
            // A translucent blue body stays visible against both a bright sky and the dark galaxy floor.
            face(g,s,ay,by,ay+ha,by+hb,0,0,0x102989,196,0x3431A4,120);
            return;
        }
        double waveA=s.sinA*cs+s.cosA*sn,waveB=s.sinB*cs+s.cosB*sn;
        double coreA=ay+ha*(0.25+0.09*waveA+0.12*flash),coreB=by+hb*(0.25+0.09*waveB+0.12*flash);
        face(g,s,ay,by,coreA,coreB,0,0,0xE2FFFF,250,0x49D4FF,218);
        face(g,s,coreA,coreB,ay+ha,by+hb,0,0,0x298EFF,174,0x5745FF,84);
        double shoulder=RADIUS*0.96;
        for (int sign=-1;sign<=1;sign+=2)
            face(g,s,ay,by,ay+ha,by+hb,sign*shoulder,sign*RADIUS*0.12,0x3DADFF,128,0x8176FF,54);
        face(g,s,ay+ha-Math.min(0.20,ha*0.08),by+hb-Math.min(0.20,hb*0.08),ay+ha,by+hb,0,0,
             0x938BFF,185,0xCAFBFF,245);
        // A broad rising front feeds the crown. Fade as it wraps back to the floor.
        double f=0.09+0.76*lift;
        int intensity=(int)(207*Math.min(1,Math.min(lift,1-lift)*8));
        double frontA=ay+ha*(f+0.055*waveA),frontB=by+hb*(f+0.055*waveB);
        face(g,s,frontA,frontB,frontA+ha*0.055,frontB+hb*0.055,0,0,0x246CFF,intensity/4,0x95F7FF,intensity);
        if (s.filament && (detail || s.slant>0)) {
            // Leaping white-hot shards are part of the mesh. Their bases and tips stay inside this span.
            double from=s.slant<0?0.68:0.19,to=s.slant<0?0.20:0.80;
            double lower=0.035+0.19*lift, upper=0.55+0.18*waveA+0.15*flash;
            shard(g,s,ay,by,ha,hb,from,to,lower,upper,detail?0.20:0.13,0x53CFFF,0xBFFAFF);
            if (detail) shard(g,s,ay,by,ha,hb,from,to,lower,upper,0.067,0xEDFFFF,0xFFFFFF);
        }
    }

    /** A leaping shard, in pixels in its own plane (2026-12-08: "Yes, it should be pixelated"). */
    private static void shard(Geometry g,Segment s,double ay,double by,double ha,double hb,
                              double from,double to,double lo,double hi,double width,int tail,int tip) {
        double middle=(from+to)*0.5,mid=(lo+hi)*0.5;
        double t0=from,t1=middle-width,t2=to,t3=middle+width;
        g.sprite(s.a.x+(s.b.x-s.a.x)*t0,ay+(by-ay)*t0+(ha+(hb-ha)*t0)*lo,s.a.z+(s.b.z-s.a.z)*t0,
                 s.a.x+(s.b.x-s.a.x)*t1,ay+(by-ay)*t1+(ha+(hb-ha)*t1)*mid,s.a.z+(s.b.z-s.a.z)*t1,
                 s.a.x+(s.b.x-s.a.x)*t2,ay+(by-ay)*t2+(ha+(hb-ha)*t2)*hi,s.a.z+(s.b.z-s.a.z)*t2,
                 s.a.x+(s.b.x-s.a.x)*t3,ay+(by-ay)*t3+(ha+(hb-ha)*t3)*mid,s.a.z+(s.b.z-s.a.z)*t3,
                 tail,28,tip,195,tip,235,tip,195);
    }

    /**
     * A face of the curtain, its colour stepped in flat bands a few pixels high rather than blended (2026-12-08: "it
     * should resemble the minecrafty style. Like pixelate it").
     */
    private static void face(Geometry g,Segment s,double ay,double by,double at,double bt,
                             double lowerOffset,double upperOffset,int low,int lowAlpha,int high,int highAlpha) {
        double lx=s.nx*lowerOffset,lz=s.nz*lowerOffset,ux=s.nx*upperOffset,uz=s.nz*upperOffset;
        double tall=Math.max(Math.abs(at-ay),Math.abs(bt-by));
        int bands=MathHelper.clamp((int)Math.ceil(tall/(4*Geometry.PX)),1,16);
        for (int i=0;i<bands;i++) {
            double t0=(double)i/bands,t1=(double)(i+1)/bands,mid=(i+0.5)/bands;
            int rgb=mix(low,high,mid),alpha=(int)(lowAlpha+(highAlpha-lowAlpha)*mid);
            double x0=lx+(ux-lx)*t0,z0=lz+(uz-lz)*t0,x1=lx+(ux-lx)*t1,z1=lz+(uz-lz)*t1;
            g.vertex(s.a.x+x0,ay+(at-ay)*t0,s.a.z+z0,rgb,alpha);g.vertex(s.b.x+x0,by+(bt-by)*t0,s.b.z+z0,rgb,alpha);
            g.vertex(s.b.x+x1,by+(bt-by)*t1,s.b.z+z1,rgb,alpha);g.vertex(s.a.x+x1,ay+(at-ay)*t1,s.a.z+z1,rgb,alpha);
        }
    }

    private static int mix(int a,int b,double t) {
        int r=(int)((a>>16&255)+((b>>16&255)-(a>>16&255))*t),gr=(int)((a>>8&255)+((b>>8&255)-(a>>8&255))*t),
                bl=(int)((a&255)+((b&255)-(a&255))*t);
        return r<<16|gr<<8|bl;
    }

    private static void cap(Geometry g,Cap c,double h,double split,int alpha,boolean dark,boolean detail) {
        Vec3d f=c.vent.foot();
        double y=f.y+BIAS,r=RADIUS*(0.24+0.76*split),top=f.y+h;
        int stride=detail?1:2;
        for (int i=0;i<c.sides;i+=stride) {
            int j=i+stride;
            // In pixels, each piece in its own plane (2026-12-08: "Yes, it should be pixelated").
            if (dark) {
                // A sector: a triangle, its centre given twice.
                g.sprite(f.x,y,f.z, f.x+c.x(i,r,RADIUS),y,f.z+c.z(i,r,RADIUS), f.x+c.x(j,r,RADIUS),y,f.z+c.z(j,r,RADIUS),
                        f.x,y,f.z, 0x091030,alpha,0x091030,alpha,0x091030,alpha,0x091030,alpha);
            } else {
                double inner=Math.max(0,r-0.075), by=y+0.02;
                g.sprite(f.x+c.x(i,r,RADIUS),by,f.z+c.z(i,r,RADIUS), f.x+c.x(j,r,RADIUS),by,f.z+c.z(j,r,RADIUS),
                        f.x+c.x(j,inner,RADIUS-0.075),by,f.z+c.z(j,inner,RADIUS-0.075),
                        f.x+c.x(i,inner,RADIUS-0.075),by,f.z+c.z(i,inner,RADIUS-0.075),
                        0x59B6FF,alpha,0x59B6FF,alpha,0xACF7FF,alpha,0xACF7FF,alpha);
                if (h>0) {
                    g.sprite(f.x+c.dx[i]*RADIUS,y,f.z+c.dz[i]*RADIUS, f.x+c.dx[j]*RADIUS,y,f.z+c.dz[j]*RADIUS,
                            f.x+c.x(j,RADIUS*0.12,RADIUS),top,f.z+c.z(j,RADIUS*0.12,RADIUS),
                            f.x+c.x(i,RADIUS*0.12,RADIUS),top,f.z+c.z(i,RADIUS*0.12,RADIUS),
                            0x71DEFF,196,0x71DEFF,196,0xB8F8FF,154,0xB8F8FF,154);
                }
            }
        }
    }
}
