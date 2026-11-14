package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.render.FirstPersonFormHand;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphTransitionRenderer;

/**
 * Every morph hook on {@code PlayerEntityRenderer} at normal priority.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code PlayerEntityRendererMorphScopeMixin}, {@code PlayerEntityRendererFirstPersonBandMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMorphMixin {

    // ================================================================================================
    // PlayerEntityRendererMorphScopeMixin
    // ================================================================================================
    /*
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

    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"))
    private void cataclysm$enterBodyRender(AbstractClientPlayerEntity player, float yaw, float tickDelta,
                                           MatrixStack matrices, VertexConsumerProvider consumers,
                                           int light, CallbackInfo ci) {
        MorphRenderScopes.pushRender();
    }

    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("RETURN"))
    private void cataclysm$exitBodyRender(AbstractClientPlayerEntity player, float yaw, float tickDelta,
                                          MatrixStack matrices, VertexConsumerProvider consumers,
                                          int light, CallbackInfo ci) {
        MorphRenderScopes.popRender();
    }

    // ================================================================================================
    // PlayerEntityRendererFirstPersonBandMixin
    // ================================================================================================
    /*
     * Puts the transformation on the arm you can actually see while it happens.
     *
     * <h2>Why the body's own pass cannot do this</h2>
     * <p>{@code MorphTransitionRenderer.render} deliberately skips your own body in first person: the
     * camera sits inside the model, culling is off, and an additive layer drawn from inside a head blows
     * the whole screen white. So the one viewpoint that never misses a transformation — your own — had no
     * sign of it at all, and the arm simply became somebody else's between two frames.</p>
     *
     * <p>These two methods are where the first-person arm is drawn, one per hand, so hooking both covers
     * left- and right-handed players without having to ask which is which. Vanilla's draw is
     * <b>cancelled</b> while a transformation is running, because the replacement draws both forms clipped
     * against the rims — leaving vanilla's would put a whole undissolved arm underneath the crossfade.
     * Every other frame vanilla draws the arm as usual — unless the wearer is a block or a mob, whose
     * own hand is drawn instead ({@link FirstPersonFormHand}): nothing for a block, its arm or paw for a
     * mob.</p>
     */

    @Inject(method = "renderRightArm", at = @At("HEAD"), cancellable = true)
    private void cataclysm$morphRightArm(MatrixStack matrices, VertexConsumerProvider consumers,
                                         int light, AbstractClientPlayerEntity player,
                                         CallbackInfo ci) {
        if (MorphTransitionRenderer.drawFirstPersonArm(matrices, consumers, light, player, true)
                || FirstPersonFormHand.drawInstead(matrices, consumers, light, player, true)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"), cancellable = true)
    private void cataclysm$morphLeftArm(MatrixStack matrices, VertexConsumerProvider consumers,
                                        int light, AbstractClientPlayerEntity player,
                                        CallbackInfo ci) {
        if (MorphTransitionRenderer.drawFirstPersonArm(matrices, consumers, light, player, false)
                || FirstPersonFormHand.drawInstead(matrices, consumers, light, player, false)) {
            ci.cancel();
        }
    }
}
