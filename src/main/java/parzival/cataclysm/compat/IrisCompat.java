package parzival.cataclysm.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

/**
 * The two questions the renderer has to ask Iris: is a shader pack drawing the world, and is this the
 * shadow pass.
 *
 * <h2>Why each matters</h2>
 * <p><b>The shadow pass</b> draws every entity a second time, from the sun, into the shadow map — through
 * the same {@code EntityRenderDispatcher.render} the world's own pass uses, so through the transformation
 * too, and inside the world render where the glow is being held for {@code WorldRenderEvents.LAST}. Left
 * alone, the band, plate and rays recorded from the sun's point of view were drawn at the end of the frame
 * with the player's camera: a second glow hanging somewhere in the air. The body still transforms in that
 * pass, so its shadow changes with it; only the light is left out, and light casts no shadow.</p>
 *
 * <p><b>A shader pack</b> replaces the programs our render layers name, and chooses what replaces them from
 * which vanilla program was asked for. The band asks for the entity translucent program, which a pack
 * shades like any surface — lit by the sun, dark in shadow — when the band is a light. See
 * {@code MorphTransitionRenderTypes#band}.</p>
 *
 * <h2>Reflective, like the other compat classes</h2>
 * <p>{@code IrisApi} is Iris's own stable API, but a compile-time copy of it cannot be used here the way
 * ETF's interfaces are: {@code getInstance()} is a static method with a body, and in the dev client a stub
 * on the project's classpath can shadow the real class — which would answer "no shaders" forever and hide
 * exactly what this is for. Resolved on first use, on the render thread, long after Iris has started.
 * Anything missing or thrown answers false, which is what the game looks like without Iris anyway.</p>
 */
public final class IrisCompat {

    private static final String API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";

    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("iris");

    @Nullable
    private static MethodHandle shaderPackInUse;

    @Nullable
    private static MethodHandle renderingShadowPass;

    private static boolean resolved;

    private IrisCompat() {
    }

    /** Whether a shader pack is drawing the world right now. False without Iris, or with shaders off. */
    public static boolean shaderPackInUse() {
        return ask(true);
    }

    /** Whether the current draw is Iris's shadow pass. */
    public static boolean renderingShadowPass() {
        return ask(false);
    }

    private static boolean ask(boolean shaderPack) {
        if (!PRESENT) return false;
        if (!resolved) resolve();

        MethodHandle handle = shaderPack ? shaderPackInUse : renderingShadowPass;
        if (handle == null) return false;

        try {
            return (boolean) handle.invokeExact();
        } catch (Throwable failed) {
            // Once, and then never again: a question asked every frame must not log every frame.
            Cataclysm.LOGGER.warn("[IrisCompat] Iris stopped answering; treating it as absent", failed);
            shaderPackInUse = null;
            renderingShadowPass = null;
            return false;
        }
    }

    private static void resolve() {
        resolved = true;

        try {
            Class<?> api = Class.forName(API_CLASS);
            Object instance = api.getMethod("getInstance").invoke(null);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            MethodType answer = MethodType.methodType(boolean.class);

            shaderPackInUse = lookup.findVirtual(api, "isShaderPackInUse", answer).bindTo(instance);
            renderingShadowPass = lookup.findVirtual(api, "isRenderingShadowPass", answer).bindTo(instance);

            Cataclysm.LOGGER.info("[IrisCompat] Iris API found; shader pack and shadow pass are respected");
        } catch (Throwable failed) {
            Cataclysm.LOGGER.warn("[IrisCompat] Iris is loaded but its API could not be reached", failed);
            shaderPackInUse = null;
            renderingShadowPass = null;
        }
    }
}
