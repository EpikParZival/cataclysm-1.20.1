package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.AnimalModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Asks a model which of its parts are the head.
 *
 * <p>This is the only general source for where a mob's face is actually <em>drawn</em>. Vanilla's
 * eye height is a gameplay number — a horse's is 95% of a 1.6 hitbox, which lands in its neck — and
 * no arithmetic on the hitbox recovers the art. The model knows, and nearly everything with a head
 * extends {@code AnimalModel}: bipeds, quadrupeds, horses, birds.</p>
 */
@Mixin(AnimalModel.class)
public interface AnimalModelHeadInvoker {

    @Invoker("getHeadParts")
    Iterable<ModelPart> cataclysm$getHeadParts();
}
