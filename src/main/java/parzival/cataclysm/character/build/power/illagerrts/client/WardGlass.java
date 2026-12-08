package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.character.build.power.illagerrts.raid.WardFractureTiming;

/** Surface fractures are drawn on the sphere. Loose facets keep their own short client-side flight. */
final class WardGlass {
    private static final double TAU=2*Math.PI;
    private static final int CAP=80;
    private static final ArrayList<Shard> shards=new ArrayList<>(CAP);
    private static final ArrayList<Burst> bursts=new ArrayList<>(4);
    // Shared normals for a gently faceted, expanding shell: one draw call with all the other glass.
    private static final int COLS=32,BANDS=8;
    private static final Vec3d[] SPHERE=new Vec3d[(COLS+1)*(BANDS+1)];
    static {
        for(int j=0;j<=BANDS;j++)for(int i=0;i<=COLS;i++){
            double lat=Math.PI*j/BANDS-Math.PI/2,lon=TAU*i/COLS;
            SPHERE[j*(COLS+1)+i]=new Vec3d(Math.cos(lat)*Math.cos(lon),Math.sin(lat),Math.cos(lat)*Math.sin(lon));
        }
    }
    private static final int TRAIL_STEPS=14;
    private static final int BURST_TICKS=58;
    static record Hands(Vec3d left,Vec3d right,Vec3d focus){
        static Hands at(Vec3d feet,float bodyYaw,float height){
            Vec3d forward=Vec3d.fromPolar(0,bodyYaw),side=new Vec3d(forward.z,0,-forward.x).multiply(.56);
            Vec3d palms=feet.add(0,height*.99,0).add(forward.multiply(.22));
            return new Hands(palms.subtract(side),palms.add(side),palms.add(forward.multiply(.42)).add(0,.15,0));
        }
    }
    private record Burst(int casterId,Vec3d at,double radius,long tick,Vec3d[] rays,boolean gentle,double exposure,Cracks released,Hands hands){}
    // Each face and each shaft retains the exact endpoints of the crack segment on the skin.
    private record Seam(Vec3d a,Vec3d end,Vec3d edge,double width,double start,double duration){}
    private record Shaft(Vec3d root,Vec3d axis,Vec3d along,Vec3d across,double from,double segment,double power){}
    static final class Cracks {
        final ArrayList<Seam> seams=new ArrayList<>(280);
        final ArrayList<Shaft> shafts=new ArrayList<>(24);
        final double originalRadius;
        int stage,pressure; long since;
        Cracks(double radius,java.util.List<Vec3d> offsets,int seed){
            originalRadius=radius;
            // Keep nine main arms overall. Interleave them around the impact normals so
            // four stacked beams still create four distinct fans starting at the true point.
            for(int i=0;i<offsets.size();i++)grow(radius,offsets.get(i),i,offsets.size(),seed);
        }
        private void grow(double radius,Vec3d offset,int index,int count,int seed){
            Vec3d normal=offset.normalize();
            if(normal.lengthSquared()<.1)normal=new Vec3d(0,1,0);
            Vec3d u=side(normal),v=normal.crossProduct(u); Random rng=new Random(seed+index*979L);
            for(int arm=index;arm<9;arm+=count){
                double theta=TAU*(arm+.34*rng.nextDouble())/9;
                Vec3d path=normal,forward=u.multiply(Math.cos(theta)).add(v.multiply(Math.sin(theta)));
                for(int j=0;j<TRAIL_STEPS;j++){
                    Vec3d cross=path.crossProduct(forward).normalize();
                    forward=forward.add(cross.multiply((rng.nextDouble()-.5)*.8)).normalize();
                    Vec3d next=path.add(forward.multiply(.125+rng.nextDouble()*.16)).normalize();
                    double start=j+.18*(arm%3);
                    Seam main=add(radius,path,next,.021+.025*(1-j/(double)TRAIL_STEPS),start,1);
                    if(j==1 || j==5&&arm%2==0 || j==9&&arm%2==1){
                        Vec3d n=path.add(next).normalize();
                        Vec3d tangent=main.end.subtract(main.a).normalize();
                        // Start on the visible chord itself, not at a point hovering outside the sphere.
                        Vec3d root=main.a.lerp(main.end,.55);
                        Vec3d axis=n.add(tangent.multiply(.09*(arm%2==0?1:-1))).normalize();
                        double power=j==1?.84+.16*rng.nextDouble():.50+.32*rng.nextDouble();
                        shafts.add(new Shaft(root,axis,tangent,main.edge,start+.55,main.a.distanceTo(main.end),power));
                    }
                    if((j==2||j==5||j==8||j==11)&&rng.nextFloat()<.91){
                        Vec3d sprout=path,twig=forward.add(cross.multiply(rng.nextBoolean()?1:-1)).normalize();
                        for(int k=0;k<3;k++){
                            Vec3d tip=sprout.add(twig.multiply(.075+rng.nextDouble()*.1)).normalize();
                            add(radius,sprout,tip,.021-.0045*k,start+k*.42,.63);sprout=tip;
                        }
                    }
                    forward=next.subtract(path).subtract(next.multiply(next.subtract(path).dotProduct(next))).normalize();
                    path=next;
                }
            }
        }
        private Seam add(double r,Vec3d a,Vec3d b,double width,double step,double duration){
            var s=new Seam(a.multiply(r+.055),b.multiply(r+.055),a.crossProduct(b).normalize(),width,step,duration);
            seams.add(s);return s;
        }
        void anchor(int newStage,int at,long now){
            if(newStage!=stage||at>=0){stage=newStage;pressure=at>=0?at:
                    WardFractureTiming.startOfStage(newStage);
                since=now;}
        }
        double progress(double t){
            double cap=stage==1?WardFractureTiming.SECOND_CRACK:stage==2?WardFractureTiming.THIRD_CRACK:WardFractureTiming.COLLAPSE;
            double ticks=Math.min(cap,pressure+Math.max(0,t-since));
            return MathHelper.clamp((ticks-WardFractureTiming.FIRST_CRACK+1)/(WardFractureTiming.COLLAPSE-WardFractureTiming.FIRST_CRACK+1.),0,1);
        }
        void draw(IllusionerCaptainVisuals.Geometry g,Vec3d center,double radius,double t,double opacity){
            double scale=(radius+.055)/(originalRadius+.055);
            double fill=progress(t),front=.38+(TRAIL_STEPS+.65)*Math.pow(fill,.83);
            for(var seg:seams){
                double k=MathHelper.clamp((front-seg.start)/seg.duration,0,1);
                if(k<=0)continue;
                Vec3d start=center.add(seg.a.multiply(scale));
                Vec3d tip=center.add((k==1?seg.end:seg.a.lerp(seg.end,k)).multiply(scale));
                // Narrow luminous line with a finer hot core, tapered into a hairline at the advancing tip.
                double fade=Math.min(1,(front-seg.start)*1.3);
                Vec3d lip=seg.edge.multiply(seg.width*(.78+.22*fill)),endLip=lip.multiply(.22+.55*fade);
                slit(g,start,tip,lip,endLip,0x33A889,(int)(opacity*(158+48*fill)));
                slit(g,start,tip,lip.multiply(.42),endLip.multiply(.36),0xFFF3B5,(int)(opacity*(210+40*fill)));
            }
            for(var ray:shafts){
                double reveal=MathHelper.clamp((front-ray.from)*.76,0,1);
                if(reveal<=0)continue;
                double drive=reveal*(.19+.81*fill)*ray.power;
                double len=reveal*(.28+Math.pow(drive,.83)*24);
                double broad=reveal*(.14+2.55*drive);
                // The long golden fan opens away from the fracture. Both feet still fit its slit.
                Vec3d root=center.add(ray.root.multiply(scale));
                double slitLength=Math.min(.92,ray.segment*.30)*Math.min(1,reveal*2);
                crackLight(g,root,ray.axis,ray.along,ray.across,len,slitLength,.018*reveal,broad,drive,opacity);
            }
        }
    }
    /** A common material and geometry for light escaping a fissure on either the shield or its physical totem. */
    static void crackLight(IllusionerCaptainVisuals.Geometry g,Vec3d root,Vec3d axis,Vec3d along,Vec3d across,
                           double length,double slitHalfLength,double slitHalfWidth,double broad,double drive,double opacity){
        fan(g,root,axis,along,length,slitHalfLength,broad*1.35,0xFFDE75,0xFFD66C,opacity*(.44+.42*drive));
        fan(g,root,axis,across,length*.94,slitHalfWidth,broad*.58,0xB6FFCB,0x70DBA7,opacity*(.36+.38*drive));
        fan(g,root,axis,along,length*.88,slitHalfLength*.58,broad*.39,0xFFFFDC,0xFFEFAC,opacity*(.76+.22*drive));
    }
    private static void slit(IllusionerCaptainVisuals.Geometry g,Vec3d a,Vec3d b,Vec3d at,Vec3d end,int color,int alpha){
        v(g,a.subtract(at),color,alpha);v(g,a.add(at),color,alpha);v(g,b.add(end),color,alpha);v(g,b.subtract(end),color,alpha);
    }
    /** A flare with three sections. Its slit, bright lower body and translucent end share one axis. */
    private static void fan(IllusionerCaptainVisuals.Geometry g,Vec3d at,Vec3d axis,Vec3d side,double length,double foot,
                            double spread,int hot,int tint,double strength){
        if(length<=.01||strength<=.015)return;
        Vec3d waist=at.add(axis.multiply(length*.38)),shoulder=at.add(axis.multiply(length*.76)),tip=at.add(axis.multiply(length));
        Vec3d a=side.multiply(foot),b=side.multiply(spread*.68),c=side.multiply(spread),d=side.multiply(spread*.87);
        int low=(int)(245*strength),mid=(int)(161*strength),high=(int)(68*strength);
        edge(g,at,waist,a,b,hot,hot,low,mid);edge(g,waist,shoulder,b,c,hot,tint,mid,high);edge(g,shoulder,tip,c,d,tint,tint,high,0);
    }
    private static void edge(IllusionerCaptainVisuals.Geometry g,Vec3d a,Vec3d b,Vec3d x,Vec3d y,int c1,int c2,int alpha,int end){
        v(g,a.subtract(x),c1,alpha);v(g,a.add(x),c1,alpha);v(g,b.add(y),c2,end);v(g,b.subtract(y),c2,end);
    }
    private static final class Shard{
        final Vec3d u,v;final double width,height,spin,phase;final int life;
        Vec3d prev,pos,vel;int age;boolean grounded;
        Shard(Vec3d at,Vec3d n,double size,Random rng,boolean burst){
            prev=pos=at;vel=n.multiply(burst?.31+rng.nextDouble()*.48:.035+rng.nextDouble()*.14)
                    .add((rng.nextDouble()-.5)*.12,burst?.23+rng.nextDouble()*.38:.04+rng.nextDouble()*.15,(rng.nextDouble()-.5)*.12);
            u=side(n);v=n.crossProduct(u);width=size*(.35+.5*rng.nextDouble());height=size*(.65+.65*rng.nextDouble());
            phase=rng.nextDouble()*TAU;spin=(rng.nextBoolean()?1:-1)*(.08+.18*rng.nextDouble());life=(burst?53:36)+rng.nextInt(14);
        }
    }
    static boolean active(){return !shards.isEmpty()||!bursts.isEmpty();}
    static float releasePose(int casterId,double now){
        for(Burst burst:bursts)if(burst.casterId==casterId && now>=burst.tick && now<burst.tick+9)
            return (float)(1-smooth((now-burst.tick-5)/4));
        return 0;
    }
    static void clear(){shards.clear();bursts.clear();}
    static void dust(ClientWorld w,Vec3d center,Vec3d contact,int stage){
        var client=MinecraftClient.getInstance();
        if(client.gameRenderer.getCamera().getPos().squaredDistanceTo(contact)>64*64)return;
        var mode=client.options.getParticles().getValue();
        int count=mode==ParticlesMode.MINIMAL?1:mode==ParticlesMode.DECREASED?3+stage:5+2*stage;
        Vec3d n=contact.subtract(center).normalize(),u=side(n),v=n.crossProduct(u);
        for(int i=0;i<count;i++){
            double theta=w.random.nextDouble()*TAU,r=(.12+.30*stage)*Math.sqrt(w.random.nextDouble());
            Vec3d tangent=u.multiply(Math.cos(theta)).add(v.multiply(Math.sin(theta)));
            Vec3d p=contact.add(n.multiply(.07)).add(tangent.multiply(r));
            Vec3d vel=n.multiply(.035+w.random.nextDouble()*.065).add(tangent.multiply(.035)).add(0,.026,0);
            w.addParticle(net.minecraft.particle.ParticleTypes.CLOUD,true,p.x,p.y,p.z,vel.x,vel.y,vel.z);
        }
    }
    static void scatter(ClientWorld w,Vec3d center,double r,Vec3d hit,int seed){scatter(w,center,r,hit,seed,null,null,-1);}
    static void shatter(ClientWorld w,Vec3d center,double r,Vec3d hit,int seed,Cracks released,Hands hands,int casterId){
        scatter(w,center,r,hit,seed,released,hands,casterId);
    }
    private static void scatter(ClientWorld w,Vec3d center,double r,Vec3d hit,int seed,Cracks released,Hands hands,int casterId){
        boolean shatter=hands!=null;
        var client=MinecraftClient.getInstance();var eye=client.gameRenderer.getCamera().getPos();
        if(eye.squaredDistanceTo(center)>75*75)return;
        var mode=client.options.getParticles().getValue();int count=shatter?(mode==ParticlesMode.ALL?46:mode==ParticlesMode.DECREASED?27:13):(mode==ParticlesMode.ALL?6:3);
        Random rng=new Random(seed);Vec3d axis=hit.subtract(center).normalize();if(axis.lengthSquared()<.1)axis=new Vec3d(0,1,0);
        Vec3d u=side(axis),v=axis.crossProduct(u);
        if(shatter){
            boolean gentle=client.options.getHideLightningFlashes().getValue();
            int rays=gentle?8:mode==ParticlesMode.ALL?20:12;
            var directions=new Vec3d[rays];
            double spin=rng.nextDouble()*TAU;
            for(int i=0;i<rays;i++){
                double y=(i+.5)/rays,theta=spin+i*2.39996323;
                double h=Math.sqrt(1-y*y);
                directions[i]=new Vec3d(h*Math.cos(theta),y,h*Math.sin(theta));
            }
            if(bursts.size()>=4)bursts.remove(0);
            bursts.add(new Burst(casterId,center,r,w.getTime(),directions,gentle,gentle?0:exposure(client,w,eye,hands.focus,r),released,hands));
        }
        for(int i=0;i<count;i++){
            Vec3d n;
            if(!shatter||i<count/4){
                double a=rng.nextDouble()*TAU,k=rng.nextDouble()*(shatter?.55:.18);
                n=axis.add(u.multiply(k*Math.cos(a))).add(v.multiply(k*Math.sin(a))).normalize();
            }else{
                double y=(i-count/4.+rng.nextDouble())/(count-count/4),a=i*2.39996323+rng.nextDouble()*.43;
                double h=Math.sqrt(1-y*y);n=new Vec3d(h*Math.cos(a),y,h*Math.sin(a));
            }
            Vec3d at=center.add(n.multiply(r+.08));var bp=BlockPos.ofFloored(at);
            if(!w.isChunkLoaded(bp)||!w.getBlockState(bp).getCollisionShape(w,bp).isEmpty())continue;
            if(shards.size()==CAP)shards.remove(0);
            shards.add(new Shard(at,n,shatter?.52+.77*rng.nextDouble():.13+.2*rng.nextDouble(),rng,shatter));
        }
    }
    static void tick(ClientWorld w){
        long now=w.getTime();bursts.removeIf(b->now-b.tick>BURST_TICKS);
        int notes=0;var camera=MinecraftClient.getInstance().getCameraEntity();
        for(int i=shards.size()-1;i>=0;i--){
            Shard s=shards.get(i);if(++s.age>s.life){shards.remove(i);continue;}
            s.prev=s.pos;if(s.grounded)continue;
            s.vel=s.vel.multiply(.98).add(0,-.045,0);
            Vec3d to=s.pos.add(s.vel);
            if(camera!=null && s.vel.y<0 && !w.getBlockState(BlockPos.ofFloored(to)).isAir()){
                var hit=w.raycast(new RaycastContext(s.pos,to,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,camera));
                if(hit.getType()==HitResult.Type.BLOCK){s.pos=hit.getPos().add(0,.035,0);s.grounded=true;s.age=Math.max(s.age,s.life-6);
                    if(notes<1&&i%7==0&&camera.squaredDistanceTo(s.pos)<20*20){
                        w.playSound(s.pos.x,s.pos.y,s.pos.z,SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,SoundCategory.HOSTILE,.22f,1.35f+(i%4)*.1f,false);notes++;
                    }
                    continue;
                }
            }
            s.pos=to;
        }
    }
    static void draw(IllusionerCaptainVisuals.Geometry g,Vec3d eye,float delta,double time){
        for(var burst:bursts)if(g.visible(burst.at,burst.radius+28,110))drawBurst(g,burst,time-burst.tick);
        for(var s:shards){
            if(eye.squaredDistanceTo(s.pos)>75*75)continue;
            Vec3d p=s.prev.lerp(s.pos,delta);double rot=s.phase+s.spin*(s.age+delta);
            Vec3d a=s.u.multiply(Math.cos(rot)*s.width).add(s.v.multiply(Math.sin(rot)*s.width));
            Vec3d b=s.u.multiply(-Math.sin(rot)*s.height).add(s.v.multiply(Math.cos(rot)*s.height));
            if(s.grounded){a=new Vec3d(a.x,.015,a.z);b=new Vec3d(b.x,.02,b.z);}
            int alpha=(int)(210*MathHelper.clamp((s.life-s.age-delta)/7,0,1));
            Vec3d left=p.subtract(a),tip=p.add(b),right=p.add(a.multiply(.6)),heel=p.subtract(b.multiply(.49));
            v(g,left,0x3B8879,alpha);v(g,tip,0xEAFFDD,alpha);v(g,right,0xD6B66C,alpha);v(g,heel,0x398573,alpha);
            Vec3d edge=tip.subtract(left).multiply(.10);
            v(g,left,0xFBFFD5,alpha);v(g,tip,0xFBFFD5,alpha);v(g,tip.subtract(a.multiply(.11)),0xD5F9D9,alpha);v(g,left.add(edge),0xD5F9D9,alpha);
        }
        drawExposure(g,eye,time);
    }
    /** One soft ivory flash at detonation, seen in first person, third person and with F1. */
    private static double exposure(MinecraftClient client,ClientWorld world,Vec3d eye,Vec3d center,double radius){
        var camera=client.gameRenderer.getCamera();
        var viewer=camera.getFocusedEntity();
        if(viewer==null)return 0;
        Vec3d delta=center.subtract(eye);
        double distance=delta.length();
        double gain=1-MathHelper.clamp((distance-radius)/(75-radius),0,1);
        if(distance>radius && Vec3d.fromPolar(camera.getPitch(),camera.getYaw()).dotProduct(delta.normalize())<.05)return 0;
        // Test the near side and the upper dome so the light remains visible over a low wall.
        Vec3d near=center.add(eye.subtract(center).normalize().multiply(Math.min(radius,distance)));
        if(distance>radius && !visibleLight(world,viewer,eye,near) && !visibleLight(world,viewer,eye,center.add(0,radius*.85,0)))return 0;
        return .87*Math.sqrt(gain);
    }

