package parzival.cataclysm.mixin.egghunt;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.egghunt.events.EggHuntHandler;

@Mixin(net.minecraft.entity.player.PlayerInventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @Inject(method = "markDirty", at = @At("TAIL"))
    private void egghunt$markEggStateDirty(CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            EggHuntHandler.markEggStateDirty(serverPlayer.getServer());
        }
    }
}
