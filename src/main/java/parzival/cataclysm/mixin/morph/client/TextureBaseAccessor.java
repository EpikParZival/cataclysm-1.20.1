package parzival.cataclysm.mixin.morph.client;

import java.util.Optional;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Last hop to a render layer's texture id.
 *
 * <p>An invoker rather than an accessor because {@code getId()} is a protected method rather than a
 * field, and a layer with no texture legitimately answers empty.</p>
 */
@Mixin(RenderPhase.TextureBase.class)
public interface TextureBaseAccessor {

    @Invoker("getId")
    Optional<Identifier> cataclysm$getId();
}
