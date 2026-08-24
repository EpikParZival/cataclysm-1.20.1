package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.client.render.MorphRenderContext;

/**
 * Marks the stretch where a player's body is being drawn.
 *
 * <p>Exists so a borrowed appearance can be scoped to rendering. {@code getEquippedStack} is asked
 * by plenty of client code that is not drawing anything — the HUD's off-hand slot, Spell Engine
 * working out what is equipped — and answering those with somebody else's kit rearranges the
 * wearer's own interface rather than fooling anyone.</p>
 *
 * <p>{@code PlayerEntityRenderer.render} is the right bracket because every player body goes
 * through it and the morph system never cancels it: player forms are drawn as the wearer's own
 * entity, so the return always runs and the counter cannot leak.</p>
 */
@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMorphScopeMixin {

    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"))
    private void cataclysm$enterBodyRender(AbstractClientPlayerEntity player, float yaw, float tickDelta,
                                           MatrixStack matrices, VertexConsumerProvider consumers,
                                           int light, CallbackInfo ci) {
        MorphRenderContext.push();
    }

    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("RETURN"))
    private void cataclysm$exitBodyRender(AbstractClientPlayerEntity player, float yaw, float tickDelta,
                                          MatrixStack matrices, VertexConsumerProvider consumers,
                                          int light, CallbackInfo ci) {
        MorphRenderContext.pop();
    }
}
