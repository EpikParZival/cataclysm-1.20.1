package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.EvokerFangsEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.mob.EvokerFangsEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import parzival.cataclysm.character.build.power.illagerrts.raid.DuskSerpentFx;
import parzival.cataclysm.character.build.power.illagerrts.raid.FangBitePose;
import parzival.cataclysm.client.render.LateWorldDraw;
import parzival.cataclysm.compat.IrisCompat;

/** Burrowing fangs with a moving spine attached to the original vanilla jaws. */
public final class DuskSerpentVisuals {
    private static final Identifier TEXTURE = new Identifier("minecraft", "textures/entity/illager/evoker_fangs.png");
    private static EvokerFangsEntityModel<EvokerFangsEntity> model;
    private static ModelPart jaw, lowerJaw;
    private static EvokerFangsEntity pose;
    private static final Map<Key, Strike> active = new LinkedHashMap<>();
    private static final int CAP = 24;
    private static final double TAU = Math.PI * 2;
    private static final Vec3d X = new Vec3d(1,0,0), Y = new Vec3d(0,1,0);
    private static ClientWorld world;

    private record Key(int owner, int slot) {}
    private static final class Strike {
        final long start;
        final Vec3d anchor, normal, bite, along, rail;
        final int target;
        final double phase;
        final Box bounds;
        long withdraw = Long.MAX_VALUE;
        Vec3d contact, offset, lastAim;
        boolean caught;
        Strike(long start, Vec3d anchor, Direction face, Vec3d bite, int target, int slot) {
            this.start=start; this.anchor=anchor; this.bite=bite; this.target=target;this.lastAim=bite;
            normal=Vec3d.of(face.getVector());
            Vec3d gap=bite.subtract(anchor);
            Vec3d tangent=gap.subtract(normal.multiply(gap.dotProduct(normal)));
            if(tangent.lengthSquared()<.04) tangent=normal.crossProduct(Math.abs(normal.y)>.8?X:Y);
            along=tangent.normalize();
            rail=normal.crossProduct(along).normalize();
            phase=(slot*2.39+anchor.x*.54+anchor.z*.27)%TAU;
            bounds=new Box(anchor,bite).expand(8);
        }
    }

