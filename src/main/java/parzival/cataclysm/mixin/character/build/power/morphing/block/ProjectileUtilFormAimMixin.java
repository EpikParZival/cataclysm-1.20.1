package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormShape;

/**
 * The crosshair finds a block form by the block's outline, not by the wearer's box.
 *
 * <p>The box is the whole block space, so a button form was aimed at from anywhere in its block:
 * its outline showed, and it could be clicked and broken, with the crosshair on the empty air beside
 * it. This is the one place the crosshair tests entities, and a block form is tested as the bounds of
 * its outline instead ({@link BlockFormShape#outlineBoxFor}).</p>
 */
@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilFormAimMixin {

    @WrapOperation(method = "raycast(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;D)Lnet/minecraft/util/hit/EntityHitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getBoundingBox()Lnet/minecraft/util/math/Box;"))
    private static Box cataclysm$aimAtTheBlock(Entity entity, Operation<Box> original) {
        if (entity instanceof PlayerEntity player && player instanceof MorphHolder holder) {
            MorphState worn = holder.cataclysm$getMorph();
            if (worn != null && worn.kind() == MorphState.Kind.BLOCK) {
                return BlockFormShape.outlineBoxFor(player, worn.blockState());
            }
        }
        return original.call(entity);
    }
}
