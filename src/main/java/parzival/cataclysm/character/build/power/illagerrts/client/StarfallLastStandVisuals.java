package parzival.cataclysm.character.build.power.illagerrts.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import parzival.cataclysm.compat.IrisCompat;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals.Geometry;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallBeamRelease;
import static parzival.cataclysm.character.build.power.illagerrts.raid.StarfallLastStand.*;

/** Client-only choreography. Ray endpoints and impact timing come from the same cast that deals damage. */
public final class StarfallLastStandVisuals {
    private static final RenderPhase DOMAIN_DEPTH = RenderPhase.LEQUAL_DEPTH_TEST;
    private static final Vec3d UP = new Vec3d(0,1,0);
    private static final int TAIL=12, MAX_MESHES=3;
    private static final Map<Integer,Cast> casts = new HashMap<>();
    private static final ArrayList<Cast> visible = new ArrayList<>();
    private static final StarfallFinaleSigils sigils = new StarfallFinaleSigils();
    private static ClientWorld activeWorld;

    private static final class Cast {
        final Vec3d center;
        final Vec3d[] mouths = new Vec3d[PORTALS], hits = new Vec3d[PORTALS];
        final int[] fired = new int[PORTALS];
        boolean dustStarted;
        long started;
        StarfallDomainSurface surface;
        Cast(Vec3d center,long start) {
            this.center=center; started=start;
            for(int i=0;i<PORTALS;i++) { mouths[i]=aperture(center,i); fired[i]=-100; }
        }
        void close(){ if (surface!=null) {surface.close();surface=null;} }
        double radius(double age) {
            return groundRadius(age)*smooth((DEATH+TAIL-age)/TAIL);
        }
    }