    private static boolean visibleLight(ClientWorld w,net.minecraft.entity.Entity viewer,Vec3d eye,Vec3d at){
        return w.raycast(new RaycastContext(eye,at,RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,viewer)).getType()==HitResult.Type.MISS;
    }

    private static void drawExposure(IllusionerCaptainVisuals.Geometry g,Vec3d eye,double time){
        var client=MinecraftClient.getInstance();
        if(client.options.getHideLightningFlashes().getValue())return;
        double strength=0;
        for(var burst:bursts){
            double age=time-burst.tick;
            if(age<4||age>=27||burst.exposure<=0)continue;
            double peak=smooth((age-4)/4)*(1-smooth((age-8)/19));
            // Merge simultaneous detonations by maximum brightness instead of stacking their overlays.
            strength=Math.max(strength,burst.exposure*peak);
        }
        if(strength<.004)return;
        var plane=client.gameRenderer.getCamera().getProjection();
        int high=(int)(255*strength),low=(int)(224*strength);
        v(g,eye.add(plane.getPosition(-2,-2).multiply(3)),0xFFF4DC,low);
        v(g,eye.add(plane.getPosition(2,-2).multiply(3)),0xFFF4DC,low);
        v(g,eye.add(plane.getPosition(2,2).multiply(3)),0xFFFBEA,high);
        v(g,eye.add(plane.getPosition(-2,2).multiply(3)),0xFFFBEA,high);
    }

