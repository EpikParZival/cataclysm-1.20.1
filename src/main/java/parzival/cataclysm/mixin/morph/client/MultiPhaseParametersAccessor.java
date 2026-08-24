package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Second hop from a render layer to its texture. See {@code RenderLayerTextures}. */
@Mixin(RenderLayer.MultiPhaseParameters.class)
public interface MultiPhaseParametersAccessor {

    @Accessor("texture")
    RenderPhase.TextureBase cataclysm$getTexture();
}
