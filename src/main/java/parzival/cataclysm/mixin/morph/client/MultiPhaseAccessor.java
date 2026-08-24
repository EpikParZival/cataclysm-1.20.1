package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** First hop from a render layer to the texture it draws with. See {@code RenderLayerTextures}. */
@Mixin(RenderLayer.MultiPhase.class)
public interface MultiPhaseAccessor {

    @Accessor("phases")
    RenderLayer.MultiPhaseParameters cataclysm$getPhases();
}