    /** Release the charged shell into a single flash, an expanding rim, and a long rolling aftershock. */
    private static void drawBurst(IllusionerCaptainVisuals.Geometry g,Burst b,double age){
        if(age<0||age>=BURST_TICKS)return;
        boolean gentle=b.gentle||MinecraftClient.getInstance().options.getHideLightningFlashes().getValue();
        double strength=gentle?.36:1;
        Hands hands=b.hands;
        if(age<5){
            double gather=smooth((age-.75)/4.25),r=.13+.33*smooth(age/4.5);
            // Two physically separate sources for the first frames. The palms meet just in front of the caster.
            for(Vec3d palm:new Vec3d[]{hands.left,hands.right}){
                Vec3d source=palm.lerp(hands.focus,gather);
                luminousBall(g,source,r,gentle?.24:.93,2);
                if(!gentle)glare(g,source,r*1.65,.91);
            }
        }
        if(age>=5 && age<41 && !gentle){
            double spread=MathHelper.clamp((age-5)/8,0,1);
            // One volume takes over from the palms. It crosses the ward in a fraction of a second.
            double shell=.47+(b.radius+6)*(1-Math.pow(1-spread,2))+.055*Math.max(0,age-13);
            double intensity=1-smooth((age-10)/31);
            luminousBall(g,hands.focus,shell,intensity,1);
            if(age<28)glare(g,hands.focus,shell*.95,intensity*(1-smooth((age-10)/18)));
        }
        if(age<10&&b.released!=null)b.released.draw(g,b.at,b.radius,b.tick+age,(1-age/10)*.72);
        // Only release the outer rim and its shafts once the flash reaches the edge of the shield.
        if(age<8)return;
        double f=(age-8)/(BURST_TICKS-8),fade=Math.pow(1-f,.87)*Math.min(1,(age-8)/2);
        double radius=b.radius+24*(1-Math.pow(1-f,2.1));
        // A broad jade skirt and its narrow, hot leading edge travel well beyond the original ward.
        double bend=(gentle?.48:.73)*Math.sin(Math.PI*f);
        wave(g,b.at,radius,Math.max(.22,1.25*(1-f)),.14+f*1.35,bend,0x78F5BC,0xFFE6A1,fade*.74*strength);
        wave(g,b.at,radius+.15,.11+.17*(1-f),.17+f*1.35,bend,0xFFD063,0xFFF3BC,fade*.92*strength);
        wave(g,b.at,b.radius+(radius-b.radius)*.72,.45+.6*(1-f),1.25+3.7*Math.sin(Math.PI*f),-bend*.8,0x67CFAB,0xFCEDAB,fade*.5*strength);
        for(var n:b.rays){
            double light=(.65+.35*n.y)*fade*strength;
            Vec3d at=b.at.add(n.multiply(b.radius*.86+8.5*f));
            double len=(6.2+13.8*Math.sin(f*Math.PI*.85))*(1-.50*f);
            double width=(.65+1.35*(1-f))*(gentle?.62:1);
            Vec3d side=side(n);
            fan(g,at,n,side,len,width*.62,width*1.38,0xF5FFC0,0x9DE5AC,light*.87);
            fan(g,at,n,n.crossProduct(side),len*.96,width*.38,width*.85,0xFFF7CB,0xFFE0A1,light*.95);
        }
    }
    private static double smooth(double t){t=MathHelper.clamp(t,0,1);return t*t*(3-2*t);}
    /** A white core surrounded by amber-gold at grazing angles. Reuse the precomputed sphere mesh. */
    private static void luminousBall(IllusionerCaptainVisuals.Geometry g,Vec3d at,double radius,double intensity,int step){
        if(intensity<=.003)return;
        Vec3d eye=g.eye().subtract(at);double distance=eye.length();
        for(int j=0;j<BANDS;j+=step)for(int i=0;i<COLS;i+=step){
            int k=j*(COLS+1)+i,m=k+(COLS+1)*step;
            double facing=distance>.001?Math.abs(eye.dotProduct(SPHERE[k])/distance):1;
            double edge=1-facing;
            int alpha=(int)(intensity*(141+81*facing));
            int tint=edge>.87?0xFFD379:edge>.63?0xFFEBAB:0xFFFFE9;
            normalVertex(g,at,SPHERE[k],radius,tint,alpha);normalVertex(g,at,SPHERE[k+step],radius,tint,alpha);
            normalVertex(g,at,SPHERE[m+step],radius,tint,alpha);normalVertex(g,at,SPHERE[m],radius,tint,alpha);
        }
    }
    /** Soft glare around a world-space light source, with one horizontal pair of lens streaks. */
    private static void glare(IllusionerCaptainVisuals.Geometry g,Vec3d at,double r,double a){
        Vec3d view=g.eye().subtract(at).normalize();
        if(view.lengthSquared()<.1)return;
        Vec3d right=side(view),up=view.crossProduct(right).normalize();
        for(int i=0;i<32;i++){
            double t=i*TAU/32,n=(i+1)*TAU/32;
            Vec3d p=right.multiply(Math.cos(t)*r).add(up.multiply(Math.sin(t)*r));
            Vec3d q=right.multiply(Math.cos(n)*r).add(up.multiply(Math.sin(n)*r));
            v(g,at,0xFFFEF2,(int)(253*a));v(g,at.add(p.multiply(.22)),0xFFF9D1,(int)(243*a));
            v(g,at.add(q.multiply(.22)),0xFFF9D1,(int)(243*a));v(g,at,0xFFFEF2,(int)(253*a));
            v(g,at.add(p.multiply(.22)),0xFFF9D1,(int)(243*a));v(g,at.add(p),0xFFCD76,0);
            v(g,at.add(q),0xFFCD76,0);v(g,at.add(q.multiply(.22)),0xFFF9D1,(int)(243*a));
        }
        for(int sign:new int[]{-1,1}){
            v(g,at,0xFFFFF1,(int)(245*a));v(g,at.add(up.multiply(.55)).add(right.multiply(sign*r*.35)),0xFFF4A2,(int)(135*a));
            v(g,at.add(right.multiply(sign*r*2.35)),0xFFD179,0);v(g,at.subtract(up.multiply(.55)).add(right.multiply(sign*r*.35)),0xFFF4A2,(int)(135*a));
        }
    }
    private static void wave(IllusionerCaptainVisuals.Geometry g,Vec3d at,double radius,double width,double height,
                             double bend,int inner,int outer,double opacity){
        int alpha=(int)(Math.min(1,opacity)*210);
        if(alpha<2)return;
        for(int i=0;i<COLS;i++){
            int k=(BANDS/2)*(COLS+1)+i;
            var n=SPHERE[k];var m=SPHERE[k+1];
            double y=at.y+height+bend*(.6*n.x+.4*n.z),z=at.y+height+bend*(.6*m.x+.4*m.z);
            g.vertex(at.x+n.x*(radius-width),y-.12,at.z+n.z*(radius-width),inner,0);
            g.vertex(at.x+n.x*radius,y,at.z+n.z*radius,outer,alpha);
            g.vertex(at.x+m.x*radius,z,at.z+m.z*radius,outer,alpha);
            g.vertex(at.x+m.x*(radius-width),z-.12,at.z+m.z*(radius-width),inner,0);
        }
    }
    private static void normalVertex(IllusionerCaptainVisuals.Geometry g,Vec3d o,Vec3d n,double radius,int tint,int alpha){
        g.vertex(o.x+n.x*radius,o.y+n.y*radius,o.z+n.z*radius,tint,alpha);
    }
    private static Vec3d side(Vec3d n){return (Math.abs(n.y)<.8?new Vec3d(0,1,0):new Vec3d(1,0,0)).crossProduct(n).normalize();}
    private static void v(IllusionerCaptainVisuals.Geometry g,Vec3d p,int color,int alpha){g.vertex(p.x,p.y,p.z,color,alpha);}
    private WardGlass(){}
}
