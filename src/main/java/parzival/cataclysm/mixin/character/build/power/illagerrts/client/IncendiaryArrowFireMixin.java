package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.illagerrts.client.IncendiaryArrowFire;
import parzival.cataclysm.character.build.power.illagerrts.raid.IncendiaryArrows;

@Mixin(EntityRenderDispatcher.class)
public abstract class IncendiaryArrowFireMixin {
    /** Replace one entity's world fire draw; never change burning, collision or the first-person overlay. */
    @WrapOperation(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/render/entity/EntityRenderDispatcher;renderFire(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/entity/Entity;)V"))
    private void cataclysm$burnArrowhead(EntityRenderDispatcher renderer, MatrixStack matrices,
            VertexConsumerProvider consumers,Entity entity,Operation<Void> vanilla,@Local(argsOnly=true,ordinal=1) float tickDelta){
        if(entity instanceof PersistentProjectileEntity arrow && IncendiaryArrows.hasFireTrail(arrow) && arrow.isOnFire()){
            IncendiaryArrowFire.draw(arrow,tickDelta,matrices,consumers);
        }else vanilla.call(renderer,matrices,consumers,entity);
    }
}
