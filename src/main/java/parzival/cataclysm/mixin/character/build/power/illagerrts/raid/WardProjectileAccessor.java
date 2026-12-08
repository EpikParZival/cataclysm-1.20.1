package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ProjectileEntity.class)
public interface WardProjectileAccessor {
    @Invoker("canHit") boolean cataclysm$canHit(Entity entity);
}
