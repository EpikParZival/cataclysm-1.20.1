package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

/** Vanilla crossbow loading/firing, with a skyward aim instead of a living attack target. */
@Mixin(PillagerEntity.class)
public abstract class VictoryCrossbowMixin {
    @Inject(method="shoot(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/projectile/ProjectileEntity;F)V",at=@At("HEAD"),cancellable=true)
    private void cataclysm$shootCelebration(LivingEntity target,ItemStack bow,ProjectileEntity projectile,float spread,CallbackInfo ci){
        PillagerEntity self=(PillagerEntity)(Object)this;
        if(parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamerVolley.shoot(self,target,projectile)){ci.cancel();return;}
        parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.projectile(self,projectile);
        if(parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.active(self)&&bow.hasNbt()&&bow.getNbt().contains("RaidVolleyAim")){
            var n=bow.getSubNbt("RaidVolleyAim");var aim=new net.minecraft.util.math.Vec3d(n.getDouble("X"),n.getDouble("Y"),n.getDouble("Z"));
            parzival.cataclysm.character.build.power.illagerrts.raid.RaidFireSupport.shootVolley(self,projectile,aim,spread);ci.cancel();return;
        }
        if(RaidAftermath.active(self)&&target==null&&projectile instanceof FireworkRocketEntity){
            double angle=Math.toRadians(self.getYaw()+spread);
            projectile.setVelocity(-Math.sin(angle)*0.03,1,Math.cos(angle)*0.03,1.6F,0);
            ci.cancel();
        }
    }
}
