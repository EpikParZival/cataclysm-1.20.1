package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.rts.client.RtsClient;

@Mixin(value=MinecraftClient.class,priority=1100)
public abstract class RtsInputMixin {
    @Inject(method="doAttack",at=@At("HEAD"),cancellable=true)
    private void cataclysm$select(CallbackInfoReturnable<Boolean> cir){if(RtsClient.click(true))cir.setReturnValue(false);}
    @Inject(method="doItemUse",at=@At("HEAD"),cancellable=true)
    private void cataclysm$cancel(CallbackInfo ci){if(RtsClient.click(false))ci.cancel();}
    @Inject(method="handleBlockBreaking",at=@At("HEAD"),cancellable=true)
    private void cataclysm$noMining(boolean breaking,CallbackInfo ci){if(RtsClient.selecting())ci.cancel();}
}
