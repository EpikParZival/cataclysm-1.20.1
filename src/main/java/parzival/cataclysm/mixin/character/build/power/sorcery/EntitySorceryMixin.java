package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;

/**
 * The mouse turning you, every frame ({@code changeLookDirection} is what the mouse calls, and nothing
 * else). Paralysed by a stun blast, it does not. In a clash, it turns you heavily, gliding, pulled back by
 * the beam ({@code SorceryClient.look}). Client side only.
 */
@Mixin(Entity.class)
public abstract class EntitySorceryMixin {

    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void cataclysm$paralysed(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if (SorceryClient.look((Entity) (Object) this, cursorDeltaX, cursorDeltaY)) ci.cancel();
    }
}
