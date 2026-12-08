package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.HashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRoarImpact;
import parzival.cataclysm.combat.kinetic.CrookedBlockEntity;

/** A Minecraft chunk delta and its roar material snapshot may arrive in different client ticks. */
public final class BeastRoarTerrainClient {
    private record Sample(BlockPos pos,int state,double depth,float pitch,float roll,long since,long until,Vec3d push){
        Sample withPush(Vec3d v){return new Sample(pos,state,depth,pitch,roll,since,until,v);}
    }
    private static final HashMap<BlockPos,Sample> waiting=new HashMap<>();
    private static ClientWorld active;
    private BeastRoarTerrainClient(){}
    public static void init(){
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->reset(null));
        ClientPlayNetworking.registerGlobalReceiver(RavagerRoarImpact.SNAPSHOT,(client,handler,buf,sender)->{
            int cx=buf.readInt(),cz=buf.readInt();long now=buf.readVarLong();int n=buf.readVarInt();
            if(n<0||n>4096)return;
            var samples=new ArrayList<Sample>(n);
            for(int i=0;i<n;i++){
                int xz=buf.readUnsignedByte(),y=buf.readShort(),state=buf.readVarInt();
                double depth=buf.readUnsignedShort()/65535.0;
                float pitch=buf.readByte()/12F,roll=buf.readByte()/12F;
                long since=now-buf.readVarLong(),until=now+buf.readVarLong();
                samples.add(new Sample(new BlockPos(cx*16+(xz>>>4),y,cz*16+(xz&15)),state,depth,pitch,roll,since,until,Vec3d.ZERO));
            }
            for(int i=0;i<n && buf.readableBytes()>=2;i++){
                var sample=samples.get(i);
                if(sample.depth==0)samples.set(i,sample.withPush(RavagerRoarImpact.unpackStructureOffset(buf.readUnsignedShort())));
            }
            client.execute(()->{
                var world=client.world;if(world==null)return;
                reset(world);
                for(var sample:samples){
                    if(apply(world,sample))waiting.remove(sample.pos);
                    else waiting.put(sample.pos,sample);
                }
            });
        });
        ClientTickEvents.END_WORLD_TICK.register(world->{
            reset(world);
            for(var it=waiting.values().iterator();it.hasNext();){
                var p=it.next();if(p.until<=world.getTime()||apply(world,p))it.remove();
            }
        });
    }
    private static boolean apply(ClientWorld world,Sample sample){
        if(!world.isChunkLoaded(sample.pos)||!(world.getBlockEntity(sample.pos) instanceof CrookedBlockEntity dent))return false;
        if(dent.isWallImpact())return true; // An intervening dash takes ownership of that wall block.
        var state=Block.getStateFromRawId(sample.state);
        if(sample.depth==0)dent.setRoarStructure(state,sample.push,sample.pitch,sample.roll,sample.since,sample.until);
        else dent.setRoarPresentation(state,sample.depth,sample.pitch,sample.roll,sample.since,sample.until);
        return true;
    }
    private static void reset(ClientWorld world){if(active!=world){waiting.clear();active=world;}}
}
