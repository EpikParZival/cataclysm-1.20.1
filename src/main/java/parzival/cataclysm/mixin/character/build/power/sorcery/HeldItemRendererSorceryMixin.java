package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryMendingArms;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryWeaponGlow;

/**
 * Every held item is drawn through here, in first person and in a hand on the body: what a sorcerer
 * holds lights up with their casting arm ({@link SorceryWeaponGlow}).
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererSorceryMixin {

    /** Mending the bubble: both arms raised instead of whatever the hands hold ({@link SorceryMendingArms}). */
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void cataclysm$mendingArms(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate vertexConsumers,
                                       ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (SorceryMendingArms.render((HeldItemRenderer) (Object) this, tickDelta, matrices, vertexConsumers, player, light)) ci.cancel();
    }

    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("TAIL"))
    private void cataclysm$weaponGlow(LivingEntity entity, ItemStack stack, ModelTransformationMode mode, boolean leftHanded,
                                      MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        SorceryWeaponGlow.render(entity, stack, mode, leftHanded, matrices, vertexConsumers);
    }
}
