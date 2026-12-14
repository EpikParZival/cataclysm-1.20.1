package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryFall;

/**
 * Your own view, knocked out of the air by a stun (2026-12-13): rolled with your fall, right after the world's view is
 * tilted the way a hurt tilts it ({@code SorceryFall.tiltView}). Only the world's: the hand, drawn with a tilt of its
 * own, stays where it is on the screen, as it does in any roll of the view.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererSorceryMixin {

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;tiltViewWhenHurt(Lnet/minecraft/client/util/math/MatrixStack;F)V"))
    private void cataclysm$tumble(GameRenderer renderer, MatrixStack matrices, float tickDelta, Operation<Void> original) {
        original.call(renderer, matrices, tickDelta);
        SorceryFall.tiltView(matrices, tickDelta);
    }
}
