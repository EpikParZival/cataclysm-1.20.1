package parzival.cataclysm.character.build.power.illagerrts.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.*;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryStrokes;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryVisuals;

/**
 * The anchored ward shell, the rings at its points of entry and the second-phase totem sigil. The glass, its cracks'
 * light, its burst and its shards are drawn in pixels (2026-12-08: "Yes make it pixilated too"): through the
 * {@code ward_glass} shader in blocks of the screen as the roar's glass is, the cracks and shards in pixels of the world
 * ({@link WardGlass}). Under a shader pack, the shell in flat facets.
 */
final class DuskbinderWardVisuals {
    private static final double TAU=Math.PI*2;
    private static final int OPEN=0, ENTRY=1, CLOSE=2, PHASE=3, TOTEM_BROKEN=4, CRACK=5, SHATTER=6, CROWN_HIT=7, BEAM_RIPPLE=8, PROJECTILE_RIPPLE=9;
    private static final int N=48, ROWS=16;
    private static final float[] X=new float[(ROWS+1)*(N+1)],Y=X.clone(),Z=X.clone();
    private static final int JADE=0x40E6A1,GREEN=0x298B62,GOLD=0xFCC359,IVORY=0xFFF0B0;
    private static final LinkedHashMap<Integer,Ward> wards=new LinkedHashMap<>();
    private static ClientWorld world;
    /** The shell's brightness at each of its points this frame, when its pixels' shader shades it between them. */
    private static final int[] SHADE=new int[(ROWS+1)*(N+1)];
    private static ShaderProgram pixels;
    private static final RenderLayer NORMAL=shellLayer(false),IRIS=shellLayer(true);
    static {
        for(int j=0;j<=ROWS;j++)for(int i=0;i<=N;i++){
            int k=j*(N+1)+i;double a=TAU*i/N, lat=Math.PI*j/ROWS-Math.PI/2;
            X[k]=(float)(Math.cos(lat)*Math.cos(a));Y[k]=(float)Math.sin(lat);Z[k]=(float)(Math.cos(lat)*Math.sin(a));
        }
    }
    private static RenderLayer shellLayer(boolean iris){
        var phases=RenderLayer.MultiPhaseParameters.builder().program(iris?RenderPhase.EYES_PROGRAM
                        :new RenderPhase.ShaderProgram(()->pixels!=null?pixels:GameRenderer.getRenderTypeLightningProgram()))
                .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY).cull(RenderPhase.DISABLE_CULLING).writeMaskState(RenderPhase.COLOR_MASK);
        if(iris)phases.texture(new RenderPhase.Texture(new Identifier("minecraft","textures/misc/white.png"),false,false)).lightmap(RenderPhase.ENABLE_LIGHTMAP);
        return RenderLayer.of("cataclysm_dusk_ward"+(iris?"_iris":""),iris?VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL:VertexFormats.POSITION_COLOR,
                VertexFormat.DrawMode.QUADS,65536,false,false,phases.build(false));
    }
    private record Contact(Vec3d normal,Vec3d u,Vec3d v,long tick,boolean beam,boolean projectile){}
    private static final class Ward {
        final int id; final long opened; Vec3d center,packetCenter;
        final ArrayList<Contact> contacts=new ArrayList<>(16);
        long end,transition=Long.MIN_VALUE/2,closed=Long.MAX_VALUE/2;
        long defendingSince=-1000, lastBeam=-1000;
        int attackers;
        double defence(double t){return smooth((t-defendingSince+1)/4)*smooth((lastBeam+27-t)/6);}
        float radius; boolean phaseTwo, totemBroken; WardGlass.Cracks cracks; java.util.List<Vec3d> roots=java.util.List.of();
        Ward(int id,Vec3d c,long at){this.id=id;center=packetCenter=c;opened=at;}
        void follow(float delta){
            center=closed>world.getTime() && world.getEntityById(id) instanceof EvokerEntity ev && ev.isAlive()
                    ? ev.getLerpedPos(delta).add(0,Duskbinder.WARD_CENTER_HEIGHT,0) : packetCenter;
        }
        double opacity(double time){return smooth((time-opened+1)/7)*smooth((Math.min(end+5,closed+5)-time)/5);}
    }
    private DuskbinderWardVisuals(){}
    private static double smooth(double v){v=MathHelper.clamp(v,0,1);return v*v*(3-2*v);}
    private static Vec3d read(PacketByteBuf b){return new Vec3d(b.readDouble(),b.readDouble(),b.readDouble());}
    static void init(){
        CoreShaderRegistrationCallback.EVENT.register(context->{
            pixels=null;
            try{context.register(new Identifier(Cataclysm.MOD_ID,"ward_glass"),VertexFormats.POSITION_COLOR,program->pixels=program);}
            catch(IOException failed){Cataclysm.LOGGER.warn("Could not load the ward's pixel glass. Drawing it smooth.",failed);}
        });
        CaptainBlastDust.init();
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{world=null;wards.clear();WardGlass.clear();WardCrownBreak.clear();});
        ClientPlayNetworking.registerGlobalReceiver(Duskbinder.WARD_FX,(c,h,b,s)->{
            int kind=b.readUnsignedByte(),id=b.readVarInt();boolean second=b.readBoolean();Vec3d center=read(b);
            float r=b.readFloat();long opened=b.readLong(),end=b.readLong();Vec3d contact=read(b);int entrant=b.readVarInt();
            int pressure=kind==CRACK&&b.isReadable()?b.readVarInt():-1;
            float yaw=kind==SHATTER&&b.readableBytes()>=8?b.readFloat():0;
            float height=kind==SHATTER&&b.readableBytes()>=4?b.readFloat():1.95F;
            var offsets=new java.util.ArrayList<Vec3d>(4);
            if((kind==CRACK||kind==SHATTER)&&b.isReadable()){
                int n=b.readUnsignedByte();
                if(n>4||b.readableBytes()<12*n)return;
                for(int i=0;i<n;i++)offsets.add(new Vec3d(b.readFloat(),b.readFloat(),b.readFloat()));
            }
            if(offsets.isEmpty()&&entrant>0&&(kind==CRACK||kind==SHATTER))offsets.add(contact.subtract(center));
            c.execute(()->{
                sync(c.world);if(world==null||kind>PROJECTILE_RIPPLE||r<=0||r>32)return;
                long now=world.getTime();
                if(kind==CROWN_HIT){WardCrownBreak.add(id,opened,center.add(0,r+1.25,0),contact,now,entrant);return;}
                Ward w=wards.get(id);
                if(kind==CLOSE){if(w!=null&&w.opened==opened){w.packetCenter=center;w.closed=Math.min(now,w.closed);}return;}
                if(w!=null&&w.opened>opened || end<now-3)return;
                if(w==null||w.opened!=opened){
                    if(w==null && wards.size()>=24)wards.remove(wards.keySet().iterator().next());
                    w=new Ward(id,center,opened);wards.put(id,w);
                }
                w.packetCenter=center;w.end=end;w.radius=r;w.phaseTwo=second;
                // The observer can step back into range during the short departure fade.
                if(kind==OPEN)w.closed=Long.MAX_VALUE/2;
                if(kind==TOTEM_BROKEN){w.totemBroken=true;return;}
                if(kind==CRACK){
                    int stage=MathHelper.clamp(entrant,0,3);
                    if(stage==0){w.cracks=null;w.roots=java.util.List.of();return;}
                    int oldStage=w.cracks==null?0:w.cracks.stage;
                    if(w.cracks==null||!w.roots.equals(offsets)){
                        w.roots=java.util.List.copyOf(offsets);
                        w.cracks=new WardGlass.Cracks(r,w.roots,id);
                    }
                    if(stage>oldStage){
                        for(int i=0;i<offsets.size();i++){
                            Vec3d point=center.add(offsets.get(i));
                            WardGlass.scatter(world,center,r,point,id+31*i+stage);
                            WardGlass.dust(world,center,point,stage);
                            // Sorcery's crack of light where it gives: a flash, a ring along the shell, bits.
                            Vec3d out=point.subtract(center);
                            SorceryStrokes.flash(point,IVORY,4,.6f+.25f*stage);
                            SorceryStrokes.ring(point,out,stage==3?GOLD:JADE,.7f+.35f*stage);
                            SorceryStrokes.burst(point,IVORY,4+3*stage,.12);
                        }
                    }
                    w.cracks.anchor(stage,pressure,now);
                    return;
                }
                if(kind==SHATTER){
                    float delta=c.getTickDelta();
                    WardGlass.Hands hands=world.getEntityById(id) instanceof EvokerEntity ev
                            ? hands(ev,delta) : WardGlass.Hands.at(center.subtract(0,Duskbinder.WARD_CENTER_HEIGHT,0),yaw,height);
                    for(var offset:offsets)WardGlass.dust(world,center,center.add(offset),4);
                    CaptainBlastDust.start(world,center,CaptainBlastDust.Style.WARD_OVERLOAD,0,r*1.6);
                    // Sorcery's burst as the shell goes (2026-12-08): a flash, rings and a wave out, bits everywhere.
                    SorceryStrokes.flash(center,IVORY,9,r*.9f);
                    SorceryStrokes.ring(center,new Vec3d(0,1,0),GOLD,r*1.1f);
                    SorceryStrokes.ring(center,new Vec3d(0,1,0),JADE,3,r*1.6f);
                    SorceryStrokes.wave(center,new Vec3d(0,1,0),GOLD,16f,r*2.2f);
                    SorceryStrokes.burst(center,GOLD,36,.45);
                    SorceryStrokes.burst(center,JADE,28,.35);
                    WardGlass.shatter(world,center,r,contact,id^(int)now,w.cracks,hands,id);
                    wards.remove(id);return;
                }
                if(kind==PHASE){w.closed=Long.MAX_VALUE/2;w.transition=now;}
                if(kind==BEAM_RIPPLE){
                    if(entrant<=0){w.lastBeam=Math.min(w.lastBeam,now-21);return;}
                    if(now-w.lastBeam>=27)w.defendingSince=now;
                    w.lastBeam=now;w.attackers=MathHelper.clamp(entrant,1,4);
                }
                if(kind==ENTRY||kind==BEAM_RIPPLE||kind==PROJECTILE_RIPPLE){
                    Vec3d n=contact.subtract(center);
                    if(n.lengthSquared()<1e-8){double a=entrant*2.39996;n=new Vec3d(Math.cos(a),.04,Math.sin(a));}
                    n=n.normalize();Vec3d axis=Math.abs(n.y)<.8?new Vec3d(0,1,0):new Vec3d(1,0,0);
                    var u=n.crossProduct(axis).normalize();
                    if(w.contacts.size()>=20)w.contacts.remove(0);
                    w.contacts.add(new Contact(n,u,n.crossProduct(u),now,kind==BEAM_RIPPLE,kind==PROJECTILE_RIPPLE));
                    // Where a beam or a blow meets the shell: Sorcery's ring thrown off it, and bits off the glass.
                    if(kind==BEAM_RIPPLE){
                        SorceryStrokes.ring(contact,n,GOLD,1.1f);
                        SorceryStrokes.burst(contact,JADE,6,.1);
                    }else if(kind==PROJECTILE_RIPPLE){
                        SorceryStrokes.ring(contact,n,JADE,.5f);
                    }
                }
            });
        });
    }
    static void sync(ClientWorld next){if(next!=world){world=next;wards.clear();WardGlass.clear();WardCrownBreak.clear();}}
    static boolean active(){return !wards.isEmpty()||WardGlass.active()||WardCrownBreak.active();}
    static void tick(long now){
        wards.values().removeIf(w->now>w.end+5||now>w.closed+5);
        for(var w:wards.values()){w.follow(1);w.contacts.removeIf(c->now-c.tick>(c.beam?24:c.projectile?13:20));}
        if(world!=null)WardGlass.tick(world);
        WardCrownBreak.tick(now);
        motes(now);
    }
    /** The ward's vanilla totem motes are the only ambient particles the Duskbinder emits. */
    private static void motes(long now){
        if(world==null||wards.isEmpty())return;
        var client=net.minecraft.client.MinecraftClient.getInstance();
        if(client.player==null||client.gameRenderer==null)return;
        var mode=client.options.getParticles().getValue();
        boolean all=mode==net.minecraft.client.option.ParticlesMode.ALL;
        boolean minimal=mode==net.minecraft.client.option.ParticlesMode.MINIMAL;
        if(minimal && now%5!=0 || !all&&!minimal && now%2!=0)return;
        Vec3d eye=client.gameRenderer.getCamera().getPos();
        int budget=all?5:minimal?1:3, count=wards.size(), start=Math.floorMod(now,count);
        // Rotate the first caster each tick, including when several active spheres overlap.
        for(int pass=0;pass<2&&budget>0;pass++){
            int idx=0;
            for(var w:wards.values()){
                boolean selected=pass==0?idx>=start:idx<start;idx++;
                if(!selected||w.totemBroken||now<w.opened||now>=Math.min(w.end,w.closed))continue;
                double range=w.radius+(all?42:32);
                if(w.center.squaredDistanceTo(eye)>range*range)continue;
                int want=Math.min(budget,all?(w.phaseTwo?3:2):1);
                if(all&&now-w.transition>=0&&now-w.transition<16)want=Math.min(budget,want+1);
                int added=0;
                for(int attempt=0;attempt<want*7&&added<want;attempt++){
                    var rng=world.random;
                    // Sample the moving sphere, including its middle.
                    double x=rng.nextDouble()*2-1,y=rng.nextDouble()*2-1,z=rng.nextDouble()*2-1;
                    if(x*x+y*y+z*z>=1)continue;
                    double radius=w.radius-.55;
                    double px=w.center.x+x*radius,py=w.center.y+y*radius,pz=w.center.z+z*radius;
                    if(eye.squaredDistanceTo(px,py,pz)>42*42)continue;
                    var pos=BlockPos.ofFloored(px,py,pz);
                    if(!world.isChunkLoaded(pos)||!world.getBlockState(pos).getCollisionShape(world,pos).isEmpty())continue;
                    // Sorcery's bits rising in the ward, gold and jade (2026-12-08, of the totem's sparkles).
                    SorceryStrokes.bit(new Vec3d(px,py,pz),new Vec3d((rng.nextDouble()-.5)*.043,.036+rng.nextDouble()*.065,(rng.nextDouble()-.5)*.043),
                            rng.nextBoolean()?GOLD:JADE,0f,18+rng.nextInt(12),1.4f,.5f,.96f,-1);
                    added++;
                }
                budget-=added;if(budget<=0)break;
            }
        }
    }
    static float defence(EvokerEntity e,float delta){
        if(world==null||e.getWorld()!=world)return 0;
        Ward w=wards.get(e.getId());
        double t=world.getTime()+delta;
        // Hold the raised palms until the two lights have left them, even though the ward has gone.
        return Math.max(WardGlass.releasePose(e.getId(),t),w==null?0:(float)(w.defence(t)*w.opacity(t)));
    }

    private static WardGlass.Hands hands(EvokerEntity caster,float delta){
        return WardGlass.Hands.at(caster.getLerpedPos(delta),
                MathHelper.lerpAngleDegrees(delta,caster.prevBodyYaw,caster.bodyYaw),caster.getHeight());
    }
    /** The shoulder offsets mirror the lifted arms of the caster. */
    static void handBeams(WorldRenderContext ctx,double t){
        ArrayList<SorceryVisuals.AnchoredBeam> beams=null;
        for(var w:wards.values()){
            double power=w.defence(t)*w.opacity(t);
            if(power<.015 || !visible(w,ctx) || !(world.getEntityById(w.id) instanceof EvokerEntity ev))continue;
            if(beams==null)beams=new ArrayList<>(4);
            float delta=ctx.tickDelta(),yaw=MathHelper.lerpAngleDegrees(delta,ev.prevBodyYaw,ev.bodyYaw);
            Vec3d f=Vec3d.fromPolar(0,yaw),right=new Vec3d(f.z,0,-f.x);
            var hands=hands(ev,delta);
            double span=w.attackers>=4?.34:.24;
            for(int side=-1;side<=1;side+=2){
                Vec3d hand=side<0?hands.left():hands.right();
                Vec3d roof=w.center.add(new Vec3d(0,1,0).add(right.multiply(span*side)).add(f.multiply(.15)).normalize().multiply(w.radius));
                if(hand.squaredDistanceTo(roof)>64*64)continue;
                beams.add(new SorceryVisuals.AnchoredBeam(hand,hand.lerp(roof,power),side<0?GOLD:JADE,side<0?JADE:GOLD,w.id*31+side));
            }
            if(beams.size()>=8)break; // At most four visible defending captains in a single native material pass.
        }
        if(beams!=null)SorceryVisuals.drawAnchoredBeams(ctx,beams,(float)t);
    }
    private static boolean visible(Ward w,WorldRenderContext ctx){
        double r=w.radius+(w.cracks==null?1:26);
        return w.center.squaredDistanceTo(ctx.camera().getPos())<90*90 &&
                (ctx.frustum()==null||ctx.frustum().isVisible(Box.of(w.center,2*r,2*r,2*r)));
    }
    static Vec3d crownCenter(int id,long opening,Vec3d fallback){
        var w=wards.get(id);
        return w==null||w.opened!=opening||w.totemBroken?fallback:w.center.add(0,w.radius+1.25,0);
    }
    static void shell(WorldRenderContext ctx){
        if(!active()||ctx.world()!=world||IrisCompat.renderingShadowPass())return;
        var eye=ctx.camera().getPos();boolean iris=IrisCompat.shaderPackInUse();var layer=iris?IRIS:NORMAL;
        IllusionerCaptainVisuals.Geometry g=null;double t=world.getTime()+ctx.tickDelta();
        var out=LateWorldDraw.consumers();
        for(Ward w:wards.values()){
            // Resolve once per frame. Rims, cracks, contact rings and defensive beams use this same center.
            w.follow(ctx.tickDelta());
            double a=w.opacity(t);if(a<.01||!visible(w,ctx))continue;
            if(g==null){LateWorldDraw.prepareDepth();g=new IllusionerCaptainVisuals.Geometry(out.getBuffer(layer),ctx.matrixStack().peek().getPositionMatrix(),eye,iris,ctx.frustum());}
            double r=w.radius;int step=w.center.squaredDistanceTo(eye)>38*38||wards.size()>5?2:1;
            double ex=eye.x-w.center.x,ey=eye.y-w.center.y,ez=eye.z-w.center.z;
            double flash=Math.max(0,1-Math.abs(t-w.transition-3)/12);
            int col=flash>.55?GOLD:w.phaseTwo?0x87D77E:0x50BC94;
            // In pixels the shader shades it from point to point into its steps; under a shader pack, in flat facets.
            boolean shaded=!iris&&pixels!=null;
            if(shaded)for(int j=0;j<=ROWS;j+=step)for(int i=0;i<=N;i+=step){int k=j*(N+1)+i;SHADE[k]=shade(w,X[k],Y[k],Z[k],r,ex,ey,ez,a,flash);}
            for(int j=0;j<ROWS;j+=step)for(int i=0;i<N;i+=step){
                int k=j*(N+1)+i, m=k+(N+1)*step, opp=m+step;
                if(shaded){
                    vertex(g,w,k,r,col,SHADE[k]);vertex(g,w,k+step,r,col,SHADE[k+step]);vertex(g,w,opp,r,col,SHADE[opp]);vertex(g,w,m,r,col,SHADE[m]);
                    continue;
                }
                int alpha=shade(w,(X[k]+X[opp])*.5,(Y[k]+Y[opp])*.5,(Z[k]+Z[opp])*.5,r,ex,ey,ez,a,flash);
                vertex(g,w,k,r,col,alpha);vertex(g,w,k+step,r,col,alpha);vertex(g,w,opp,r,col,alpha);vertex(g,w,m,r,col,alpha);
            }
            if(w.cracks!=null)w.cracks.draw(g,w.center,r,t,a);
        }
        if(WardGlass.active()){
            if(g==null){LateWorldDraw.prepareDepth();g=new IllusionerCaptainVisuals.Geometry(out.getBuffer(layer),ctx.matrixStack().peek().getPositionMatrix(),eye,iris,ctx.frustum());}
            WardGlass.draw(g,eye,ctx.tickDelta(),t);
        }
        if(g!=null)out.draw(layer);
        WardCrownBreak.render(ctx);
    }
    /** The phase transition briefly shows a second, smaller image of his totem over the caster. */
    static void totems(WorldRenderContext ctx){
        double t=ctx.world().getTime()+ctx.tickDelta();var m=ctx.matrixStack();var eye=ctx.camera().getPos();
        boolean drew=false;var out=LateWorldDraw.consumers();
        for(Ward w:wards.values()){
            double age=t-w.transition;
            if(age<0||age>=33||!visible(w,ctx))continue;
            var e=world.getEntityById(w.id);if(!(e instanceof EvokerEntity ev))continue;
            double f=age/33,scale=(.65+Math.sin(Math.PI*f)*.45)*smooth((33-age)/8)*smooth((age+.85)/5);
            Vec3d at=ev.getLerpedPos(ctx.tickDelta()).add(0,ev.getHeight()+.28+f*.88,0);
            m.push();
            try {
                m.translate(at.x-eye.x,at.y-eye.y,at.z-eye.z);
                WardTotemModel.turn(m,t);
                m.scale((float)scale,(float)scale,(float)scale);
                WardTotemModel.draw(m,out.getBuffer(WardTotemModel.BODY),0,LightmapTextureManager.MAX_LIGHT_COORDINATE,-1,1,false);
                drew=true;
            }finally{m.pop();}
        }
        if(drew)out.draw();
    }
    /** The glass's brightness where it faces (nx, ny, nz) from its middle: faint where you look through it, brighter at its rim. */
    private static int shade(Ward w,double nx,double ny,double nz,double r,double ex,double ey,double ez,double a,double flash){
        double dx=ex-nx*r,dy=ey-ny*r,dz=ez-nz*r;
        double rim=1-Math.min(1,Math.abs(nx*dx+ny*dy+nz*dz)/Math.max(.001,Math.sqrt(dx*dx+dy*dy+dz*dz)));
        return (int)(a*(4+(w.phaseTwo?28:20)*rim*rim+flash*18));
    }
    private static void vertex(IllusionerCaptainVisuals.Geometry g,Ward w,int k,double r,int c,int a){
        g.vertex(w.center.x+X[k]*r,w.center.y+Y[k]*r,w.center.z+Z[k]*r,c,a);
    }
    static void paint(DuskbinderVisuals.Brush p,WorldRenderContext ctx,double t){
        for(Ward w:wards.values()){
            if(p.left<42||!visible(w,ctx))continue;
            double opacity=w.opacity(t);if(opacity<=.01)continue;
            double r=w.radius, spin=(t-w.opened)*.013+w.id*.72;
            boolean close=w.center.squaredDistanceTo(p.eye)<37*37;
            int n=close?48:32;double floor=-.84, basal=Math.sqrt(r*r-floor*floor);
            // A fine gold rim marks the actual footprint even on bright ground.
            p.ring(w.center,basal,floor,0,TAU,n,0,0,0,p.glow?GOLD:GREEN,opacity*(p.glow?.75:.68),p.glow?.06:.17);
            if(p.glow){
                for(int i=0;i<4;i++){double a=i*TAU/4+spin;
                    p.ring(w.center,r,0,a,.75,9,0,0,0,JADE,opacity*.72,.073);}
                if(w.phaseTwo){
                    double lat=.53, width=r*Math.cos(lat);
                    p.ring(w.center,width,r*Math.sin(lat),-spin,TAU,n,0,0,0,GOLD,opacity*.49,.052);
                }
            }
            for(int i=w.contacts.size()-1;i>=0&&p.left>28;i--){
                var c=w.contacts.get(i);double f=(t-c.tick)/(c.beam?24.:c.projectile?13.:20.);
                if(f<0||f>=1)continue;
                double apertura=(.22+(c.beam?4.7:c.projectile?1.12:2.35)*Math.sqrt(f))/r,fade=(1-f)*(c.beam?.95:1-f)*opacity;
                for(int wave=0;wave<(c.beam&&p.glow&&f>.38?3:p.glow&&f>.22?2:1);wave++){
                    double a=apertura*(wave==0?1:wave==1?.66:.34);
                    double ca=Math.cos(a)*r,sa=Math.sin(a)*r;
                    for(int j=0;j<=20;j++){
                        double theta=TAU*j/20,x=sa*Math.cos(theta),y=sa*Math.sin(theta);
                        p.at(w.center,c.normal.x*ca+c.u.x*x+c.v.x*y,c.normal.y*ca+c.u.y*x+c.v.y*y,c.normal.z*ca+c.u.z*x+c.v.z*y);
                    }
                    p.stroke(p.glow?(wave==0?IVORY:c.beam&&wave==1?GOLD:JADE):GREEN,fade*(p.glow?1:.88),c.beam?(p.glow?.106:.25):(c.projectile?(p.glow?.045:.09):(p.glow?.083:.22)));
                }
            }
            if(t-w.transition>=0 && t-w.transition<36 && p.left>50){
                double f=(t-w.transition)/36, fade=opacity*Math.sin(Math.PI*f);
                var entity=world.getEntityById(w.id);
                Vec3d origin=entity instanceof EvokerEntity e ? e.getLerpedPos(ctx.tickDelta()):w.center;
                for(int i=0;i<3;i++)p.ring(origin,1.3+f*2.1,Math.max(.05,f*3-i*.43),spin+i*.4,TAU,24,
                    0,.08,i,GOLD,fade*(p.glow?.95:.64),p.glow?.08:.18);
            }
        }
    }
}
