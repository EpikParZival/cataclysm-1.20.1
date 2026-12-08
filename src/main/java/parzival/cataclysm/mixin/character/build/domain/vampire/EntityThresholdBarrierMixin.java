package parzival.cataclysm.mixin.character.build.domain.vampire;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.Dwelling;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdBarriers;

import java.util.ArrayList;
import java.util.List;

/**
 * The homes that bar Scott are solid to him — see {@link ThresholdBarriers}.
 *
 * <p>Extends the list of entity collision shapes {@code adjustMovementForCollisions} gathers once per move and
 * then uses for both the plain move and the step-up attempt, so the barrier behaves like any other solid
 * thing: he walks into it and stops, lands on it and stands. Common, because the client (his own movement) and
 * the server (checking that movement) must agree, or the server would correct him back.</p>
 *
 * <p>Costs nothing for anyone but Scott: every other entity leaves at the {@code instanceof}, every other
 * player at an empty list.</p>
 */
@Mixin(Entity.class)
public abstract class EntityThresholdBarrierMixin {

    @ModifyExpressionValue(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntityCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"))
    private List<VoxelShape> cataclysm$thresholdBarriers(List<VoxelShape> collisions, Vec3d movement) {
        if (!((Object) this instanceof PlayerEntity player)) return collisions;

        List<Dwelling> homes = ThresholdBarriers.homesFor(player);
        if (homes.isEmpty()) return collisions;

        Box current = player.getBoundingBox();
        // Stretched up by the step height too: the step-up attempt reuses this same list.
        Box swept = current.stretch(movement).stretch(0.0D, player.getStepHeight(), 0.0D);
        List<VoxelShape> barriers = ThresholdBarriers.shapes(player.getWorld(), homes, current, swept);
        if (barriers.isEmpty()) return collisions;

        List<VoxelShape> combined = new ArrayList<>(collisions.size() + barriers.size());
        combined.addAll(collisions);
        combined.addAll(barriers);
        return combined;
    }
}
