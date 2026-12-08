package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

/** Expanding pale pressure rings; one existing animation packet, no per-particle network traffic. */
public final class RavagerShockwave {
    private static final class Wave{final ClientWorld world;final Vec3d at;final float radius;int age;Wave(ClientWorld world,Vec3d at,float radius){this.world=world;this.at=at;this.radius=radius;}}
    private static final List<Wave> waves=new ArrayList<>();
    private RavagerShockwave(){}
    public static void start(ClientWorld world,Vec3d at,float radius){if(waves.size()<16)waves.add(new Wave(world,at,radius));BeastMoments.shockwave(at,radius);}
    public static void tick(MinecraftClient client){
        var iterator=waves.iterator();while(iterator.hasNext()){
            var wave=iterator.next();if(client.world!=wave.world||++wave.age>14){iterator.remove();continue;}
            double radius=wave.radius*wave.age/14.0;
            for(int i=0;i<48;i++){
                double angle=i*Math.PI/24;double x=Math.cos(angle),z=Math.sin(angle);
                wave.world.addParticle(ParticleTypes.CLOUD,wave.at.x+x*radius,wave.at.y+0.2,wave.at.z+z*radius,x*0.06,0.015,z*0.06);
                if(i%2==0)wave.world.addParticle(ParticleTypes.END_ROD,wave.at.x+x*radius,wave.at.y+1.1,wave.at.z+z*radius,x*0.015,0,z*0.015);
            }
        }
    }
}
