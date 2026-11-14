package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.model.Model;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.CamelEntityModel;
import net.minecraft.client.render.entity.model.CompositeEntityModel;
import net.minecraft.client.render.entity.model.LlamaEntityModel;
import net.minecraft.client.render.entity.model.RabbitEntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModelWithChildTransform;
import net.minecraft.client.render.entity.model.TintableAnimalModel;
import net.minecraft.client.render.entity.model.TintableCompositeModel;
import net.minecraft.client.render.entity.model.TurtleEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.client.render.FirstPersonFormHand;

/**
 * Tells the first-person hand which layers a mob's models are drawn in, and with what tint.
 *
 * <p>Only while the hand draws its form once, unseen ({@code FirstPersonFormHand.dryRun}); every
 * other draw passes straight through. That is how a villager's hand gets its profession's sleeves, a
 * tinted fish its colour, a backported cow variant its own texture and model: whatever the renderer
 * and its features drew the model in, the hand is drawn in too.</p>
 *
 * <p>On the models rather than their parts because Entity Model Features replaces a remodelled mob's
 * parts with its own, which never run vanilla's part drawing, while keeping vanilla's model classes.
 * These are every vanilla entity model that draws itself: the bases most models extend, and the few
 * that draw themselves their own way. A tinted model passes its tint on to the base it extends, which
 * is reached second, so the tint is what is kept.</p>
 */
@Mixin({SinglePartEntityModel.class, SinglePartEntityModelWithChildTransform.class, AnimalModel.class,
        CompositeEntityModel.class, TintableAnimalModel.class, TintableCompositeModel.class,
        CamelEntityModel.class, LlamaEntityModel.class, RabbitEntityModel.class, TurtleEntityModel.class})
public abstract class ModelDrawnMixin {

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"))
    private void cataclysm$drawn(MatrixStack matrices, VertexConsumer vertices, int light, int overlay,
                                 float red, float green, float blue, float alpha, CallbackInfo ci) {
        FirstPersonFormHand.modelDrawn((Model) (Object) this, vertices, light, red, green, blue, alpha);
    }
}
