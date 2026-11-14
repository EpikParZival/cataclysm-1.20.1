package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

/**
 * Names the armour slot being drawn, so a transformation can rim only the pieces that change.
 *
 * <h2>Around the call, not inside the callee</h2>
 * <p>The marker used to be set at the head of {@code renderArmor} and cleared at its return, which is
 * the one method that knows which piece it is drawing. It stopped working for helmet, chestplate and
 * boots the moment a 3D armour pack went in, while leggings kept working — and that split is the
 * diagnosis. EMF takes over {@code renderArmor} for any piece the pack gives a model to, drawing it
 * inside its own head injection and cancelling the rest, so vanilla's body never ran and nothing at its
 * head had happened yet when the geometry went through. The 3D Armour pack models the three outer
 * pieces and leaves leggings to vanilla; leggings rimmed, the others did not. <b>The comparison was
 * right and the marker was never set.</b></p>
 *
 * <p>So the marker is now set by the <em>caller</em>: {@code render} calls {@code renderArmor} four
 * times with the slot as an argument, and the argument is claimed on its way in and released after the
 * call returns — whatever ran, or did not run, in between. Every armour layer shares a texture, so
 * nothing downstream could work the slot out for itself.</p>
 */
@Mixin(ArmorFeatureRenderer.class)
public class ArmorSlotScopeMixin {

    private static final String RENDER =
            "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;"
                    + "ILnet/minecraft/entity/LivingEntity;FFFFFF)V";

    private static final String RENDER_ARMOR =
            "Lnet/minecraft/client/render/entity/feature/ArmorFeatureRenderer;renderArmor("
                    + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;"
                    + "Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/entity/EquipmentSlot;I"
                    + "Lnet/minecraft/client/render/entity/model/BipedEntityModel;)V";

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
    private void cataclysm$hideBorrowed(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                        LivingEntity entity, EquipmentSlot slot, int light,
                                        BipedEntityModel model, CallbackInfo ci) {
        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return;
        if (!(player instanceof parzival.cataclysm.character.build.power.morphing.MorphHolder holder)) return;

        parzival.cataclysm.character.build.power.morphing.MorphState override =
                parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes.formOverride();
        parzival.cataclysm.character.build.power.morphing.MorphState state =
                override != null ? override : holder.cataclysm$getMorph();

        if (state.kind() != parzival.cataclysm.character.build.power.morphing.MorphState.Kind.PLAYER || state.profile() == null) return;

        if (holder.cataclysm$getLoadoutFor(state.profile().getId()).isHidden(slot)) {
            ci.cancel();
        }
    }

    /** The slot argument on its way into each call — the argument is returned untouched. */
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = RENDER_ARMOR), index = 3)
    private EquipmentSlot cataclysm$markSlot(EquipmentSlot slot) {
        MorphRenderScopes.pushGearSlot(slot);
        return slot;
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = RENDER_ARMOR, shift = At.Shift.AFTER))
    private void cataclysm$clearSlot(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                     LivingEntity entity, float limbAngle, float limbDistance, float tickDelta,
                                     float animationProgress, float headYaw, float headPitch, CallbackInfo ci) {
        MorphRenderScopes.popGearSlot();
    }
}
