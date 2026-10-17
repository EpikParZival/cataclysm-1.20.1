package parzival.cataclysm.compat;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Applies {@code cataclysm.bewitchment.mixins.json} only when Bewitchment is installed — the test profile and
 * the dev runs do not have it, and a mixin into a class that is not there must not be attempted at all.
 *
 * <p>It also checks the one thing {@code require = 0} would otherwise keep quiet: after applying, it looks
 * inside Bewitchment's {@code handleVampireDamage} for the call to our handler, and warns if it is not there.
 * A hook that silently does not land is exactly the failure this mod has been bitten by before.</p>
 */
public class BewitchmentMixinPlugin implements IMixinConfigPlugin {

    private static final String BEWITCHMENT = "bewitchment";
    private static final String WARD_METHOD = "handleVampireDamage";
    private static final String WARD_HANDLER = "cataclysm$scottPaysNoBlood";

    // Not Cataclysm.LOGGER: this runs during mixin setup, before the mod's own classes should be loaded.
    private static final Logger LOGGER = LoggerFactory.getLogger("cataclysm");

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return FabricLoader.getInstance().isModLoaded(BEWITCHMENT);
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
        if (!mixinClassName.endsWith("BewitchmentBloodWardMixin")) return;

        for (MethodNode method : targetClass.methods) {
            if (!WARD_METHOD.equals(method.name)) continue;
            for (AbstractInsnNode instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.name.contains(WARD_HANDLER)) {
                    return;
                }
            }
        }
        LOGGER.warn("[Scott] Bewitchment's death ward ({}#{}) was not hooked. Scott will still spend blood to "
                + "survive killing blows. Has Bewitchment changed?", targetClassName, WARD_METHOD);
    }
}
