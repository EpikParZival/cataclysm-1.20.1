package parzival.cataclysm.character.build.power.illagerrts.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.*;
import net.minecraft.world.LightType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallBeamRelease;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.*;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;

import java.util.ArrayList;
import java.util.Comparator;

/** Terrain-lit rolling dust and curling pressure fronts, shared by the captain impact effects. */
@Environment(EnvType.CLIENT)
public final class CaptainBlastDust {
    public enum Style {
        WARD_OVERLOAD(22.4,16,42), STARFALL(RADIUS,WIND_TICKS,DEATH-IMPACT), COUNTER_CLASH(16,12,34);
        final double radius;
        final int travel, duration;
        Style(double r,int travel,int duration){this.radius=r;this.travel=travel;this.duration=duration;}
    }
    private record Ground(double y,int tint,int light) {}
    private static final int SECTORS=16, BANDS=3, MAX_CASTS=6;
    private static final double TAU=2*Math.PI, OUTER_GLOW=1.08*FINISH_RADIUS;
    // At full power the blue outermost rendered shaft reaches 1.063 times FINISH_RADIUS.
    private static final double FADE=1.7;
    private static final ArrayList<Blast> casts=new ArrayList<>(MAX_CASTS);
    private static final ArrayList<Puff> puffs=new ArrayList<>(300),visible=new ArrayList<>(300);
    private static final Comparator<Puff> FAR_FIRST=Comparator.comparingDouble((Puff p)->p.sort).reversed();
    private static ClientWorld world;

