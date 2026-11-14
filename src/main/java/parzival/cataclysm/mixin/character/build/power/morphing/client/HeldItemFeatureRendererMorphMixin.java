package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphDrawnBackItem;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Every morph hook on {@code HeldItemFeatureRenderer}: what a form holds, as others see it.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code HeldItemSlotScopeMixin}, {@code HeldItemMorphAppearanceMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMorphMixin {

    // ================================================================================================
    // HeldItemSlotScopeMixin
    // ================================================================================================
    /*
     * Names the hand being drawn, so a held item is rimmed only when it changes.
     *
     * <p>{@code renderItem} is handed an {@code Arm} rather than a slot, and which hand that is depends on
     * the wearer's handedness — a left-handed player's main hand is the left arm. Resolved against the
     * entity rather than assumed, because assuming it would silently swap the two for anybody left-handed
     * and produce a rim on the wrong item.</p>
     */

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void cataclysm$markHand(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                    Arm arm, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                    int light, CallbackInfo ci) {
        MorphRenderScopes.pushGearSlot(arm == entity.getMainArm()
                ? EquipmentSlot.MAINHAND
                : EquipmentSlot.OFFHAND);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void cataclysm$clearHand(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                     Arm arm, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                     int light, CallbackInfo ci) {
        MorphRenderScopes.popGearSlot();
    }

    // ================================================================================================
    // HeldItemMorphAppearanceMixin
    // ================================================================================================
    /*
     * Draws the borrowed back-slot weapon in a disguise's hand, in third person.
     *
     * <p>The item genuinely held is still the wearer's own and still behaves as it should — see
     * {@link MorphDrawnBackItem} for why this one piece of the disguise stops at the model.</p>
     *
     * <p>{@code @ModifyVariable} on the stack argument rather than a redirect on whatever produced it: the
     * held stack arrives here already resolved, and rewriting the argument reaches every path that leads to
     * this renderer without needing to know which of them did the resolving.</p>
     */

    /**
     * The main hand only. {@code renderItem} is called once per hand, and substituting without asking
     * which put the drawn back weapon in both — a borrowed spyglass appeared in the off-hand of a
     * disguise whose off-hand was empty.
     *
     * <p>Resolved against the entity's handedness rather than assumed, for the same reason the slot
     * marker is: a left-handed player's main hand is the left arm, and assuming otherwise swaps the two.</p>
     */
    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack cataclysm$drawnBackWeapon(ItemStack held, LivingEntity entity, ItemStack stack,
                                                ModelTransformationMode mode, Arm arm) {
        if (!(entity instanceof PlayerEntity player)) return held;
        if (arm != entity.getMainArm()) return held;

        return MorphDrawnBackItem.substitute(player, held);
    }
}
