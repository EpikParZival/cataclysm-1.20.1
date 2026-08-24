package parzival.cataclysm.mixin.morph;

import net.minecraft.registry.MutableRegistry;
import net.minecraft.registry.Registries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reaches the registry of registries, which is private.
 *
 * <p>Needed to answer "which registry does this variant come from?" without naming the registries.
 * Cat and frog variants were hard-coded, which is fine for vanilla and useless for a mod that adds
 * its own registry-backed variant type — that mob would list nothing. Searching the root instead
 * means any such mod is supported without knowing it exists.</p>
 */
@Mixin(Registries.class)
public interface RegistriesRootAccessor {

    @Accessor("ROOT")
    static MutableRegistry<MutableRegistry<?>> cataclysm$root() {
        throw new AssertionError("Replaced by mixin");
    }
}
