package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.render.FirstPersonFormHand;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphDrawnBackItem;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Every morph hook on {@code HeldItemRenderer}: what a form shows in first person.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code FirstPersonArmMorphScopeMixin}, {@code MobFormHandMixin}, {@code FirstPersonMorphBackItemMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMorphMixin {

    // ================================================================================================
    // FirstPersonArmMorphScopeMixin
    // ================================================================================================
    /*
     * Marks the first-person arm as a body being drawn, the way {@link PlayerEntityRendererMorphScopeMixin}
     * marks the whole body.
     *
     * <p>Artifacts draws a glove on the first-person arm at the end of {@code renderRightArm} /
     * {@code renderLeftArm}, from the trinket list {@code TrinketComponentBorrowedMixin} answers. That list
     * leaves the wearer's own trinkets out only while a body is being drawn, and the arm was never counted as
     * one — so a disguised arm wore the wearer's power glove and the borrowed vampiric glove together. Only
     * the wearer sees their own first-person arm, which is why nobody else did.</p>
     *
     * <p>Wrapped at vanilla's two call sites rather than inside the arm methods, so the mark is up before
     * anything injected into them runs and still up when Artifacts' glove is drawn at their end. The
     * transformation's own arm passes run inside the same call and are covered by it.</p>
     */

    @WrapOperation(method = {"renderArm", "renderArmHoldingItem"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/PlayerEntityRenderer;renderRightArm(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/network/AbstractClientPlayerEntity;)V"))
    private void cataclysm$scopeRightArm(PlayerEntityRenderer renderer, MatrixStack matrices,
                                         VertexConsumerProvider consumers, int light,
                                         AbstractClientPlayerEntity player, Operation<Void> original) {
        MorphRenderScopes.pushRender();
        try {
            original.call(renderer, matrices, consumers, light, player);
        } finally {
            MorphRenderScopes.popRender();
        }
    }

    @WrapOperation(method = {"renderArm", "renderArmHoldingItem"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/PlayerEntityRenderer;renderLeftArm(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/network/AbstractClientPlayerEntity;)V"))
    private void cataclysm$scopeLeftArm(PlayerEntityRenderer renderer, MatrixStack matrices,
                                        VertexConsumerProvider consumers, int light,
                                        AbstractClientPlayerEntity player, Operation<Void> original) {
        MorphRenderScopes.pushRender();
        try {
            original.call(renderer, matrices, consumers, light, player);
        } finally {
            MorphRenderScopes.popRender();
        }
    }

    // ================================================================================================
    // MobFormHandMixin
    // ================================================================================================
    /*
     * Neither a mob form nor a block form holds anything in view.
     *
     * <p>A held item belongs to a player's hand, and while the body is a fox or a furnace there is no hand
     * for it to be in: a sword floating in the middle of the view gives the game away. So a held item is
     * not drawn in first person, while an empty hand goes on to be drawn as the form's own —
     * nothing for a block, the arm or paw for a mob ({@code FirstPersonFormHand}).</p>
     *
     * <p>Drawing only, and only for the wearer's own view. What is actually held is untouched: the item still
     * swings, still mines, still hits (bar a block form, which can do none of it), and everybody else still
     * sees it in the form's mouth or claw through {@code HeldItemMorphAppearanceMixin}.</p>
     *
     * <p>Also marks where vanilla poses an empty arm, so a form whose hand is folded arms can draw them in
     * the middle of the view rather than on the arm's side ({@code FirstPersonFormHand.drawFolded}).</p>
     */

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noHandInMobForm(AbstractClientPlayerEntity player, float tickDelta, float pitch,
                                           Hand hand, float swingProgress, ItemStack item,
                                           float equipProgress, MatrixStack matrices,
                                           VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        // The wearer's own view only: this renderer draws nobody else's hands.
        if (player != MinecraftClient.getInstance().player || item.isEmpty()) return;
        if (player instanceof MorphHolder holder
                && FirstPersonFormHand.replacesArm(holder.cataclysm$getMorph())) {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmHoldingItem", at = @At("HEAD"))
    private void cataclysm$armPoseStarted(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                          float equipProgress, float swingProgress, Arm arm, CallbackInfo ci) {
        FirstPersonFormHand.armPoseStarted(matrices, equipProgress, swingProgress);
    }

    @Inject(method = "renderArmHoldingItem", at = @At("RETURN"))
    private void cataclysm$armPoseEnded(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                        float equipProgress, float swingProgress, Arm arm, CallbackInfo ci) {
        FirstPersonFormHand.armPoseEnded();
    }

    // ================================================================================================
    // FirstPersonMorphBackItemMixin
    // ================================================================================================
    /*
     * The same borrowed back-slot model, in the wearer's own view.
     *
     * <p>Separate from the third-person mixin because first person is an entirely different renderer with
     * its own arm handling — vanilla shares no code between them — and a disguise that only its audience
     * could see would be a strange half of the feature.</p>
     */

    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack cataclysm$drawnBackWeapon(ItemStack held, AbstractClientPlayerEntity player,
                                                float tickDelta, float pitch, Hand hand) {
        // Main hand only: the off-hand is its own borrowed slot and must not be handed the back weapon.
        return hand == Hand.MAIN_HAND ? MorphDrawnBackItem.substitute(player, held) : held;
    }
}
