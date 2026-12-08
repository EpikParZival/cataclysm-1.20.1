package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import com.mojang.blaze3d.systems.RenderSystem;
import parzival.cataclysm.client.fx.BloodsparkRenderTypes;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.hurling.client.render.HurlingTrailRenderTypes;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.IronGolemEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;

public final class DuskbinderVisuals {
    private DuskbinderVisuals(){}
    private record Fx(int kind,Vec3d a,Vec3d b,int id,long start,int soil){}
    private static final double TAU=2*Math.PI;
    private static ClientWorld world;
    private static final List<Fx> events=new ArrayList<>();
    private static final Map<Integer,Long> sinking=new HashMap<>();
    private static final Identifier[] MASK={null,tex("dusk_golem_1"),tex("dusk_golem_2"),tex("dusk_golem_3"),tex("dusk_golem_4")};
    private static Identifier tex(String name){return new Identifier("cataclysm","textures/entity/duskbinder/"+name+".png");}
    @SuppressWarnings({"unchecked","rawtypes"})
    public static void init(){
        DuskbinderWardVisuals.init();
        DuskSerpentVisuals.init();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type,renderer,helper,context)->{
            if(type==EntityType.IRON_GOLEM) helper.register(new GolemLayer((FeatureRendererContext)renderer));
        });
        ClientPlayNetworking.registerGlobalReceiver(Duskbinder.FX,(client,handler,buf,sender)->{
            int kind=buf.readUnsignedByte();Vec3d a=new Vec3d(buf.readDouble(),buf.readDouble(),buf.readDouble()),b=new Vec3d(buf.readDouble(),buf.readDouble(),buf.readDouble());
            int id=buf.readVarInt();client.execute(()->{
                sync(client.world);if(world==null||kind>Duskbinder.TAKEOVER)return;
                long now=world.getTime();
                DuskbinderMoments.play(kind,a,b);// Sorcery's strokes over the ribbons (2026-12-08)
                if(kind==Duskbinder.SINK){sinking.put(id,now);return;}
                if(kind==Duskbinder.AURA)events.removeIf(f->f.kind==kind&&f.id==id);
                if(events.size()>=64 && kind!=Duskbinder.AURA){
                    for(int i=0;i<events.size();i++)if(events.get(i).kind==Duskbinder.AURA){events.remove(i);break;}
                }
                if(events.size()<64){
                    int soil=0;
                    if(kind==Duskbinder.BITE){
                        BlockPos ground=BlockPos.ofFloored(a.add(0,-.1,0));
                        soil=world.getBlockState(ground).getMapColor(world,ground).color;
                    }
                    events.add(new Fx(kind,a,b,id,now,soil==0?0x846F62:soil));
                }
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            sync(c.world);if(world==null||c.player==null||c.isPaused())return;
            long time=world.getTime();
            DuskbinderWardVisuals.tick(time);
            sinking.entrySet().removeIf(x->time-x.getValue()>=16);
            events.removeIf(f->time<f.start||time-f.start>=life(f.kind));
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(DuskbinderVisuals::render);
    }
    private static int life(int k){return switch(k){
        case Duskbinder.ECLIPSE -> 23;case Duskbinder.TAKEOVER -> 38;
        case Duskbinder.FANG_WARN -> 21;case Duskbinder.BITE -> 19;default -> 29;};}
    private static void sync(ClientWorld w){DuskbinderWardVisuals.sync(w);if(world!=w){world=w;events.clear();sinking.clear();}}
    public static float wardDefence(net.minecraft.entity.mob.EvokerEntity e,float partialTick){
        return DuskbinderWardVisuals.defence(e,partialTick);
    }
    public static double sink(Entity e,float delta){
        if(world!=e.getWorld()||sinking.isEmpty())return 0;
        var since=sinking.get(e.getId());if(since==null)return 0;
        double age=world.getTime()-since+delta;if(age<0||age>=16)return 0;
        return Math.sin(Math.PI*age/16)*Math.min(.86,e.getHeight()*.46);
    }
    private static final class GolemLayer extends FeatureRenderer<IronGolemEntity,IronGolemEntityModel<IronGolemEntity>> {
        GolemLayer(FeatureRendererContext<IronGolemEntity,IronGolemEntityModel<IronGolemEntity>> c){super(c);}
        @Override public void render(MatrixStack m,VertexConsumerProvider buffers,int light,IronGolemEntity e,float f,float g,float dt,float anim,float yaw,float pitch){
            int stage=Duskbinder.stage(e);if(stage<1||stage>=MASK.length||e.isInvisible())return;
            // Decal uses the same baked model and vanilla cube UVs, keeping the eyes and vines registered in every pose.
            getContextModel().render(m,buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(MASK[stage])),light,OverlayTexture.DEFAULT_UV,1,1,1,1);
        }
    }
    /** Both passes draw her strokes in pixels in Cataclysm's ribbon layers ({@link Brush}). No particle instances or emitters are created. */
    private static void render(WorldRenderContext ctx){
        if(world==null || (events.isEmpty()&&!DuskbinderWardVisuals.active()) || ctx.world()!=world || ctx.matrixStack()==null
                || parzival.cataclysm.compat.IrisCompat.renderingShadowPass())return;
        Vec3d eye=ctx.camera().getPos();var now=world.getTime()+ctx.tickDelta();var out=LateWorldDraw.consumers();
        int remaining=1750;
        float[] tint=RenderSystem.getShaderColor().clone();
        try{
            RenderSystem.setShaderColor(1,1,1,1);
            DuskbinderWardVisuals.shell(ctx);
            DuskbinderWardVisuals.handBeams(ctx,now);
            for(int pass=0;pass<2;pass++){
                boolean luminous=pass==1;
                RenderLayer layer=luminous?BloodsparkRenderTypes.arc():HurlingTrailRenderTypes.trail();
                // One layer at a time avoids alternating translucent/additive flushes for every spell.
                Brush pen=null;
                for(int i=events.size()-1;i>=0;i--){
                    Fx f=events.get(i);double age=now-f.start,limit=life(f.kind);
                    if(age<0||age>=limit||f.a.squaredDistanceTo(eye)>64*64)continue;
                    double radius=f.kind==Duskbinder.ECLIPSE?15:4;
                    if(ctx.frustum()!=null&&!ctx.frustum().isVisible(new Box(f.a,f.b).expand(radius)))continue;
                    if(pen==null){LateWorldDraw.prepareDepth();pen=new Brush(ctx.matrixStack(),eye,layer,out,luminous,pass==0?remaining/2:remaining);}
                    if(pen.left<30)break;
                    boolean close=f.a.squaredDistanceTo(eye)<34*34;
                    draw(pen,f,age,close);
                }
                if(DuskbinderWardVisuals.active()){
                    if(pen==null){LateWorldDraw.prepareDepth();pen=new Brush(ctx.matrixStack(),eye,layer,out,luminous,0);}
                    pen.left+=1050;
                    DuskbinderWardVisuals.paint(pen,ctx,now);
                }
                if(pen!=null && pen.spent>0){out.draw(layer);remaining=Math.max(450,remaining-pen.spent);}
            }
            if(DuskbinderWardVisuals.active())DuskbinderWardVisuals.totems(ctx);
        }finally{RenderSystem.setShaderColor(tint[0],tint[1],tint[2],tint[3]);}
    }
    /**
     * Her strokes, in pixels (2026-12-08: "Yes, it should be pixelated"): squares of the world's grid facing the camera
     * along each stroke, as the Starfall's lines are ({@link IllusionerCaptainVisuals.Geometry}), in the same layers as
     * the ribbons they were, a wide stroke in rows of smaller ones.
     */
    static final class Brush{
        /** The widest a row of pixels is; a wider stroke is several rows side by side. */
        private static final double ROW=.2;
        final MatrixStack stack;final Vec3d eye;final boolean glow;
        final IllusionerCaptainVisuals.Geometry pixels;
        final ArrayList<Vec3d> pts=new ArrayList<>(54);int left,spent;
        Brush(MatrixStack s,Vec3d eye,RenderLayer layer,VertexConsumerProvider out,boolean glow,int budget){
            stack=s;this.eye=eye;this.glow=glow;left=budget;
            pixels=IllusionerCaptainVisuals.Geometry.textured(glow?BloodsparkRenderTypes.buffer(out,layer):HurlingTrailRenderTypes.buffer(out,layer),
                    s.peek().getPositionMatrix(),eye);
        }
        void at(Vec3d o,double x,double y,double z){pts.add(new Vec3d(o.x+x,o.y+y,o.z+z));}
        void stroke(int rgb,double opacity,double width){
            int n=pts.size();if(n>=2&&n<=left&&opacity>.014&&width>.001){
                int alpha=(int)(255*Math.min(1,opacity)),rows=Math.min(4,(int)Math.ceil(width/ROW));
                double each=width/rows;
                for(int k=0;k<rows;k++){
                    double offset=(k-(rows-1)*.5)*each;
                    for(int i=1;i<n;i++){
                        Vec3d a=pts.get(i-1),b=pts.get(i);
                        double sx=0,sy=0,sz=0;
                        if(rows>1){
                            // Across the stroke, as the camera sees it.
                            double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z,vx=(a.x+b.x)*.5-eye.x,vy=(a.y+b.y)*.5-eye.y,vz=(a.z+b.z)*.5-eye.z;
                            sx=dy*vz-dz*vy;sy=dz*vx-dx*vz;sz=dx*vy-dy*vx;
                            double l=Math.sqrt(sx*sx+sy*sy+sz*sz);if(l<1e-9)continue;
                            sx*=offset/l;sy*=offset/l;sz*=offset/l;
                        }
                        pixels.line(a.x+sx,a.y+sy,a.z+sz,b.x+sx,b.y+sy,b.z+sz,each,rgb,alpha);
                    }
                }
                left-=n;spent+=n;
            }pts.clear();
        }
        void ring(Vec3d o,double radius,double y,double from,double span,int n,double rise,double ripple,double phase,int color,double alpha,double width){
            for(int i=0;i<=n;i++){double f=i/(double)n,a=from+f*span;at(o,Math.cos(a)*radius,y+rise*f+ripple*Math.sin(3*a+phase),Math.sin(a)*radius);}
            stroke(color,alpha,width);
        }
    }
    // The ritual uses emerald bodywork and warm gold inscriptions. The golem's independent
    // material masks above keep their dark-blue eyes and blue vines throughout corruption.
    private static final int PINE=0x163C2C, VERDANT=0x247C50, JADE=0x36D992, GOLD=0xF5AE3C, PALE_GOLD=0xFFE6A0;
    private static double smooth(double x){x=MathHelper.clamp(x,0,1);return x*x*(3-2*x);}
    private static void draw(Brush p,Fx f,double t,boolean close){
        boolean glow=p.glow;int ring=close?48:32,arc=close?14:9;
        double life=life(f.kind),fade=smooth((life-t)/5)*smooth((t+.6)/3);
        if(f.kind==Duskbinder.ECLIPSE){
            // Expanding dark skirt with two counter-rotating engraved edges.
            double r=.85+13.15*smooth(t/17), phase=t*.11;
            p.ring(f.a,r,.23,phase,TAU,ring,0,.085,phase,glow?JADE:PINE,fade*(glow?.81:.78),glow?.11:.58);
            if(glow)for(int j=0;j<3;j++)
                p.ring(f.a,r*.92,.28,j*TAU/3-phase*.7,TAU*.21,arc,0,.055,-phase,GOLD,fade*.86,.043);
            return;
        }
        if(f.kind==Duskbinder.TAKEOVER){
            var entity=world.getEntityById(f.id);Vec3d end=entity==null?f.b:entity.getLerpedPos(MinecraftClient.getInstance().getTickDelta());
            double phase=smooth(t/33),h=.14+phase*2.35,r=.7+.12*Math.sin(Math.PI*phase);
            for(int j=0;j<2;j++) p.ring(end,r,h-.19,j*Math.PI+t*.13,TAU*.79,arc+3,.46,.05,t*.24,glow?(j==0?JADE:GOLD):PINE,fade*(glow?.96:.92),glow?.082:.22);
            return;
        }
        if(f.kind==Duskbinder.FANG_WARN){
            double r=2.62-.3*smooth(t/18),spin=t*.065;
            p.ring(f.a,r,.11,spin,TAU,ring,0,0,0,glow?GOLD:VERDANT,fade,glow?.065:.30);
            for(int j=0;j<6;j++){
                double a=j*TAU/6-spin; double spread=.115;
                p.at(f.a,r*Math.cos(a-spread),.15,r*Math.sin(a-spread));
                p.at(f.a,(r-.63)*Math.cos(a),.22+.2*smooth(t/14),(r-.63)*Math.sin(a));
                p.at(f.a,r*Math.cos(a+spread),.15,r*Math.sin(a+spread));p.stroke(glow?PALE_GOLD:VERDANT,fade,glow?.04:.15);
            }
            return;
        }
        if(f.kind==Duskbinder.BITE){
            double u=t/life,r=1.1+2.35*smooth(u),h=.16+Math.sin(u*Math.PI)*.9;
            if(!glow){
                // A single rolling annulus of soft terrain-coloured ribbons replaces the vanilla block debris burst.
                int tint=f.soil;
                for(int j=0;j<4;j++)p.ring(f.a,r,h*.63,j*TAU/4+u*.55,TAU*.23,arc,.35,.17,t*.23+j,tint,fade*(1-.5*u),.26+.32*(1-u));
            }else{
                p.ring(f.a,2.65*(1-smooth(u))+.12,.18,t*.13,TAU,ring/2,0,.06,t*.16,GOLD,fade*.90,.115);
            }
            return;
        }
        Entity caster=world.getEntityById(f.id);if(caster==null)return;
        Vec3d c=caster.getLerpedPos(MinecraftClient.getInstance().getTickDelta());double spin=(world.getTime()%3600+t%1)*.063+f.id*.9;
        // Two moving strands give the caster a continuous silhouette without blocking its face.
        for(int j=0;j<2;j++){
            double a=spin+j*Math.PI;int n=close?19:13;
            for(int i=0;i<=n;i++){double u=i/(double)n,ang=a+u*4.25,r=.48+.16*Math.sin(Math.PI*u);
                p.at(c,r*Math.cos(ang),.25+1.50*u+.06*Math.sin(ang*2),r*Math.sin(ang));}
            p.stroke(glow?(j==0?JADE:GOLD):PINE,glow?.77:.68,glow?.052:.12);
        }
    }
}
