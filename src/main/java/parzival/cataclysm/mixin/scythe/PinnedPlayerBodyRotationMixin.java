package parzival.cataclysm.mixin.scythe;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(PlayerEntity.class)
public abstract class PinnedPlayerBodyRotationMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$lockPinnedBodyButKeepHeadFree(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        ThrownScytheEntity scythe = ScythePinning.getPinnedScythe(player);
        if (scythe == null) {
            return;
        }

        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);
        float headYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float pitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());

        player.setPitch(pitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = headYaw;
        player.prevHeadYaw = headYaw;
    }
}
