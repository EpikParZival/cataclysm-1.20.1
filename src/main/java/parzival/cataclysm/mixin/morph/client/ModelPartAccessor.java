package parzival.cataclysm.mixin.morph.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Opens up a model part's boxes and its children.
 *
 * <p>A head part's own {@code cuboids} are not the whole story: a horse's head hangs off its neck as
 * a <em>child</em> part, and the neck is what {@code getHeadParts} hands back. Without walking the
 * children, measuring the "head" measures the neck — which is precisely the thing that looked wrong.</p>
 */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {

    @Accessor("cuboids")
    List<ModelPart.Cuboid> cataclysm$getCuboids();

    @Accessor("children")
    Map<String, ModelPart> cataclysm$getChildren();
}
