package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.client.RavagerRidingClient;

@Mixin(MinecraftClient.class)
public abstract class RavagerRiderInputMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void cataclysm$ravagerBite(CallbackInfoReturnable<Boolean> cir) {
        if (RavagerRidingClient.consumeClick((MinecraftClient) (Object) this, RavagerRiding.BITE)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void cataclysm$ravagerRoar(CallbackInfo ci) {
        if (RavagerRidingClient.consumeClick((MinecraftClient) (Object) this, RavagerRiding.ROAR)) ci.cancel();
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void cataclysm$preventMountedMining(boolean breaking, CallbackInfo ci) {
        if (RavagerRidingClient.isRiding((MinecraftClient) (Object) this)) ci.cancel();
    }
}
