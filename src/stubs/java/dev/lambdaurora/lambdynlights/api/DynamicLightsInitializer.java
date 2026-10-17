package dev.lambdaurora.lambdynlights.api;

/**
 * COMPILE-TIME STUB of LambDynamicLights' entrypoint interface. Not shipped — {@code build.gradle}
 * excludes {@code dev/lambdaurora/**} from the jar, so at runtime this is LambDynamicLights' own
 * interface and nothing else.
 *
 * <p>Third mod to need this treatment, after ETF and Artifacts, and for a milder reason than either:
 * the API lives in a jar nested inside the mod's own, which Loom will not put on a compile classpath
 * from a Modrinth coordinate. The signatures below are copied from the published interface and must
 * match it exactly, or the class implementing them satisfies nothing at runtime.</p>
 *
 * <p>Nothing loads this unless LambDynamicLights is installed: it is only reachable through the
 * {@code lambdynlights:initializer} entrypoint, and only that mod ever asks for it.</p>
 */
public interface DynamicLightsInitializer {

    String ENTRYPOINT_KEY = "lambdynlights:initializer";

    default void onInitializeDynamicLights(DynamicLightsContext context) {
    }

    void onInitializeDynamicLights();
}
