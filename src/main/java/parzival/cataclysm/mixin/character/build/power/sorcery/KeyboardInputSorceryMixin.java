package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;

/**
 * Paralysed by a stun blast, or held by a parry, the keys move you nowhere. Taken after they are read, so
 * nothing else that reads them first is surprised. Held, you may still jump: that is how a hold is broken.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputSorceryMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void cataclysm$paralysed(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        SorceryClient.lockInput((Input) (Object) this);
    }
}
