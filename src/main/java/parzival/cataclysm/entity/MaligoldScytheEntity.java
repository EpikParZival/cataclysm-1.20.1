/* package parzival.cataclysm.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

public class MaligoldScytheEntity extends PersistentProjectileEntity {

    public MaligoldScytheEntity(EntityType<? extends MaligoldScytheEntity> entityType, World world) {
        super(entityType, world);
    }

    public MaligoldScytheEntity(World world, LivingEntity owner) {
        super(CataclysmEntities.MALIGOLD_SCYTHE_ENTITY, owner, world);
    }

    @Override
    protected void onEntityHit(EntityHitResult entityHitResult) {
        super.onEntityHit(entityHitResult);

        if (!this.getWorld().isClient) {
            entityHitResult.getEntity().damage(DamageTypes.THROWN(this, this.getOwner()), 8.0F);

            // Spawn cursed flame particles on hit
            for (int i = 0; i < 10; i++) {
                double x = this.getX() + (this.random.nextDouble() - 0.5);
                double y = this.getY() + (this.random.nextDouble() - 0.5);
                double z = this.getZ() + (this.random.nextDouble() - 0.5);
                this.getWorld().addParticle(ParticleTypes.DRAGON_BREATH, x, y, z, 0, 0.1, 0);
            }

            this.discard(); // Remove the entity after hit
        }
    }

    @Override
    protected void onCollision(HitResult hitResult) {
        super.onCollision(hitResult);

        if (!this.getWorld().isClient) {
            this.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();

        if (this.getWorld().isClient) {
            // Spin effect
            this.setYaw(this.getYaw() + 30f);
        }
    }
} */
