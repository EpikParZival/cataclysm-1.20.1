package parzival.cataclysm.mixin.character.type.illager.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.type.illager.rts.RaidAftermath;

/** Vanilla crossbow loading/firing, with a skyward aim instead of a living attack target. */
@Mixin(PillagerEntity.class)
public abstract class VictoryCrossbowMixin {
    @Inject(method="shoot(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/projectile/ProjectileEntity;F)V",at=@At("HEAD"),cancellable=true)
    private void cataclysm$shootCelebration(LivingEntity target,ItemStack bow,ProjectileEntity projectile,float spread,CallbackInfo ci){
        PillagerEntity self=(PillagerEntity)(Object)this;
        if(RaidAftermath.active(self)&&target==null&&projectile instanceof FireworkRocketEntity){
            double angle=Math.toRadians(self.getYaw()+spread);
            projectile.setVelocity(-Math.sin(angle)*0.03,1,Math.cos(angle)*0.03,1.6F,0);
            ci.cancel();
        }
    }
}
