package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.HashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerStun;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/** Brief full-body stagger. The normal ravager head animation and the overhead daze are independent. */
public final class RavagerStunVisuals {
    private record Pose(long start,long until){}
    private static final HashMap<Integer,Pose> poses=new HashMap<>();
    private static ClientWorld world;
    private static void reset(ClientWorld w){if(world!=w){poses.clear();world=w;}}
    public static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->reset(null));
        ClientPlayNetworking.registerGlobalReceiver(RavagerStun.STAGGER,(c,h,buf,sender)->{
            int id=buf.readVarInt(),duration=MathHelper.clamp(buf.readVarInt(),1,60);
            c.execute(()->{
                reset(c.world);if(world==null)return;
                long now=world.getTime();poses.put(id,new Pose(now,now+duration));
                var staggered=world.getEntityById(id);if(staggered!=null)BeastMoments.staggered(staggered,duration);
                if(c.player!=null&&c.player.getId()==id)CataclysmScreenShakeClient.addShake(c.player.getPos(),.16F,8,6);
            });
        });
        ClientTickEvents.END_WORLD_TICK.register(w->{reset(w);poses.values().removeIf(p->p.until<=w.getTime());});
    }
    public static void pose(LivingEntity e,MatrixStack m,float partial){
        if(e.getWorld()!=world || !e.isAlive() || e.isSleeping() || e.isSwimming())return;
        Pose p=poses.get(e.getId());if(p==null)return;
        float age=(float)(world.getTime()-p.start)+partial,remaining=(p.until-p.start)-age;
        float amount=MathHelper.clamp(age/3,0,1)*MathHelper.clamp(remaining/6,0,1);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((7+3*MathHelper.cos(age*.46F))*amount));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(6*MathHelper.sin(age*.49F+e.getId())*amount));
    }
    private RavagerStunVisuals(){}
}
