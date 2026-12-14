package parzival.cataclysm.compat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ModContainer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Applies the ETF compatibility mixin that fits the installed ETF, and nothing when ETF is missing or has an
 * interface this mod does not know.
 *
 * <p>Those mixins implement an interface that lives in ETF's jar. Without the gate, a pack without ETF
 * would fail to load the class at all — so unlike {@link ArmorHideCompat}, which can be reflective and
 * answer "no" when the mod is missing, this one has to be decided before the class is touched.</p>
 *
 * <h2>Two shapes of {@code ETFVertexConsumer}</h2>
 * <p>ETF 7.2 changed the interface: the provider it hands around is its own {@code URenderTypeToVertexConsumer}
 * now, not Minecraft's {@code VertexConsumerProvider}. A class implementing the old shape on 7.2 is called for
 * methods it does not have, and a transformation crashes. So there is one mixin per shape —
 * {@code FormClipVertexConsumerEtfMixin} for 7.1, {@code FormClipVertexConsumerEtf72Mixin} for 7.2 — and this
 * plugin reads ETF's interface from its jar and applies the one whose four methods match it exactly, by name and
 * descriptor. Not by version number: a later ETF that changes the interface again gets neither, and a warning
 * (a skin's emissive layer then does not show during a transformation), rather than a crash.</p>
 *
 * <p>The 7.2 mixin cannot say {@code implements ETFVertexConsumer}, because the stub it compiles against is
 * 7.1's; {@link #postApply} adds the interface to the class instead.</p>
 */
public class EtfMixinPlugin implements IMixinConfigPlugin {

    private static final String ETF = "entity_texture_features";

    /** ETF's marker interface, as an internal name. */
    private static final String INTERFACE = "traben/entity_texture_features/utils/ETFVertexConsumer";

    private static final String MIXIN_71 = "FormClipVertexConsumerEtfMixin";
    private static final String MIXIN_72 = "FormClipVertexConsumerEtf72Mixin";

    private static final String ETF_TEXTURE = "traben/entity_texture_features/features/texture_handlers/ETFTexture";
    private static final String ETF_PROVIDER = "traben/entity_texture_features/utils/URenderTypeToVertexConsumer";

    private static final Logger LOGGER = LoggerFactory.getLogger("cataclysm");

    /** The simple name of the mixin that fits the installed ETF; null applies neither. */
    private String chosen;

    @Override
    public void onLoad(String mixinPackage) {
        chosen = FabricLoader.getInstance().getModContainer(ETF).map(EtfMixinPlugin::choose).orElse(null);
    }

    private static String choose(ModContainer etf) {
        MappingResolver names = FabricLoader.getInstance().getMappingResolver();
        String vertexConsumerProvider = runtimeName(names, "net.minecraft.class_4597");
        String renderLayer = runtimeName(names, "net.minecraft.class_1921");

        Set<String> found = readAbstractMethods(etf);
        String chosen = null;
        if (shape(vertexConsumerProvider, renderLayer).equals(found)) chosen = MIXIN_71;
        else if (shape(ETF_PROVIDER, renderLayer).equals(found)) chosen = MIXIN_72;

        String version = etf.getMetadata().getVersion().getFriendlyString();
        if (chosen == null) {
            LOGGER.warn("ETF {} has a vertex-consumer interface Cataclysm's ETF compat does not know: a skin's"
                    + " emissive layer will not show during a transformation", version);
        } else {
            LOGGER.info("ETF {}: Cataclysm's ETF compat uses {}", version, chosen);
        }
        return chosen;
    }

    /** The interface's four methods, as name plus descriptor, when the provider type is {@code provider}. */
    private static Set<String> shape(String provider, String renderLayer) {
        return Set.of(
                "etf$getETFTexture()L" + ETF_TEXTURE + ";",
                "etf$getProvider()L" + provider + ";",
                "etf$getRenderLayer()L" + renderLayer + ";",
                "etf$initETFVertexConsumer(L" + provider + ";L" + renderLayer + ";)V");
    }

    /** A Minecraft class's internal name in this environment: intermediary in a pack, Yarn in the dev run. */
    private static String runtimeName(MappingResolver names, String intermediary) {
        return names.mapClassName("intermediary", intermediary).replace('.', '/');
    }

    /** The abstract methods of ETF's interface, read from its jar without loading it; null when unreadable. */
    private static Set<String> readAbstractMethods(ModContainer etf) {
        Optional<Path> file = etf.findPath(INTERFACE + ".class");
        if (file.isEmpty()) return null;
        try {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file.get()))
                    .accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            Set<String> methods = new HashSet<>();
            for (MethodNode method : node.methods) {
                if ((method.access & Opcodes.ACC_ABSTRACT) != 0) methods.add(method.name + method.desc);
            }
            return methods;
        } catch (Exception unreadable) {
            return null;
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return chosen != null && mixinClassName.endsWith("." + chosen);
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
        if (mixinClassName.endsWith("." + MIXIN_72) && !targetClass.interfaces.contains(INTERFACE)) {
            targetClass.interfaces.add(INTERFACE);
        }
    }
}