    private static final class Blast {
        final Style style;
        final Vec3d center;
        final long born;
        final double radius,phase;
        final int seed;
        final int joined;
        final BeamProjection projection;
        int cues;
        final Ground[] floor=new Ground[SECTORS*BANDS];
        Blast(ClientWorld w,Vec3d c,Style s,int elapsed,double r){
            center=c;style=s;born=w.getTime()-elapsed;radius=r;joined=elapsed;
            projection=s==Style.STARFALL?new BeamProjection():null;
            seed=hash(BlockPos.ofFloored(c).hashCode()^(int)born^s.ordinal());phase=TAU*noise(seed);
            // Capture local terrain once, before a ward can remove the floor under a later plume.
            for(int j=0;j<BANDS;j++)for(int i=0;i<SECTORS;i++){
                double a=(i+.5)*TAU/SECTORS+phase;
                double dist=s==Style.STARFALL?starfallEmissionRadius(0,.5)+j*.42*r:(.13+.39*j)*r;
                floor[j*SECTORS+i]=ground(w,c.x+dist*Math.cos(a),c.y,c.z+dist*Math.sin(a));
            }
        }
        Ground groundAt(double a,double r){
            int i=Math.floorMod((int)Math.floor((a-phase)*SECTORS/TAU),SECTORS);
            double band=style==Style.STARFALL?(r-starfallEmissionRadius(0,.5))/(.42*radius):(r/radius-.13)/.39;
            int b=MathHelper.clamp((int)Math.round(band),0,BANDS-1);
            Ground g=floor[b*SECTORS+i];
            // Adjacent parts of a crater can be air already. Use the same radial bank for its dust.
            if(g==null)for(int j=0;j<BANDS&&g==null;j++)g=floor[j*SECTORS+i];
            return g;
        }
    }
    private static final class Puff {
        final Blast blast;
        final long born;
        final int life,tile,color,light;
        final double x,y,z,dx,dz,size,spread,rise,roll,drag,phase,launch;
        double sort,px,py,pz,rx,ry,angle;
        float alpha;
        Puff(Blast blast,long tick,double x,double y,double z,double dir,Ground g,double pressure,int seed){
            this.blast=blast;born=tick;this.x=x;this.y=y;this.z=z;dx=Math.cos(dir);dz=Math.sin(dir);
            double f=noise(hash(seed+1)),k=noise(hash(seed+2));
            tile=seed&15;phase=TAU*k;life=24+(int)(f*18)+ (blast.style==Style.STARFALL?8:0);
            color=shade(g==null?0x9E9B93:g.tint,.80+.34*k);light=g==null?LightmapTextureManager.pack(8,15):g.light;
            size=(.82+f*.79)*(.82+pressure*.75)*(blast.style==Style.STARFALL?1.26:1);
            spread=(2.0+4*k)*(.55+pressure);rise=(.7+1.9*f)*(1+.40*pressure);
            roll=(noise(hash(seed+3))-.5)*2;drag=.95+.40*k;
            launch=.82*k+.18*pressure;
        }
        boolean pose(double now,Vec3d eye){
            double age=now-born,k=age/life;if(k<0||k>=1)return false;
            double shift=blast.style==Style.STARFALL?starfallPuffTravel(age,launch):spread*(1-Math.exp(-4.3*k))*drag;
            double curl=roll*Math.sin(Math.PI*k)*size;
            py=y+rise*Math.sin(k*1.85)+k*k*.55-eye.y;
            rx=(.45+1.32*Math.sin(k*1.54))*size;ry=rx*(.61+.28*k);
            if(blast.style==Style.STARFALL){
                double initial=Math.hypot(x-blast.center.x,z-blast.center.z);
                shift=Math.max(shift,OUTER_GLOW+Math.hypot(rx,ry)+.5-initial);
            }
            px=x+dx*shift-dz*curl-eye.x;pz=z+dz*shift+dx*curl-eye.z;
            angle=phase+roll*k*1.9;
            alpha=(float)(.79*Math.min(1,(age+.5)/3.2)*Math.pow(1-k,1.18));
            sort=px*px+py*py+pz*pz;return alpha>.012f&&sort<144*144;
        }
    }
    static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->sync(null));
        ClientTickEvents.END_WORLD_TICK.register(CaptainBlastDust::tick);
        WorldRenderEvents.LAST.register(CaptainBlastDust::render);
    }
    private static void sync(ClientWorld w){if(world!=w){world=w;casts.clear();puffs.clear();visible.clear();}}
    public static void start(ClientWorld w,Vec3d center,Style style){start(w,center,style,0);}
    /** A late observer joins the current front. Clouds from earlier ticks are never replayed. */
    public static void start(ClientWorld w,Vec3d center,Style style,int elapsedTicks){
        start(w,center,style,elapsedTicks,style.radius);
    }
    static void start(ClientWorld w,Vec3d center,Style style,int elapsedTicks,double radius){
        if(w==null||center==null||elapsedTicks<0||elapsedTicks>=style.duration)return;
        sync(w);
        var camera=MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        if(center.squaredDistanceTo(camera)>144*144)return;
        long born=w.getTime()-elapsedTicks;
        for(var b:casts)if(b.style==style&&Math.abs(b.born-born)<=2&&b.center.squaredDistanceTo(center)<.25)return;
        if(casts.size()>=MAX_CASTS){
            var evicted=casts.remove(0);
            puffs.removeIf(p->p.blast==evicted);
        }
        casts.add(new Blast(w,center,style,elapsedTicks,radius));
    }
    private static Ground ground(ClientWorld w,double x,double y,double z){
        var p=BlockPos.ofFloored(x,y+3,z).mutableCopy();
        if(!w.isChunkLoaded(p.getX()>>4,p.getZ()>>4))return null;
        for(int i=0;i<17 && p.getY()>=w.getBottomY();i++,p.move(Direction.DOWN)){
            var raw=w.getBlockState(p);if(raw.isAir()||!raw.getFluidState().isEmpty()||raw.getCollisionShape(w,p).isEmpty())continue;
            var state=BeastTamer.dustMaterial(w,p);
            int c=state.getMapColor(w,p).color;
            if(state.isOf(Blocks.GRAVEL))c=0x9D9691;
            if(state.isIn(BlockTags.SAND))c=state.isOf(Blocks.RED_SAND)?0xCD8151:0xE2CF9C;
            if(state.isOf(Blocks.GRASS_BLOCK)||state.isOf(Blocks.MYCELIUM))c=0x9D7758;
            var air=p.up();return new Ground(p.getY()+1.05,c==0?0x958779:c,LightmapTextureManager.pack(w.getLightLevel(LightType.BLOCK,air),w.getLightLevel(LightType.SKY,air)));
        }
        return null;
    }
    private static int hash(int x){x^=x>>>16;x*=0x7feb352d;x^=x>>>15;x*=0x846ca68b;return x^(x>>>16);}
    private static double noise(int x){return (x&0x7fffffff)/2147483648.;}
    private static int shade(int rgb,double f){
        int r=Math.min(255,(int)((rgb>>16&255)*f)),g=Math.min(255,(int)((rgb>>8&255)*f)),b=Math.min(255,(int)((rgb&255)*f));
        return r<<16|g<<8|b;
    }
    private static void tick(ClientWorld w){
        sync(w);long now=w.getTime();
        casts.removeIf(c->now-c.born>=c.style.duration);
        puffs.removeIf(p->now-p.born>=p.life);
        if(casts.isEmpty())return;
        var client=MinecraftClient.getInstance();var eye=client.gameRenderer.getCamera().getPos();var mode=client.options.getParticles().getValue();
        int cap=mode==ParticlesMode.ALL?296:mode==ParticlesMode.DECREASED?126:34;
        if(puffs.size()>cap)puffs.subList(0,puffs.size()-cap).clear();
        int budget=mode==ParticlesMode.ALL?30:mode==ParticlesMode.DECREASED?13:4;
        for(int i=0;i<casts.size()&&budget>0;i++){
            // Rotate priority when multiple captains burst on the same tick.
            var b=casts.get((i+(int)(now%casts.size()))%casts.size());double dist=b.center.squaredDistanceTo(eye);
            int age=(int)(now-b.born);if(dist>144*144||age<0)continue;
            sound(w,b,eye,age);
            boolean first=age<=b.style.travel;int step=mode==ParticlesMode.MINIMAL||dist>80*80?3:mode==ParticlesMode.DECREASED?2:1;
            if(age%step!=0||puffs.size()>=cap)continue;
            int n=mode==ParticlesMode.ALL?(first?10:4):mode==ParticlesMode.DECREASED?(first?6:3):(first?4:2);
            if(dist>80*80)n=Math.max(2,n/2);
            double cycle=first?(double)age/b.style.travel:(double)((age-b.style.travel-1)%b.style.travel)/b.style.travel;
            double strength=first?1:.66*(1.-(double)age/b.style.duration)+.27;
            if(b.style==Style.STARFALL){
                // Release distinct pressure pulses, with fewer newly lifted clouds between them.
                int sinceFront=age%b.style.travel;cycle=sinceFront/(double)b.style.travel;
                if(sinceFront>b.style.travel/3)n=Math.max(1,n/3);
                n=(int)Math.ceil(n*MathHelper.clamp((b.style.duration-age)/(b.style.travel*.5),0,1));
            }
            int available=Math.min(n,Math.min(budget,cap-puffs.size()));
            for(int j=0;j<available;j++){
                int seed=hash(b.seed+age*6217+j*7717);
                double a=b.phase+TAU*(j/(double)n+age*.381966)+.19*(noise(seed)-.5);
                double r=b.radius*(.045+.955*cycle)*(.87+.16*noise(hash(seed+1)));
                if(b.style==Style.STARFALL)r=starfallEmissionRadius(cycle,noise(hash(seed+1)));
                Ground g=b.groundAt(a,r);
                if(g==null&&b.style!=Style.COUNTER_CLASH)continue;
                double y=g==null?b.center.y:g.y;
                boolean loft=(j&3)==2;
                puffs.add(new Puff(b,now,b.center.x+Math.cos(a)*r,y+(loft?.70:.15),b.center.z+Math.sin(a)*r,a,g,strength,seed));
                budget--;
            }
        }
    }
    /** Radial origin of an entire Starfall dust wave. Even the earliest cloud forms outside the full beam. */
    public static double starfallEmissionRadius(double frontProgress,double sample){
        return OUTER_GLOW+4+MathHelper.clamp(frontProgress,0,1)*7.1+MathHelper.clamp(sample,0,1)*2.1;
    }

    /** Blocks travelled by one Starfall plume since it was lifted. The tail coasts after the sharp pressure impulse. */
    public static double starfallPuffTravel(double ageTicks,double launch){
        double t=Math.max(0,ageTicks),s=MathHelper.clamp(launch,0,1);
        return (22+10*s)*(-Math.expm1(-t/8.5))+(.15+.12*s)*t;
    }

    /** Opacity multiplier for a world-space bounding sphere, elapsed in ticks since impact. */
    public static double starfallVisibility(Vec3d center,Vec3d eye,Vec3d point,double boundRadius,double elapsedTicks){
        var mask=new BeamProjection();mask.update(center,eye,elapsedTicks);
        return mask.visibility(point.x,point.y,point.z,boundRadius);
    }

    private static final class BeamProjection {
        Vec3d center,eye;
        double radius;
        int n;
        boolean inside;
        final double[] low=new double[3], high=new double[3], far=new double[3];
        void update(Vec3d at,Vec3d camera,double elapsed){
            center=at;eye=camera;inside=false;n=0;
            double age=IMPACT+elapsed;
            double physical=FINISH_RADIUS*StarfallBeamRelease.radiusScale(age);
            radius=physical*(OUTER_GLOW/FINISH_RADIUS);
            if(elapsed<0||age>=DEATH||radius<.015||StarfallBeamRelease.brightness(age)<=.001)return;
            double camR=Math.hypot(camera.x-at.x,camera.z-at.z);
            for(int part=0;part<3;part++){
                double a=StarfallBeamRelease.partLow(age,part),b=StarfallBeamRelease.partHigh(age,part);
                if(b<=a||StarfallBeamRelease.partBrightness(age,part)<=.001)continue;
                double bot=at.y+.14+(SKY_HEIGHT-.14)*a,top=at.y+.14+(SKY_HEIGHT-.14)*b;
                if(n>0&&bot<=high[n-1]+.0001){high[n-1]=top;}
                else {low[n]=bot;high[n]=top;n++;}
            }
            for(int j=0;j<n;j++){
                if(camR<physical&&camera.y>=low[j]&&camera.y<=high[j])inside=true;
                far[j]=Math.hypot(camR+radius+2,Math.max(Math.abs(camera.y-low[j]),Math.abs(camera.y-high[j]))+2);
            }
        }
        double visibility(double x,double y,double z,double bound){
            double floorGap=Math.hypot(x-center.x,z-center.z)-bound-OUTER_GLOW;
            if(floorGap<=0)return 0;
            double factor=smooth(floorGap/FADE);
            if(inside||n==0)return factor;
            double dx=x-eye.x,dy=y-eye.y,dz=z-eye.z,d=Math.sqrt(dx*dx+dy*dy+dz*dz);
            if(d<=bound+.00001)return 0;
            dx/=d;dy/=d;dz/=d;
            // Each point of the sphere projects into this cone. It extends beyond foreground
            // smoke too, so no billboard corner can obscure the shaft from a low camera.
            double spread=bound/Math.sqrt(d*d-bound*bound);
            double ox=eye.x-center.x,oz=eye.z-center.z,speed=Math.hypot(dx,dz);
            for(int i=0;i<n;i++){
                double lo=0,hi=far[i],rise=dy+spread,fall=dy-spread;
                double floor=low[i]-.24-eye.y,ceil=high[i]+.24-eye.y;
                if(Math.abs(rise)<1e-10){if(floor>0)continue;}
                else if(rise>0)lo=Math.max(lo,floor/rise);else hi=Math.min(hi,floor/rise);
                if(Math.abs(fall)<1e-10){if(ceil<0)continue;}
                else if(fall>0)hi=Math.min(hi,ceil/fall);else lo=Math.max(lo,ceil/fall);
                if(hi<lo)continue;
                // Horizontal distance to a vertical cylinder minus the cone radius is convex.
                // Its analytic minimum over the finite visible height avoids ray marching.
                double along=hi;
                if(speed>spread+1e-9){
                    double parallel=(ox*dx+oz*dz)/speed,perp=Math.abs(ox*dz-oz*dx)/speed;
                    along=MathHelper.clamp((spread*perp/Math.sqrt(speed*speed-spread*spread)-parallel)/speed,lo,hi);
                }
                double gap=Math.hypot(ox+along*dx,oz+along*dz)-radius-along*spread;
                if(gap<=0)return 0;
                factor=Math.min(factor,smooth(gap/FADE));
            }
            return factor;
        }
    }
    private static double smooth(double f){f=MathHelper.clamp(f,0,1);return f*f*(3-2*f);}

    private static void sound(ClientWorld w,Blast b,Vec3d eye,int age){
        // The large terminal beam already has its own passing wind in StarfallFinaleAudio.
        if(b.style==Style.STARFALL||Math.abs(eye.y-b.center.y)>23)return;
        double dx=eye.x-b.center.x,dz=eye.z-b.center.z,dist=Math.hypot(dx,dz);
        if(dist>b.radius+23)return;
        int arrive=Math.max(2,(int)Math.round(b.style.travel*Math.min(1,dist/b.radius)));
        for(int i=0;i<2;i++){
            int at=arrive+i*11;
            if((b.cues&(1<<i))!=0||at<b.joined||age<at)continue;
            b.cues|=1<<i;
            if(age>at+2)continue;
            double r=Math.min(dist,b.radius),inv=dist>.01?r/dist:0;
            double x=b.center.x+dx*inv,z=b.center.z+dz*inv;
            // Keep the sound source on the propagating front for correct distance/panning.
            w.playSound(x,b.center.y+1.8,z,i==0?SoundEvents.ENTITY_PHANTOM_FLAP:SoundEvents.ITEM_TRIDENT_RIPTIDE_2,
                    SoundCategory.HOSTILE,i==0?1.18f:.86f,i==0?.58f:1.55f,false);
        }
    }
    private static void render(WorldRenderContext ctx){
        if(ctx.world()!=world||ctx.matrixStack()==null||(casts.isEmpty()&&puffs.isEmpty())||IrisCompat.renderingShadowPass())return;
        double now=world.getTime()+ctx.tickDelta();var eye=ctx.camera().getPos();var m=ctx.matrixStack().peek().getPositionMatrix();
        var mode=MinecraftClient.getInstance().options.getParticles().getValue();var sink=LateWorldDraw.consumers();
        for(var b:casts)if(b.projection!=null)b.projection.update(b.center,eye,now-b.born);
        visible.clear();
        for(var p:puffs)if(p.pose(now,eye)){
            if(p.blast.style==Style.STARFALL){
                double bound=Math.hypot(p.rx,p.ry);
                p.alpha*=starfallMask(eye.x+p.px,eye.y+p.py,eye.z+p.pz,bound);
            }
            if(p.alpha>.012f)visible.add(p);
        }
        if(visible.isEmpty()&&casts.isEmpty())return;
        LateWorldDraw.prepareDepth();var out=sink.getBuffer(RoarSmoke.LAYER);
        for(var b:casts){
            if(b.center.squaredDistanceTo(eye)>144*144)continue;
            double diameter=b.radius*(b.style==Style.STARFALL?4.1:2.7);
            if(ctx.frustum()!=null&&!ctx.frustum().isVisible(Box.of(b.center,diameter,34,diameter)))continue;
            double age=now-b.born;
            boolean terminal=b.style==Style.STARFALL;
            int last=terminal?(int)(age/b.style.travel):(mode==ParticlesMode.MINIMAL?0:3);
            int first=terminal?Math.max(0,last-(mode==ParticlesMode.MINIMAL?0:1)):0;
            for(int wave=first;wave<=last;wave++){
                double delay=terminal?wave*b.style.travel:wave==0?0:3+(wave-1)*b.style.travel;
                double t=(age-delay)/(b.style.travel*1.15);
                if(t<=0||t>=1)continue;
                gust(out,m,eye,b,t,wave,mode);
            }
        }
        visible.sort(FAR_FIRST);
        var right=new Vector3f(1,0,0).rotate(ctx.camera().getRotation());var up=new Vector3f(0,1,0).rotate(ctx.camera().getRotation());
        for(var p:visible){
            RoarSmoke.card(out,m,right,up,p.px,p.py,p.pz,p.rx,p.ry,p.angle,p.tile,p.color,p.light,p.alpha);
        }
        sink.draw(RoarSmoke.LAYER);
    }
    private static double starfallMask(double x,double y,double z,double bound){
        double visibility=1;
        for(var b:casts)if(b.projection!=null){
            visibility=Math.min(visibility,b.projection.visibility(x,y,z,bound));
            if(visibility==0)break;
        }
        return visibility;
    }
    private static void gust(VertexConsumer out,Matrix4f m,Vec3d eye,Blast b,double t,int wave,ParticlesMode mode){
        double r=b.radius*(.03+.97*Math.min(1,t*1.15)),age=t*b.style.travel;
        if(b.style==Style.STARFALL){
            // Carry the curled front with the actual fast-moving cloud bank, rather than the emitter.
            r=starfallEmissionRadius(0,.42)+starfallPuffTravel(age*1.15,.68);
        }
        int arcs=mode==ParticlesMode.ALL?10:mode==ParticlesMode.DECREASED?6:4,segments=mode==ParticlesMode.MINIMAL?4:8;
        double opacity=(wave==0?.64:.42)*Math.min(1,t*8)*Math.min(1,(1-t)*5);
        if(b.style==Style.STARFALL)opacity*=MathHelper.clamp((b.style.duration-wave*b.style.travel-age*1.15)/(b.style.travel*.48),0,1);
        for(int i=0;i<arcs;i++){
            int h=hash(b.seed+i*491+wave*1459);double offset=noise(h),arc=TAU/arcs*(.54+.35*offset);
            double base=b.phase+i*TAU/arcs+(wave*.71+t*.28)+offset*.13;var g=b.groundAt(base,r);
            if(g==null&&b.style!=Style.COUNTER_CLASH)continue;
            int tint=g==null?0xb5b7b6:g.tint;
            int color=(((tint>>16&255)+185)>>1)<<16|(((tint>>8&255)+185)>>1)<<8|(((tint&255)+181)>>1);
            int light=g==null?LightmapTextureManager.pack(8,15):g.light;
            double surface=(g==null?b.center.y:g.y)-eye.y;
            double bx=0,by=0,bz=0,bh=0,thickness=.24+1.07*Math.sin(Math.PI*t)*(.72+offset*.44);
            for(int k=0;k<=segments;k++){
                double f=k/(double)segments,a=base+arc*f,env=Math.sin(Math.PI*f);
                double ring=r+.60*env*Math.sin(f*TAU+2*offset+3*t);
                double x=b.center.x-eye.x+Math.cos(a)*ring,z=b.center.z-eye.z+Math.sin(a)*ring;
                double y=surface+.17+.42*wave+(.26+.085*age)*env*(.55+offset)+.38*Math.sin(a*3+2*t)*env;
                double w=(.02+.98*env)*thickness;
                if(k>0){
                    double vis=1;
                    if(b.style==Style.STARFALL){
                        double ey=.5*(by+y),vertical=.5*Math.abs(y-by)+Math.max(w,bh);
                        double hx=.5*(bx-x),hz=.5*(bz-z);
                        double bound=Math.sqrt(hx*hx+hz*hz+vertical*vertical);
                        vis=starfallMask(eye.x+.5*(bx+x),eye.y+ey,eye.z+.5*(bz+z),bound);
                    }
                    if(vis*opacity>.012)ribbon(out,m,bx,by,bz,bh,x,y,z,w,(h>>>4)&15,(k-1)/(float)segments,(float)f,color,light,(float)(opacity*vis));
                }
                bx=x;by=y;bz=z;bh=w;
            }
        }
    }
    private static void ribbon(VertexConsumer o,Matrix4f m,double x0,double y0,double z0,double h0,double x1,double y1,double z1,double h1,int tile,float a,float b,int color,int light,float alpha){
        float u=(tile&3)*.25f+.001f,v=(tile>>>2)*.25f+.001f;
        RoarSmoke.point(o,m,x0,y0-h0,z0,u+.248f*a,v+.248f,color,light,alpha);RoarSmoke.point(o,m,x1,y1-h1,z1,u+.248f*b,v+.248f,color,light,alpha);
        RoarSmoke.point(o,m,x1,y1+h1,z1,u+.248f*b,v,color,light,alpha);RoarSmoke.point(o,m,x0,y0+h0,z0,u+.248f*a,v,color,light,alpha);
    }
    private CaptainBlastDust(){}
}
