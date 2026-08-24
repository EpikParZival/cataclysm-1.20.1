package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.client.render.MorphGearSlotContext;

/**
 * Names the armour slot being drawn, so a transformation can rim only the pieces that change.
 *
 * <p>{@code renderArmor} is private and is called once per slot from the feature renderer's own loop,
 * which makes it the one place that knows both which piece is being drawn and that it is about to be
 * drawn. Every armour layer shares a texture, so nothing downstream could work this out for itself.</p>
 */
@Mixin(ArmorFeatureRenderer.class)
public class ArmorSlotScopeMixin {

    /**
     * Also the one place that can refuse to draw a piece the imitated player keeps hidden.
     *
     * <p>ArmorHide used to be applied by blanking the slot when the loadout was read, which stopped
     * working the moment borrowed gear became real: a blanked piece has no armour points and no
     * enchantments, so imitating somebody who hides their leggings left you fighting in bare legs.
     * They are still <em>wearing</em> leggings. So the stack is carried in full and refused here, at
     * the draw — which is where ArmorHide itself refuses its owner's.</p>
     */
    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private void cataclysm$hideBorrowed(net.minecraft.client.util.math.MatrixStack matrices,
                                        net.minecraft.client.render.VertexConsumerProvider vertexConsumers,
                                        net.minecraft.entity.LivingEntity entity,
                                        EquipmentSlot slot, int light,
                                        net.minecraft.client.render.entity.model.BipedEntityModel model,
                                        CallbackInfo ci) {
        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return;
        if (!(player instanceof parzival.cataclysm.morph.MorphHolder holder)) return;

        parzival.cataclysm.morph.MorphState override =
                parzival.cataclysm.morph.client.render.MorphFormOverride.get();
        parzival.cataclysm.morph.MorphState state =
                override != null ? override : holder.cataclysm$getMorph();

        if (state.kind() != parzival.cataclysm.morph.MorphState.Kind.PLAYER || state.profile() == null) return;

        if (holder.cataclysm$getLoadoutFor(state.profile().getId()).isHidden(slot)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmor", at = @At("HEAD"))
    private void cataclysm$markSlot(net.minecraft.client.util.math.MatrixStack matrices,
                                    net.minecraft.client.render.VertexConsumerProvider vertexConsumers,
                                    net.minecraft.entity.LivingEntity entity,
                                    EquipmentSlot slot, int light,
                                    net.minecraft.client.render.entity.model.BipedEntityModel model,
                                    CallbackInfo ci) {
        MorphGearSlotContext.push(slot);
    }

    @Inject(method = "renderArmor", at = @At("RETURN"))
    private void cataclysm$clearSlot(net.minecraft.client.util.math.MatrixStack matrices,
                                     net.minecraft.client.render.VertexConsumerProvider vertexConsumers,
                                     net.minecraft.entity.LivingEntity entity,
                                     EquipmentSlot slot, int light,
                                     net.minecraft.client.render.entity.model.BipedEntityModel model,
                                     CallbackInfo ci) {
        MorphGearSlotContext.pop();
    }
}