    private StarfallLastStandVisuals(){}
    private static Vec3d vector(PacketByteBuf buf){return new Vec3d(buf.readDouble(),buf.readDouble(),buf.readDouble());}
    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(parzival.cataclysm.character.build.power.illagerrts.raid.CaptainWinds.COUNTER_IMPACT_PACKET,(client,handler,buf,sender)->{
            Vec3d impact=vector(buf);
            client.execute(()->{
                if(client.world!=null && client.getNetworkHandler()==handler)
                    CaptainBlastDust.start(client.world,impact,CaptainBlastDust.Style.COUNTER_CLASH);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(STATE_PACKET,(client,handler,buf,sender)->{
            int id=buf.readVarInt(),age=buf.readVarInt(); Vec3d center=vector(buf);
            client.execute(()->{
                ClientWorld world=client.world;
                if(world==null||client.getNetworkHandler()!=handler)return;
                setWorld(world);
                var old=casts.get(id);
                if(age<0){if(old!=null)remove(id);return;}
                if(age>DEATH+TAIL)return;
                long start=world.getTime()-age;
                // A captain can perform this attack only once. A delayed tracking snapshot must
                // never rewind the cast, restart its sound, or discard the surveyed terrain.
                if(old!=null && old.center.squaredDistanceTo(center)<.01){
                    old.started=Math.min(old.started,start);
                    return;
                }
                if(old!=null)remove(id);
                var fresh=new Cast(center,start);
                casts.put(id,fresh);
                if(age<=3)StarfallMoments.lastStandBegins(center);// Sorcery's strokes (2026-12-08)
                StarfallFinaleAudio.start(center,()->casts.get(id)==fresh ? (int)age(id,world,0) : -1);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SHOT_PACKET,(client,handler,buf,sender)->{
            int id=buf.readVarInt(),slot=buf.readVarInt(),shotAge=buf.readVarInt();Vec3d aim=vector(buf);
            client.execute(()->{
                var cast=casts.get(id);
                if(client.getNetworkHandler()!=handler||activeWorld!=client.world||cast==null||slot<0||slot>=PORTALS||shotAge<=cast.fired[slot])return;
                cast.hits[slot]=aim;
                cast.fired[slot]=shotAge;
                boolean loud=((shotAge-BARRAGE)/2)%4==0;
                if(loud)StarfallFinaleAudio.shot(cast.mouths[slot],slot);
                StarfallMoments.lastStandShot(cast.mouths[slot],aim,loud);
            });
        });
        // A spectator can see the sky column beyond vanilla entity tracking distance. Keep
        // the stationary world effect until server cancellation, world change, or its short tail.
        ClientTickEvents.END_WORLD_TICK.register(StarfallLastStandVisuals::tick);
        WorldRenderEvents.BEFORE_ENTITIES.register(StarfallLastStandVisuals::portal);
    }
    public static double age(int id,ClientWorld world,float delta){
        if(world==null||world!=activeWorld)return -1;
        var cast=casts.get(id);
        return cast==null?-1:Math.max(0,world.getTime()-cast.started+delta);
    }
    static void setWorld(ClientWorld world){
        if(world==activeWorld)return;
        casts.values().forEach(Cast::close); casts.clear(); visible.clear(); sigils.reset(); activeWorld=world;
    }
    private static void remove(int id){
        var cast=casts.remove(id);
        if(cast!=null){visible.remove(cast);cast.close();}
    }
    static boolean active(){return !visible.isEmpty();}
    static int surfaceCount(){return visible.size();}
    static void blockChanged(ClientWorld world,BlockPos pos){
        if(world==activeWorld) for(var cast:visible)if(cast.surface!=null)cast.surface.blockChanged(pos);
    }
    static void chunkChanged(ClientWorld world,int x,int z){
        if(world==activeWorld) for(var cast:visible)if(cast.surface!=null)cast.surface.chunkChanged(x,z);
    }
    private static double distanceToColumnSquared(Vec3d eye,Cast cast) {
        double dy=eye.y-cast.center.y;
        dy-=MathHelper.clamp(dy,0,SKY_HEIGHT);
        double dx=eye.x-cast.center.x,dz=eye.z-cast.center.z;
        return dx*dx+dy*dy+dz*dz;
    }
    private static void tick(ClientWorld world){
        setWorld(world);
        visible.clear();
        if(casts.isEmpty())return;
        casts.values().removeIf(c->{if(world.getTime()-c.started<=DEATH+TAIL)return false;c.close();return true;});
        Vec3d eye=MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        for(var c:casts.values())if(distanceToColumnSquared(eye,c)<160*160)visible.add(c);
        if(visible.size()>MAX_MESHES){
            visible.sort(Comparator.comparingDouble(c->distanceToColumnSquared(eye,c)));
            visible.subList(MAX_MESHES,visible.size()).clear();
        }
        int simultaneous=visible.size()+IllusionerCaptainVisuals.domainCount();
        for(var c:casts.values()){
            if(!visible.contains(c)){c.close();continue;}
            if(c.surface==null)c.surface=new StarfallDomainSurface(c.center,true);
            c.surface.tick(world,simultaneous);
            int elapsed = (int)(world.getTime() - c.started - IMPACT);
            if (!c.dustStarted && elapsed >= 0 && eye.squaredDistanceTo(c.center)<100*100) {
                c.dustStarted=true;
                if (elapsed<DEATH-IMPACT) CaptainBlastDust.start(world,c.center,CaptainBlastDust.Style.STARFALL,elapsed);
            }
        }
    }

    private static void portal(WorldRenderContext ctx){
        if(ctx.world()!=activeWorld||visible.isEmpty()||IrisCompat.renderingShadowPass())return;
        double time=ctx.world().getTime()+ctx.tickDelta();
        var shader=RenderSystem.getShader(); int texture=RenderSystem.getShaderTexture(0);
        Matrix4f view=null;
        try{
            for(var c:visible){
                float r=(float)c.radius(time-c.started);
                if(r<.1F||!c.surface.visible(ctx.frustum()))continue;
                if(view==null){
                    view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(ctx.matrixStack().peek().getPositionMatrix());
                    DOMAIN_DEPTH.startDrawing();StarfallDomainMaterial.bind();
                }
                c.surface.drawPortal(view,ctx.projectionMatrix(),ctx.camera().getPos(),r,0,0);
            }
        }finally{
            if(view!=null){
                VertexBuffer.unbind();DOMAIN_DEPTH.endDrawing();StarfallDomainMaterial.unbind();
                RenderSystem.setShaderTexture(0,texture);if(shader!=null)RenderSystem.setShader(()->shader);
            }
        }
    }
    static void draw(Geometry g,double time){
        sigils.reset();
        boolean gentle=MinecraftClient.getInstance().options.getHideLightningFlashes().getValue();
        for(var c:visible){
            double t=time-c.started, r=c.radius(t);
            if(t<0||r<.1||!g.visible(c.center.add(0,SKY_HEIGHT*.5,0),Math.max(RADIUS,SKY_HEIGHT*.5)+12,228))continue;
            float fade=(float)smooth((DEATH+TAIL-t)/20);
            c.surface.drawCircles(g,60+t,r,0,0,fade);
            if(r>3){
                double glyphRadius=Math.max(.2,r-2.9);
                sigils.ground(c.surface,c.center,glyphRadius,Math.min(1.85,r*.105),t*.0018,fade);
            }
            if(t<STACK+7) for(int i=0;i<PORTALS;i++)mouth(g,c,i,t,gentle);
            if(t>=STACK)spine(g,c,t,gentle);
        }
    }
    static void drawLetters(VertexConsumerProvider.Immediate consumers,Matrix4f matrix,Vec3d eye){
        sigils.draw(consumers,matrix,eye);
    }
    private static void mouth(Geometry g,Cast c,int slot,double t,boolean gentle){
        Vec3d from=c.mouths[slot], hit=c.hits[slot];
        double since=t-c.fired[slot];
        double opened=smooth((t-8-(slot*7%25))/9);
        float envelope=(float)(opened*smooth((STACK+6-t)/10));
        if(envelope<.01F)return;
        boolean ray=hit!=null && since>=0 && since<8;
        Vec3d aim=ray?hit:c.center.add(0,1,0);
        Vec3d normal=aim.subtract(from).normalize();
        double wind=0;
        for(int next=Math.max(BARRAGE,((int)Math.ceil(t/2))*2); next<STACK && next<t+9; next+=2)
            if(shotSlot(next)==slot){wind=1-(next-t)/9;break;}
        if(g.visible(from,4,125)){
            float alpha=envelope*(float)(.57+.24*wind+(ray?.18*(1-since/8):0));
            double r=(1.68+.46*wind+(ray?.42*(1-since/8):0))*opened;
            sigils.seal(g,from,normal,r,t*((slot&1)==0?.018:-.018)+slot*.73,
                    slot%3==0?0xB7A6FF:0x91DCFF,alpha,16);
            if(wind>.05)g.ring(from,normal,r*(.25+.68*(1-wind)),.034,.76F*envelope);
        }
        if(ray && g.visible(from.lerp(hit,.5),from.distanceTo(hit)*.5+2,138)){
            float f=(float)(envelope*smooth((8-since)/5));
            if(gentle)f*=.54F;
            else if(since>3)f*=((int)(since*1.65+slot)%4==0?.23F:.9F);
            // Broad cobalt aura, narrow white centre. As the gate switches off the tail unthreads.
            double width=(.072+.035*smooth((4-since)/3))*(.45+.55*f);
            Vec3d start=from.lerp(hit,since>5?.62*smooth((since-5)/3):0);
            g.glow(start,hit,width*1.9,f*.57F);g.glow(start,hit,width*.68,f);
            if(g.visible(hit,2,100)){
                g.ring(hit,normal,.12+.90*smooth(since/6),.036,f*.7F);
                if(!gentle&&since<3)StarfallArmory.flash(g,hit,.24+.19*(1-since/3),f*.85F);
            }
        }
    }
    // Eleven lenses climb the whole shaft. Widths deliberately alternate, like an optical stack.
    private static final double[] HEIGHT={.075,.137,.210,.30,.39,.49,.59,.69,.79,.90,1};
    // Every lens frames the 54-block column, with even the broad crown inside the larger ground seal.
    private static final double[] WIDTH={1.04,1.15,1.03,1.21,1.08,1.27,1.12,1.31,1.17,1.37,1.44};
    private static void spine(Geometry g,Cast c,double t,boolean gentle){
        final double pilotStarts=IMPACT-22, darkStarts=DEATH-43;
        double charge=smooth((t-STACK)/(IMPACT-STACK));
        Vec3d top=c.center.add(0,SKY_HEIGHT,0);
        for(int i=0;i<HEIGHT.length;i++){
            double openAt=STACK+i*(IMPACT-STACK-38.)/(HEIGHT.length-1);
            double q=smooth((t-openAt)/15);
            if(q<.015)continue;
            double remaining=StarfallBeamRelease.lens(t,HEIGHT[i]), closed=1-remaining;
            if(remaining<.012)continue;
            Vec3d p=c.center.add(0,HEIGHT[i]*SKY_HEIGHT-(1-q)*4.4-closed*1.65,0);
            double r0=FINISH_RADIUS*WIDTH[i], r=r0*q*(1-.64*closed);
            if(!g.visible(p,r0+2,208))continue;
            double angle=t*((i&1)==0?.0087:-.012)+i*1.07 + (i%2==0?1:-1)*closed*.80;
            // Pilot light briefly turns each lens white as it passes, without a screen-space flash.
            double passAt=pilotStarts+(IMPACT-pilotStarts)*Math.acos(2*HEIGHT[i]-1)/Math.PI;
            float crossing=(float)Math.max(0,1-Math.abs(t-passAt)/4);
            float a=(float)(q*remaining)*(gentle?.58F:(.71F+.20F*crossing));
            sigils.seal(g,p,UP,r,angle,(i&1)==0?0xA6ECFF:0xC4A5FF,a,32);
            if(q<1.0)g.ring(p,UP,r0*(1.15-.15*q),.033+.04*(1-q),(float)(1-q)*.63F);
            if(crossing>.02)g.ring(p,UP,r*.53,.11, crossing*(gentle?.28F:.75F));
        }
        // The ground boundary traces the same radius used for server damage, including stepped terrain.
        if(g.visible(c.center,FINISH_RADIUS+2,176)){
            float line=(float)(charge*(1-smooth((t-darkStarts)/(DEATH-darkStarts))));
            if(line>.01F)footprint(g,c,line*(gentle?.48F:.82F));
        }
        if(t>IMPACT-33 && t<IMPACT+7 && g.visible(top,FINISH_RADIUS*1.48,208)){
            double q=smooth((t-(IMPACT-33))/14)*smooth((IMPACT+7-t)/8);
            float a=(float)q*(gentle?.42F:.82F);
            // The converging cross-lens at the crown foreshadows the descending ray.
            for(int i=0;i<2;i++){
                double phase=.028*t+i*Math.PI*.5;
                g.ring(top,new Vec3d(Math.cos(phase),.24,Math.sin(phase)).normalize(),
                        FINISH_RADIUS*(.12+.32*q),.085+.065*q,a);
            }
            if(!gentle)StarfallArmory.flash(g,top,1.6+3*q,a*.78F);
        }
        if(t<pilotStarts)return;
        double descent=MathHelper.clamp((t-pilotStarts)/(IMPACT-pilotStarts),0,1);
        double travel=.5-.5*Math.cos(Math.PI*descent), fall=SKY_HEIGHT*(1-travel);
        Vec3d tip=c.center.add(0,fall+.14,0);
        double blast=smooth((t-(IMPACT-4))/4);
        float strength=(float)StarfallBeamRelease.brightness(t);
        double width=StarfallBeamRelease.radiusScale(t);
        if(strength>.001F && width>0 && g.visible(c.center.add(0,SKY_HEIGHT*.5,0),SKY_HEIGHT*.5+12,223)){
            double pulse=smooth((t-IMPACT)/8)*(.5+.5*Math.sin(Math.min(t,darkStarts)*.165));
            double r=FINISH_RADIUS*(.025+.975*blast)*width;
            // Initially all three intervals touch. Merge them so there is only one solid shaft,
            // with no internal caps or seams until an actual hole opens.
            for(int part=0;part<3;){
                int first=part++;
                double lo=StarfallBeamRelease.partLow(t,first),hi=StarfallBeamRelease.partHigh(t,first);
                float segmentLight=(float)StarfallBeamRelease.partBrightness(t,first);
                if(hi<=lo || segmentLight<=.001F)continue;
                // Keep touching sections seamless while their brightness matches. The thin
                // remnant can lose one section while its neighbours are still visible.
                while(part<3 && StarfallBeamRelease.partLow(t,part)<=hi
                        && (float)StarfallBeamRelease.partBrightness(t,part)==segmentLight){
                    hi=Math.max(hi,StarfallBeamRelease.partHigh(t,part++));
                }
                double gapBelow=lo-(first==0?0:StarfallBeamRelease.partHigh(t,first-1));
                double gapAbove=(part==3?1:StarfallBeamRelease.partLow(t,part))-hi;
                shaft(g,tip,top,t,lo,hi,r,pulse,blast,segmentLight,gentle,gapBelow,gapAbove);
            }
            if(descent<1) {
                g.ring(tip,UP,.85+2.85*travel,.06, strength*(gentle?.43F:.82F));
                if(!gentle)StarfallArmory.flash(g,tip,.86+1.23*travel,strength*.76F);
            }
        }
        for(int i=0;i<4;i++){
            double q=(t-IMPACT-i*6)/26;
            if(q<=0||q>=1)continue;
            double radius=FINISH_RADIUS+q*(RADIUS-FINISH_RADIUS)*(i==0?1.06:.86);
            Vec3d foot=c.center.add(0,.38+q*.5,0);
            g.ring(foot,UP,radius,.06+.145*(1-q),(float)(1-q)*(gentle?.38F:.77F));
        }
    }
    /** A single surviving piece, clipped from the same world-space helix and cylinder as its neighbours. */
    private static void shaft(Geometry g,Vec3d tip,Vec3d top,double t,double lo,double hi,double r,
                              double pulse,double blast,float strength,boolean gentle,double gapBelow,double gapAbove){
        Vec3d bottom=tip.lerp(top,lo),upper=tip.lerp(top,hi);
        double height=upper.y-bottom.y;
        if(height<.03||r<.018)return;
        // Erode *into* each surviving face. No rim, cap or filament should span the missing space.
        double lip=Math.min(Math.min(height*.18,r*.16),2.3);
        double chipLo=lip*smooth(gapBelow*SKY_HEIGHT/4),chipHi=lip*smooth(gapAbove*SKY_HEIGHT/4);
        column(g,upper,bottom,r*(1.045+.018*pulse),0x3737E7,strength*(gentle?.075F:.16F),t*.017,chipLo,chipHi);
        column(g,upper,bottom,r,0x489DFF,strength*(gentle?.18F:.41F),-t*.022,chipLo,chipHi);
        column(g,upper,bottom,r*(.66+.055*pulse),0xBFF4FF,strength*(gentle?.25F:.59F),t*.025,chipLo,chipHi);
        column(g,upper,bottom,r*.37,0xF5FDFF,strength*(gentle?.33F:.73F),0,chipLo,chipHi);
        if(blast<=.02)return;
        float foot=(float)(1-smooth(gapBelow*SKY_HEIGHT/4)),crown=(float)(1-smooth(gapAbove*SKY_HEIGHT/4));
        if(foot>.01F)rim(g,bottom,r,.034*r,0x3E73FF,foot*strength*(gentle?.32F:.65F));
        if(crown>.01F){
            rim(g,upper,r,.034*r,0x3E73FF,crown*strength*(gentle?.32F:.65F));
            rim(g,upper,r*.977,.012*r,0x9FE6FF,crown*strength*(gentle?.39F:.8F));
        }
        // Keep the winding angle in full-beam coordinates. Each gap cuts a continuous wire
        // without restarting its phase or drawing a chord between disconnected sections.
        double total=top.y-tip.y,from=lo+chipLo/total,to=hi-chipHi/total;
        int steps=Math.max(1,(int)Math.ceil((to-from)*16));
        double wireRadius=r*.995,wireWidth=Math.min(.070+.065*blast,.08*r);
        for(int i=0;i<6;i++){
            double a=t*.033+i*Math.PI/3,b=a+from*3.84;
            Vec3d last=tip.lerp(top,from).add(Math.cos(b)*wireRadius,0,Math.sin(b)*wireRadius);
            for(int j=1;j<=steps;j++){
                double u=from+(to-from)*j/steps;
                b=a+u*3.84;
                Vec3d next=tip.lerp(top,u).add(Math.cos(b)*wireRadius,0,Math.sin(b)*wireRadius);
                g.glow(last,next,wireWidth,strength*.64F);
                last=next;
            }
        }
        for(int i=0;i<3;i++){
            double v=(t-IMPACT-i*14)/44;
            if(v<0)continue;
            v-=Math.floor(v);
            double u=1-v;
            if(u<=from || u>=to)continue;
            float a=(float)(Math.sin(Math.PI*v)*strength)*(gentle?.30F:.58F);
            g.ring(tip.lerp(top,u),UP,r*(1.012+.019*Math.sin(Math.PI*v)),Math.min(.12,r*.05),a);
        }
    }

    private static final int CIRCLE=64;
    private static final double[] X=new double[CIRCLE+1],Z=new double[CIRCLE+1],
            LOW_EDGE=new double[CIRCLE+1],HIGH_EDGE=new double[CIRCLE+1];
    static{
        for(int i=0;i<=CIRCLE;i++){
            double a=(i%CIRCLE)*(2*Math.PI/CIRCLE);X[i]=Math.cos(a);Z[i]=Math.sin(a);
            LOW_EDGE[i]=.5+.32*Math.sin(3*a)+.18*Math.sin(7*a+.45);
            HIGH_EDGE[i]=.5+.30*Math.sin(4*a+1.2)+.20*Math.cos(9*a);
        }
    }
    private static void footprint(Geometry g,Cast c,float a){
        double r=FINISH_RADIUS,x=c.center.x+r,z=c.center.z,y=c.surface.height(x,z)+.16;
        for(int i=1;i<=CIRCLE;i++){
            double bx=c.center.x+r*X[i],bz=c.center.z+r*Z[i],by=c.surface.height(bx,bz)+.16;
            if(Math.abs(by-y)<1.55){
                double nx=(X[i-1]+X[i])*.5,nz=(Z[i-1]+Z[i])*.5;
                g.strip(x,y,z,bx,by,bz,nx*.32,0,nz*.32,0x434DFD,a*.57F);
                g.strip(x,y+.005,z,bx,by+.005,bz,nx*.083,0,nz*.083,0xACEDFF,a);
            }
            x=bx;z=bz;y=by;
        }
    }
    private static void rim(Geometry g,Vec3d at,double r,double width,int rgb,float opacity){
        int alpha=(int)(255*opacity);
        // In tiles on the ground (2026-12-08: "pixelate it, also with the floor").
        for(int i=1;i<=CIRCLE;i++){
            double nx=(X[i-1]+X[i])*.5,nz=(Z[i-1]+Z[i])*.5,n=Math.sqrt(nx*nx+nz*nz);
            if(n<1e-6)continue;
            g.tiles(at.x+X[i-1]*r,at.y,at.z+Z[i-1]*r,at.x+X[i]*r,at.y,at.z+Z[i]*r,nx/n,nz/n,-width,0,-width,0,rgb,alpha);
        }
    }
    private static void column(Geometry g,Vec3d top,Vec3d bottom,double r,int rgb,float alpha,
                               double twist,double chipLo,double chipHi){
        if(top.y-bottom.y<.03||alpha<.004F)return;
        int step=r>12?1:2,opacity=(int)(255*alpha);
        double cos=Math.cos(twist)*r,sin=Math.sin(twist)*r;
        double ax=cos,az=sin,ay=bottom.y+chipLo*LOW_EDGE[0],ty=top.y-chipHi*HIGH_EDGE[0];
        for(int i=step;i<=CIRCLE;i+=step){
            double bx=cos*X[i]-sin*Z[i],bz=sin*X[i]+cos*Z[i];
            double by=bottom.y+chipLo*LOW_EDGE[i],uy=top.y-chipHi*HIGH_EDGE[i];
            g.vertex(bottom.x+ax,ay,bottom.z+az,rgb,opacity);g.vertex(bottom.x+bx,by,bottom.z+bz,rgb,opacity);
            g.vertex(top.x+bx,uy,top.z+bz,rgb,opacity);g.vertex(top.x+ax,ty,top.z+az,rgb,opacity);
            // Close real exposed ends, also readable from directly underneath the column.
            g.vertex(bottom.x,bottom.y+chipLo*.53,bottom.z,rgb,opacity);g.vertex(bottom.x+bx,by,bottom.z+bz,rgb,opacity);
            g.vertex(bottom.x+ax,ay,bottom.z+az,rgb,opacity);g.vertex(bottom.x,bottom.y+chipLo*.53,bottom.z,rgb,opacity);
            g.vertex(top.x,top.y-chipHi*.47,top.z,rgb,opacity);g.vertex(top.x+ax,ty,top.z+az,rgb,opacity);
            g.vertex(top.x+bx,uy,top.z+bz,rgb,opacity);g.vertex(top.x,top.y-chipHi*.47,top.z,rgb,opacity);
            ax=bx;az=bz;ay=by;ty=uy;
        }
    }
    private static double smooth(double v){v=MathHelper.clamp(v,0,1);return v*v*(3-2*v);}
}
