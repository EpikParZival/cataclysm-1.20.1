package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Lets us replay a renderer's own sizing onto a scratch matrix.
 *
 * <p>Measuring a model's head in model units is only half an answer: several renderers resize what
 * they draw, and a giant is the extreme case — {@code GiantEntityRenderer} scales a plain zombie
 * model by six, so a head measured at 1.6 blocks is actually drawn at around eleven. Reading the
 * transform rather than assuming it keeps ghasts (4.5×), slimes, and anything modded honest too.</p>
 */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererScaleInvoker {

    @Invoker("scale")
    void cataclysm$scale(LivingEntity entity, MatrixStack matrices, float tickDelta);
}
