package parzival.cataclysm.compat;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the ETF compatibility mixins only when ETF is actually installed.
 *
 * <p>Those mixins implement an interface that lives in ETF's jar. Without the gate, a pack without ETF
 * would fail to load the class at all — so unlike {@link ArmorHideCompat}, which can be reflective and
 * answer "no" when the mod is missing, this one has to be decided before the class is touched.</p>
 */
public class EtfMixinPlugin implements IMixinConfigPlugin {

    private static final String ETF = "entity_texture_features";

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return FabricLoader.getInstance().isModLoaded(ETF);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
