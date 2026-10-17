package dev.lambdaurora.lambdynlights.api.behavior;

import org.joml.Vector3d;

/**
 * COMPILE-TIME STUB. See {@link dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer}.
 *
 * <p>A light that lives between two points rather than on an entity, which is the whole reason this
 * integration is possible: a rim is somewhere on a body rather than at its feet, and its height above
 * the ground is exactly what should decide how much of the ground it lights.</p>
 */
public class LineLightBehavior implements DynamicLightBehavior {

    public LineLightBehavior(Vector3d start, Vector3d end, int luminance) {
    }

    public void setStartPoint(double x, double y, double z) {
    }

    // The readers exist on the real class and are how we tell whether a placement would change
    // anything — which is how we avoid telling LambDynamicLights to re-light the world every tick.
    public Vector3d getStartPoint() {
        return null;
    }

    public Vector3d getEndPoint() {
        return null;
    }

    public int getLuminance() {
        return 0;
    }

    public void setEndPoint(double x, double y, double z) {
    }

    public void setLuminance(int luminance) {
    }
}
