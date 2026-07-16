package parzival.cataclysm.mixin.hurling.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingPinning;

@Mixin(Entity.class)
public abstract class PinnedClientEntityMoveMixin {
    @SuppressWarnings("ConstantValue")
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void cataclysm$cancelPinnedClientMovement(MovementType movementType, Vec3d movement, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof ClientPlayerEntity player)) return;
        if (!HurlingPinning.isPlayerPinned(player)) return;

        Vec3d pinnedPosition = HurlingPinning.getPinnedPosition(player);
        if (pinnedPosition != null) {
            player.setPosition(pinnedPosition.x, pinnedPosition.y, pinnedPosition.z);
            player.prevX = pinnedPosition.x;
            player.prevY = pinnedPosition.y;
            player.prevZ = pinnedPosition.z;
        }

        player.setVelocity(Vec3d.ZERO);
        ci.cancel();
    }
}