    private static void sync(ClientWorld next) {
        if(world!=next){ world=next; pose=null; model=null; active.clear(); }
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(DuskSerpentFx.PACKET,(client,handler,buf,sender)->{
            int op=buf.readUnsignedByte(), owner=buf.readVarInt(), slot=buf.readVarInt();
            long time=buf.readLong();
            Strike incoming;
            if(op==DuskSerpentFx.START){
                Vec3d origin=point(buf); Direction face=buf.readEnumConstant(Direction.class); int target=buf.readVarInt();
                incoming=new Strike(time,origin,face,point(buf),target,slot);
            } else incoming=null;
            Vec3d contact=op==DuskSerpentFx.CONTACT?point(buf):null;
            Vec3d offset=contact==null?null:new Vec3d(buf.readFloat(),buf.readFloat(),buf.readFloat());
            boolean buried=contact!=null && buf.readBoolean();
            client.execute(()->{
                sync(client.world); if(world==null)return;
                Key key=new Key(owner,slot);
                if(op==DuskSerpentFx.CLEAR) { active.keySet().removeIf(k->k.owner==owner); return; }
                if(incoming!=null){
                    if(!active.containsKey(key) && active.size()>=CAP) active.remove(active.keySet().iterator().next());
                    active.put(key,incoming);
                } else {
                    Strike s=active.get(key);
                    if(s==null||time<s.start)return;
                    if(contact!=null){
                        s.contact=contact;s.offset=offset;s.caught=buried;
                        s.lastAim=new Vec3d(contact.x-offset.x,contact.y,contact.z-offset.z);
                    }
                    if(op==DuskSerpentFx.WITHDRAW)s.withdraw=Math.min(time,s.withdraw);
                }
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            sync(c.world); if(world==null)return;
            long now=world.getTime();
            active.values().removeIf(s->now-s.start>=DuskSerpentFx.END || now>=s.withdraw && now-s.withdraw>=9);
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(DuskSerpentVisuals::render);
    }

    private static Vec3d point(PacketByteBuf buf) {return new Vec3d(buf.readDouble(),buf.readDouble(),buf.readDouble());}
    private static double ease(double f) { f=MathHelper.clamp(f,0,1); return f*f*(3-2*f); }

    private static void render(WorldRenderContext ctx) {
        if(ctx.world()!=world||active.isEmpty()||ctx.matrixStack()==null||IrisCompat.renderingShadowPass())return;
        if(model==null){
            ModelPart root=MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.EVOKER_FANGS);
            model=new EvokerFangsEntityModel<>(root);
            jaw=root.getChild("upper_jaw");
            lowerJaw=root.getChild("lower_jaw");
            // Keep the original root texture and jaws. The shorter pedestal forms the neck collar.
            root.getChild("base").yScale=FangBitePose.COLLAR_HEIGHT;
            // setAngles accepts a vanilla fang. This client-only pose carrier is never added to a world.
            pose=new EvokerFangsEntity(net.minecraft.entity.EntityType.EVOKER_FANGS,world);
        }
        double now=world.getTime()+ctx.tickDelta();
        Vec3d eye=ctx.camera().getPos();
        var out=LateWorldDraw.consumers();
        var layer=model.getLayer(TEXTURE);
        VertexConsumer vertices=null;
        for(var s:active.values()){
            double age=now-s.start;
            if(age<0||age>=DuskSerpentFx.END||s.bounds.squaredMagnitude(eye)>64*64
                    ||ctx.frustum()!=null&&!ctx.frustum().isVisible(s.bounds))continue;
            double localWithdrawal=s.withdraw==Long.MAX_VALUE?-1:age-(s.withdraw-s.start);
            double leap=leap(age-Math.max(0,localWithdrawal));
            leap*=localWithdrawal<0?1:1-ease(localWithdrawal/9);
            if(leap<=.001)continue;
            if(vertices==null){LateWorldDraw.prepareDepth(); vertices=out.getBuffer(layer);}
            draw(s,age,leap,ctx.tickDelta(),eye,ctx.matrixStack(),vertices);
        }
        if(vertices!=null)out.draw(layer);
    }

    private static double leap(double t){
        double reach=.68*ease((t-DuskSerpentFx.EMERGE+5)/13)
                +.32*ease((t-DuskSerpentFx.BITE+5)/5);
        return reach*(1-ease((t-DuskSerpentFx.RETRACT)/(DuskSerpentFx.END-DuskSerpentFx.RETRACT)));
    }

    private static void draw(Strike s,double age,double u,float dt,Vec3d eye,MatrixStack matrices,VertexConsumer vertices) {
        var victim=world.getEntityById(s.target);
        double targetWidth=victim==null?.60:victim.getWidth();
        // Preserve the last aim while a hit confirmation is in flight. A delayed packet
        // or a victim that stops being tracked must never send the neck back to its warning.
        Vec3d bite=s.lastAim;
        if(s.contact!=null){
            // The packet gives a point ON the calf. Put the centre between the teeth
            // inside the same cross-section, with one tooth on either side of the leg.
            Vec3d feetAtHit=s.contact.subtract(s.offset);
            Vec3d feet=victim!=null?victim.getLerpedPos(dt):feetAtHit;
            if(victim!=null && feet.squaredDistanceTo(feetAtHit)<=16)
                bite=s.lastAim=new Vec3d(feet.x,feet.y+s.offset.y,feet.z);
        }else if(victim!=null && age<=DuskSerpentFx.BITE){
            // Aim as the jaw closes, but never steer past the server's dodge radius.
            Vec3d calf=victim.getLerpedPos(dt).add(0,Math.min(.55,victim.getHeight()*.28),0);
            double distance=calf.distanceTo(s.bite);
            double steer=ease((age-9)/12)*(1-ease((distance-1.30)/.35));
            bite=s.lastAim=s.bite.lerp(calf,steer);
        }
        // The tooth tips surface first, swing around an off-axis shoulder, then plunge at the ankles.
        // A successful bite dives into the struck ground with its victim. It must not replay
        // the airborne arc backwards and surface again after the victim is already buried.
        double dive=s.caught?ease((age-DuskSerpentFx.RETRACT)/(DuskSerpentFx.END-DuskSerpentFx.RETRACT)):0;
        if(dive>0){u=1;bite=bite.add(0,-3.3*dive,0);}
        Vec3d a=s.anchor.subtract(s.normal.multiply(.50));
        double lift=2.85+Math.min(1.2,a.distanceTo(s.bite)*.23);
        Vec3d b=a.add(s.normal.multiply(lift*1.35)).subtract(s.along.multiply(.81));
        Vec3d c=bite.add(s.normal.multiply(lift)).add(s.along.multiply(.62));
        double v=1-u, sway=.37*Math.sin(Math.PI*u), phase=TAU*u-age*.095+s.phase;
        Vec3d tip=a.multiply(v*v*v).add(b.multiply(3*v*v*u)).add(c.multiply(3*v*u*u)).add(bite.multiply(u*u*u))
                .add(s.rail.multiply(sway*Math.sin(phase)));
        Vec3d tail=s.anchor.subtract(s.normal.multiply(1.35+2.35*dive));
        // Keep enough buried spine behind a floor strike even when its captive sinks.
        if(s.caught && s.normal.y>.5)tail=new Vec3d(tail.x,Math.min(tail.y,bite.y-1.4),tail.z);
        double snap=ease((age-DuskSerpentFx.BITE+5)/5);
        var head=FangBitePose.solve(tail,s.normal,s.along,tip,ease(u/.37)*.66+.34,targetWidth,snap);
        Vec3d hinge=head.hinge(), socket=head.socket(), forward=head.forward();
        double scale=head.scale();
        // Open sideways on a horizontal lunge. Use the same roll axis for both teeth.
        Vec3d x=s.rail.subtract(forward.multiply(forward.dotProduct(s.rail))).normalize();
        if(x.lengthSquared()<.1)x=forward.crossProduct(s.along).normalize();
        Vec3d z=x.crossProduct(forward).normalize();
        var basis=new Matrix3f().setColumn(0,(float)x.x,(float)x.y,(float)x.z)
                .setColumn(1,(float)forward.x,(float)forward.y,(float)forward.z)
                .setColumn(2,(float)z.x,(float)z.y,(float)z.z);
        model.setAngles(pose,(float)(.044+.52*snap),0,0,0,0);
        jaw.roll=(float)(Math.PI-head.angle());
        lowerJaw.roll=(float)(Math.PI+head.angle());
        var lightAt=BlockPos.ofFloored(s.anchor.add(s.normal.multiply(.18)));
        int light=WorldRenderer.getLightmapCoordinates(world,lightAt);
        double thickness=scale*ease(u/.20)*(1-ease((dive-.55)/.45));
        FangBodyRenderer.draw(matrices.peek(),vertices,eye,tail,s.normal,socket,forward,s.rail,
                age*.185+s.phase,thickness,light);
        matrices.push();
        matrices.translate(hinge.x-eye.x,hinge.y-eye.y,hinge.z-eye.z);
        matrices.multiply(new Quaternionf().setFromNormalized(basis));
        matrices.scale((float)(-3.90*scale),(float)(-3.55*scale),(float)(3.90*scale));
        matrices.translate(0,-jaw.pivotY/16.,0);
        model.render(matrices,vertices,light,OverlayTexture.DEFAULT_UV,1,1,1,1);
        matrices.pop();
    }

    private DuskSerpentVisuals() {}
}
