package parzival.cataclysm.compat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.character.build.power.illagerrts.raid.DuskbinderDefenses;

/** Enchancement's Brimstone is a stationary arrow entity that traces a fresh 256-block beam on each tick. */
public final class BrimstoneWardCompat {
    private BrimstoneWardCompat() {}

    public interface Ray {
        void cataclysm$aim(float yaw,float pitch,boolean returned);
    }

    public static final Identifier ID=new Identifier("enchancement","brimstone");
    public static boolean available(){return Registries.ENTITY_TYPE.containsId(ID);}

    /** Spawn Enchancement's own charged beam, with its native damage and render entity, for the showcase. */
    @Nullable public static PersistentProjectileEntity fire(ServerWorld w,LivingEntity shooter,Vec3d from,Vec3d direction,double damage){
        if(!available()||direction.lengthSquared()<1E-8)return null;
        var entity=Registries.ENTITY_TYPE.get(ID).create(w);
        if(!(entity instanceof PersistentProjectileEntity ray)||!(entity instanceof Ray control))return null;
        Vec3d dir=direction.normalize();
        float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        float pitch=(float)-Math.toDegrees(Math.asin(MathHelper.clamp(dir.y,-1,1)));
        ray.setPosition(from.x,from.y,from.z);
        ray.setOwner(shooter);ray.setNoGravity(true);ray.setDamage(damage);
        control.cataclysm$aim(yaw,pitch,false);
        return w.spawnEntity(ray)?ray:null;
    }

    public static boolean isBrimstone(Entity entity){return entity instanceof Ray;}

    public static DuskbinderDefenses.SurfaceHit contact(ServerWorld world,PersistentProjectileEntity ray){
        Vec3d from=ray.getPos(),end=from.add(ray.getRotationVector().multiply(256));
        var hit=DuskbinderDefenses.firstContact(world,from,end);
        if(hit==null)return null;
        return world.raycast(new RaycastContext(from,hit.point(),RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,ray)).getType()==HitResult.Type.MISS?hit:null;
    }

    /** All damage, visuals, beam width, timing and damage-type behavior come from the original mod. */
    public static void reflect(ServerWorld world,PersistentProjectileEntity ray,DuskbinderDefenses.SurfaceHit hit){
        var direction=ray.getRotationVector().normalize();
        DuskbinderDefenses.recordImpact(world,hit,ray.getOwner() instanceof LivingEntity l?l:null,ray.getUuid());
        if(!(ray.getType().create(world) instanceof PersistentProjectileEntity returned) || !(returned instanceof Ray control))return;
        // Move a fraction toward the shooter rather than along the surface normal: this is an exact reverse ray.
        Vec3d start=hit.point().subtract(direction.multiply(.06));
        returned.setPosition(start.x,start.y,start.z);
        returned.setOwner(hit.caster());
        returned.setDamage(ray.getDamage());
        returned.setNoGravity(true);
        // Vanilla getRotationVector uses the mod's tracked forced angles, not the projectile velocity.
        control.cataclysm$aim(ray.getYaw()+180F,-ray.getPitch(),true);
        world.spawnEntity(returned);
    }
}
