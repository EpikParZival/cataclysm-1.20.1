package parzival.cataclysm.mixin.combat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.combat.kinetic.Kinetics;

/**
 * Round every move: where it set out from, and after, where it got, so a body stopped dead by a wall is seen
 * ({@code Kinetics.moved}). At every return, so the no-clip one is seen too (and passed over there).
 */
@Mixin(Entity.class)
public abstract class EntityKineticMixin {

    @Unique
    private Vec3d cataclysm$movedFrom;

    @Inject(method = "move", at = @At("HEAD"))
    private void cataclysm$before(MovementType type, Vec3d movement, CallbackInfo ci) {
        cataclysm$movedFrom = ((Entity) (Object) this).getPos();
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void cataclysm$after(MovementType type, Vec3d movement, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (cataclysm$movedFrom != null) Kinetics.moved(self, type, movement, cataclysm$movedFrom, self.getPos());
    }
}
