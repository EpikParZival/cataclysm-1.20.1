package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import parzival.cataclysm.index.CataclysmParticles;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallGravity;

/** A shallow visual depression under each marked combatant. Collision and the server eye position stay unchanged. */
public final class StarfallSoulSink {
    private static final Map<LivingEntity, Pose> poses = new IdentityHashMap<>();
    private static final ArrayList<LivingEntity> emitting = new ArrayList<>();
    private static int cursor;

    private StarfallSoulSink() {}

    private static final class Pose {
        float previous, weight;
        double depth(float dt, LivingEntity e) {
            double q = MathHelper.lerp(MathHelper.clamp(dt, 0, 1), previous, weight);
            return q*q*(3-2*q) * Math.min(.16, e.getHeight()*.15);
        }
    }

    /** Called only when the server's mark changes or the client starts tracking an entity. */
    public static void track(LivingEntity e) {
        if (e.getWorld() instanceof ClientWorld && StarfallGravity.pulled(e)) poses.computeIfAbsent(e, unused -> new Pose());
        // On unmark the existing pose will rise smoothly during the next few ticks.
    }

    public static void register() {
        ClientEntityEvents.ENTITY_LOAD.register((e, w) -> { if (e instanceof LivingEntity living) track(living); });
        ClientEntityEvents.ENTITY_UNLOAD.register((e, w) -> poses.remove(e));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { poses.clear(); emitting.clear(); cursor = 0; });
        ClientTickEvents.END_WORLD_TICK.register(StarfallSoulSink::tick);
    }

    public static double depth(Entity e, float tickDelta) {
        Pose p = poses.get(e);
        return p == null ? 0 : p.depth(tickDelta, (LivingEntity)e);
    }

    /** The Duskbinder fang and Starfall may overlap. Both move the same visual body and camera. */
    public static double renderDepth(Entity e, float tickDelta) {
        return Math.max(DuskbinderVisuals.sink(e,tickDelta), depth(e,tickDelta));
    }

    private static boolean grounded(ClientWorld world, LivingEntity e) {
        if (!e.isAlive() || e.hasVehicle() || e.isSleeping() || e.isTouchingWater() || e.isInLava()
                || e.isInSwimmingPose() || e.isFallFlying() || e instanceof PlayerEntity player && player.getAbilities().flying)
            return false;
        if (e.isOnGround()) return true;
        // Stationary remote mobs do not always have a current onGround bit. Check just below
        // the feet so a slab, stair or ledge works without detecting a wall beside the body.
        Box b = e.getBoundingBox();
        double pad = Math.min(e.getWidth()*.16,.07);
        return world.getBlockCollisions(e, new Box(b.minX+pad,b.minY-.055,b.minZ+pad,
                b.maxX-pad,b.minY+.002,b.maxZ-pad)).iterator().hasNext();
    }

    private static void tick(ClientWorld world) {
        if (poses.isEmpty()) return;
        var client = MinecraftClient.getInstance();
        Vec3d eye = client.gameRenderer.getCamera().getPos();
        var mode = client.options.getParticles().getValue();
        int period = mode==ParticlesMode.ALL ? 4 : mode==ParticlesMode.DECREASED ? 7 : 12;
        emitting.clear();
        for (Iterator<Map.Entry<LivingEntity,Pose>> it=poses.entrySet().iterator();it.hasNext();) {
            var entry=it.next(); var e=entry.getKey(); var pose=entry.getValue();
            if(e.getWorld()!=world || e.isRemoved()){it.remove();continue;}
            boolean pulled=StarfallGravity.pulled(e);
            boolean supported=pulled && grounded(world,e);
            pose.previous=pose.weight;
            pose.weight = supported ? Math.min(1,pose.weight+1F/9) : Math.max(0,pose.weight-1F/6);
            if(!pulled && pose.weight==0 && pose.previous==0){it.remove();continue;}
            if(supported && pose.weight>.18F && e.squaredDistanceTo(eye)<48*48
                    && Math.floorMod(world.getTime()+e.getId(),period)==0) emitting.add(e);
        }
        int count=emitting.size();
        if(count==0)return;
        // In a packed raid, distribute a fixed client-wide particle budget over different feet.
        int limit=Math.min(count,mode==ParticlesMode.ALL ? 8 : mode==ParticlesMode.DECREASED ? 4 : 1);
        int start=Math.floorMod(cursor,count);
        for(int i=0;i<limit;i++) wisp(client,world,emitting.get((start+i)%count));
        cursor=(start+limit)%count;
        emitting.clear();
    }

    private static void wisp(MinecraftClient client, ClientWorld world, LivingEntity e) {
        var random=world.random;
        double angle=random.nextDouble()*2*Math.PI;
        double radius=MathHelper.clamp(e.getWidth()*(.56+.21*random.nextDouble()),.14,1.05);
        double x=Math.cos(angle)*radius,z=Math.sin(angle)*radius;
        double y=Math.min(.57,e.getHeight()*.32)*(.64+.36*random.nextDouble());
        boolean flame=random.nextInt(4)==0;
        var type=flame?ParticleTypes.SOUL_FIRE_FLAME:CataclysmParticles.STARFALL_SOUL;
        var particle=client.particleManager.addParticle(type,e.getX()+x,e.getY()+y,e.getZ()+z,0,0,0);
        if(particle==null)return;
        // Soul sprites converge just inside the ankle, with a small tangential drift.
        double side=random.nextBoolean()?.018:-.018;
        particle.setVelocity(-x*.094-z*side+MathHelper.clamp(e.getX()-e.prevX,-.12,.12)*.55,
                -y*.13, -z*.094+x*side+MathHelper.clamp(e.getZ()-e.prevZ,-.12,.12)*.55);
        particle.setMaxAge(flame?10:12);
        particle.scale(flame?.50F:.79F);
    }
}
