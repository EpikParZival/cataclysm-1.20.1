package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import org.joml.Vector3f;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;

/** Distance-spaced wisps detach from the fletching and stay in the air as the arrow moves on. */
@Environment(EnvType.CLIENT)
public final class IncendiaryArrowVisuals {
    private static final LinkedHashMap<Integer,Trail> trails=new LinkedHashMap<>();
    private static final ArrayDeque<Wisp> smoke=new ArrayDeque<>();
    private static final ArrayList<Wisp> visible=new ArrayList<>();
    private static final Comparator<Wisp> FAR_FIRST=Comparator.comparingDouble((Wisp p)->p.distance).reversed();
    private static ClientWorld world;

    private static final class Trail {
        Vec3d end;
        double nextDistance;
        int emitted;
        long last;
    }
    private static final class Wisp {
        final Vec3d origin;
        final double born, seed, size;
        final int light, tile, life, color;
        double distance;
        Wisp(Vec3d origin,double born,int hash,int light){
            this.origin=origin;this.born=born;this.light=light;
            tile=hash&15;life=18+((hash>>>4)&7);
            seed=((hash>>>10)&1023)*Math.PI/512.0;
            size=.88+.35*((hash>>>20)&255)/255.0;
            int shade=114+((hash>>>6)&31);
            color=(shade<<16)|((shade+1)<<8)|(shade+3);
        }
    }

    public static void register(){
        ClientTickEvents.END_WORLD_TICK.register(w->{
            sync(w);long now=w.getTime();
            trails.values().removeIf(t->now-t.last>5);
            smoke.removeIf(p->now-p.born>=p.life);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->sync(null));
        WorldRenderEvents.LAST.register(IncendiaryArrowVisuals::render);
    }

    private static void sync(ClientWorld next){if(next!=world){trails.clear();smoke.clear();visible.clear();world=next;}}

    public static void sample(PersistentProjectileEntity arrow){
        if(!(arrow.getWorld() instanceof ClientWorld w))return;
        sync(w);
        var client=MinecraftClient.getInstance();
        if(!arrow.isOnFire() || arrow.isTouchingWater())return;
        Vec3d at=arrow.getPos(),prev=new Vec3d(arrow.prevX,arrow.prevY,arrow.prevZ);
        double distance=at.distanceTo(prev);
        if(distance<.02 || distance>16 || at.squaredDistanceTo(client.gameRenderer.getCamera().getPos())>72*72)return;
        long tick=w.getTime();
        Trail t=trails.get(arrow.getId());
        if(t==null){
            if(trails.size()>=64)trails.remove(trails.keySet().iterator().next());
            t=new Trail();trails.put(arrow.getId(),t);
        }else if(t.end!=null && t.end.squaredDistanceTo(at)<.00001 && t.last==tick)return;
        if(t.end!=null && t.end.squaredDistanceTo(prev)>1)t.nextDistance=0;
        t.end=at;t.last=tick;
        var mode=client.options.getParticles().getValue();
        double spacing=mode==ParticlesMode.MINIMAL?.82:mode==ParticlesMode.DECREASED?.47:.30;
        int cap=mode==ParticlesMode.MINIMAL?224:mode==ParticlesMode.DECREASED?440:800;
        var pos=BlockPos.ofFloored(at);
        int light=LightmapTextureManager.pack(Math.max(4,w.getLightLevel(LightType.BLOCK,pos)),w.getLightLevel(LightType.SKY,pos));
        Vec3d dir=at.subtract(prev).multiply(1/distance);
        double along=t.nextDistance;
        for(;along<=distance;along+=spacing){
            // The head is just in front of the entity origin. The fletching lies behind it.
            Vec3d start=prev.add(dir.multiply(along-.62));
            int h=(arrow.getId()*991+t.emitted++*2399)*0x45d9f3b;h^=h>>>16;
            while(smoke.size()>=cap)smoke.removeFirst();
            smoke.addLast(new Wisp(start,tick+along/distance,h,light));
        }
        t.nextDistance=along-distance;
    }

    private static void render(WorldRenderContext ctx){
        if(ctx.world()!=world||smoke.isEmpty()||ctx.matrixStack()==null||IrisCompat.renderingShadowPass())return;
        Vec3d eye=ctx.camera().getPos();double now=world.getTime()+ctx.tickDelta();
        visible.clear();
        for(Wisp p:smoke){
            double age=now-p.born;if(age<0||age>=p.life)continue;
            p.distance=p.origin.squaredDistanceTo(eye);
            if(p.distance<74*74 && (ctx.frustum()==null||ctx.frustum().isVisible(new Box(p.origin,p.origin).expand(1.35))))visible.add(p);
        }
        if(visible.isEmpty())return;
        visible.sort(FAR_FIRST);
        var right=new Vector3f(1,0,0).rotate(ctx.camera().getRotation());
        var up=new Vector3f(0,1,0).rotate(ctx.camera().getRotation());
        var m=ctx.matrixStack().peek().getPositionMatrix();
        LateWorldDraw.prepareDepth();
        var buffers=LateWorldDraw.consumers();
        VertexConsumer pen=buffers.getBuffer(RoarSmoke.LAYER);
        for(Wisp p:visible){
            double age=now-p.born,k=age/p.life;
            double radius=(.16+.42*Math.sin(1.45*k))*p.size;
            double x=p.origin.x-eye.x+k*(.20*Math.sin(p.seed+2.1*k)+.11);
            double y=p.origin.y-eye.y+k*(.31+.52*k);
            double z=p.origin.z-eye.z+.21*k*Math.cos(p.seed+1.6*k);
            float alpha=(float)(.86*Math.min(1,.70+age*.6)*Math.pow(1-k,1.3));
            RoarSmoke.card(pen,m,right,up,x,y,z,1.16*radius,radius,p.seed+k*Math.sin(p.seed)*1.8,p.tile,p.color,p.light,alpha);
        }
        buffers.draw(RoarSmoke.LAYER);
    }
    private IncendiaryArrowVisuals(){}
}
