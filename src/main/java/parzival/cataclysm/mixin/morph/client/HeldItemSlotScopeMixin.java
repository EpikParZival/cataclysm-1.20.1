package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.client.render.MorphGearSlotContext;

/**
 * Names the hand being drawn, so a held item is rimmed only when it changes.
 *
 * <p>{@code renderItem} is handed an {@code Arm} rather than a slot, and which hand that is depends on
 * the wearer's handedness — a left-handed player's main hand is the left arm. Resolved against the
 * entity rather than assumed, because assuming it would silently swap the two for anybody left-handed
 * and produce a rim on the wrong item.</p>
 */
@Mixin(HeldItemFeatureRenderer.class)
public class HeldItemSlotScopeMixin {

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void cataclysm$markHand(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                    Arm arm, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                    int light, CallbackInfo ci) {
        MorphGearSlotContext.push(arm == entity.getMainArm()
                ? EquipmentSlot.MAINHAND
                : EquipmentSlot.OFFHAND);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void cataclysm$clearHand(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                     Arm arm, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                     int light, CallbackInfo ci) {
        MorphGearSlotContext.pop();
    }
}
