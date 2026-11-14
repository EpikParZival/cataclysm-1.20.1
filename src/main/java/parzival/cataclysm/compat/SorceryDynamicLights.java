package parzival.cataclysm.compat;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehaviorManager;
import dev.lambdaurora.lambdynlights.api.behavior.LineLightBehavior;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import org.joml.Vector3d;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryVisuals;

/**
 * Makes Sorcery light the world, when LambDynamicLights is installed: the bolt in the hand, bolts in
 * flight, a beam along its length and brighter at its tip, the bubble, a clash's meeting point brightest
 * of all, flashes while they last, and the pillar where a clash killed someone.
 *
 * <p>{@link SorceryVisuals} says where each tick ({@code lights()}); this keeps a pool of light sources
 * and moves them there. Each is the API's line light with both ends at the one point, which is a point
 * light by the line's own arithmetic (light falls off with the distance from the line, and from a line of
 * no length that is the distance from the point). Sources not needed this tick are turned down to
 * nothing rather than taken out, and a source is only told anything when it has moved half a block or
 * changed brightness, so a still light costs nothing.</p>
 *
 * <p>Only loaded because LambDynamicLights asks for the {@code lambdynlights:initializer} entrypoint, as
 * {@link MorphDynamicLights} is: without that mod this class is never touched.</p>
 */
public final class SorceryDynamicLights implements DynamicLightsInitializer {

    private static DynamicLightBehaviorManager manager;
    private static final List<LineLightBehavior> POOL = new ArrayList<>();

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context) {
        manager = context.dynamicLightBehaviorManager();
        ClientTickEvents.END_CLIENT_TICK.register(SorceryDynamicLights::tick);
    }

    @Override
    public void onInitializeDynamicLights() {
        // The older no-context form. Everything needs the manager, so there is nothing to do here.
    }

    private static void tick(MinecraftClient client) {
        if (manager == null) return;
        if (client.world == null) {
            for (LineLightBehavior light : POOL) manager.remove(light);
            POOL.clear();
            return;
        }

        List<float[]> wanted = SorceryVisuals.lights();
        for (int i = 0; i < wanted.size(); i++) {
            float[] light = wanted.get(i);
            // Half a block is as fine as block light can show.
            double x = Math.round(light[0] * 2.0F) / 2.0D;
            double y = Math.round(light[1] * 2.0F) / 2.0D;
            double z = Math.round(light[2] * 2.0F) / 2.0D;
            int luminance = Math.round(light[3]);
            if (i >= POOL.size()) {
                LineLightBehavior made = new LineLightBehavior(new Vector3d(x, y, z), new Vector3d(x, y, z), luminance);
                manager.add(made);
                POOL.add(made);
                continue;
            }
            LineLightBehavior source = POOL.get(i);
            Vector3d at = source.getStartPoint();
            if (at == null || at.x != x || at.y != y || at.z != z) {
                source.setStartPoint(x, y, z);
                source.setEndPoint(x, y, z);
            }
            if (source.getLuminance() != luminance) source.setLuminance(luminance);
        }
        for (int i = wanted.size(); i < POOL.size(); i++) {
            LineLightBehavior source = POOL.get(i);
            if (source.getLuminance() != 0) source.setLuminance(0);
        }
    }
}
