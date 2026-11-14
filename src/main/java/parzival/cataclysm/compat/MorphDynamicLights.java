package parzival.cataclysm.compat;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehaviorManager;
import dev.lambdaurora.lambdynlights.api.behavior.LineLightBehavior;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3d;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.client.render.MorphLightStats;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;

/**
 * Makes the transformation's rims light the world, when LambDynamicLights is installed.
 *
 * <h2>A light at the rim, not at the feet</h2>
 * <p>The obvious integration is an entity light source, which is what dynamic-light mods normally
 * offer: the player becomes a lamp for the duration. It would have been wrong here. A rim is a place
 * on a body, and the whole point of the effect is that the place moves — so a light fixed at the feet
 * would be brightest on the ground the entire time, including while the rim is up around the head.</p>
 *
 * <p>LambDynamicLights exposes {@code LineLightBehavior}, a light that lives between two points in the
 * world with no entity attached. Each rim gets one, sitting at that rim's own height, and the ground
 * lights up as the rim comes down to meet it because that is simply what a light does when it is
 * lowered. Nothing computes the falloff; the geometry is the falloff.</p>
 *
 * <h2>Registered through their entrypoint, so absence costs nothing</h2>
 * <p>This class is only ever loaded because LambDynamicLights asks for the
 * {@code lambdynlights:initializer} entrypoint. Without that mod nobody asks, the class is never
 * touched, and the stub interfaces it compiles against are never linked. There is no
 * {@code isModLoaded} check anywhere here because there is nothing to check: not being loaded is the
 * check.</p>
 */
public final class MorphDynamicLights implements DynamicLightsInitializer {

    /**
     * Half the width of the line, in blocks.
     *
     * <p>The rim is a ring round a body and this is a straight line, which is a poor likeness at any
     * other scale and an exact one at this: half a block across, seen from a distance at which light
     * spreads over whole blocks. Widening it to trace the ring would cost more and change nothing
     * anybody could see.</p>
     */
    private static final double HALF_WIDTH = 0.3;

    /** How far past the end of a body a rim keeps any light at all, in blocks. */
    private static final float FADE_BEYOND = 0.5F;

    /** The manager, once LambDynamicLights has handed it over. Null until then, and on a server. */
    private static DynamicLightBehaviorManager manager;

    /** One pair of lights per transforming player, dropped when the change ends. */
    private static final Map<UUID, Rims> LIVE = new HashMap<>();

    private record Rims(LineLightBehavior lower, LineLightBehavior upper) {
    }

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context) {
        manager = context.dynamicLightBehaviorManager();

        // Driven from the tick rather than the render, so a transformation still lights the room when
        // the person doing it is behind you. Twenty times a second is finer than block lighting can
        // express anyway.
        ClientTickEvents.END_CLIENT_TICK.register(MorphDynamicLights::tick);
    }

    @Override
    public void onInitializeDynamicLights() {
        // The older no-context form. Everything needs the manager, so there is nothing to do here.
    }

    private static void tick(MinecraftClient client) {
        if (manager == null) return;

        if (client.world == null) {
            clear();
            return;
        }

        for (PlayerEntity player : client.world.getPlayers()) {
            if (!(player instanceof MorphHolder holder)) continue;

            MorphTransition transition = holder.cataclysm$getTransition();
            // The light is the rim's glow reaching the world, so a look with its rim off casts none.
            MorphSwayConfig.Style look = MorphSwayConfig.style(transition.style());
            int peak = look.rim ? look.lightLuminance : 0;
            if (transition.isRunning() && peak > 0) {
                update(player, transition, peak);
            } else {
                remove(player.getUuid());
            }
        }

        // Anyone who stopped existing between ticks — left the world, went out of range — still has
        // lights registered under their name, and a light nothing is updating never goes out.
        for (Iterator<Map.Entry<UUID, Rims>> it = LIVE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Rims> entry = it.next();
            if (client.world.getPlayerByUuid(entry.getKey()) == null) {
                manager.remove(entry.getValue().lower());
                manager.remove(entry.getValue().upper());
                it.remove();
            }
        }
    }

    private static void update(PlayerEntity player, MorphTransition transition, int peak) {
        // The same numbers the band is drawn from, so the light sits where the light is — including the
        // body's pose: crouched, the rims are fitted to a shorter body, and lying down they run along it,
        // so a rim's light is somewhere beside the player rather than above them. See MorphPoseFrame.
        parzival.cataclysm.character.build.power.morphing.client.render.MorphPoseFrame.Frame frame =
                parzival.cataclysm.character.build.power.morphing.client.render.MorphPoseFrame.of(player, transition);
        float waist = frame.height(MorphTransition.waistOf(transition.from()));
        float span = transition.spanBlocks(1.0F) * frame.scale();

        org.joml.Vector3f lower = frame.bodyToEntity().transformPosition(0.0F, waist - span, 0.0F,
                new org.joml.Vector3f());
        org.joml.Vector3f upper = frame.bodyToEntity().transformPosition(0.0F, waist + span, 0.0F,
                new org.joml.Vector3f());

        float strength = envelope(transition.progress(1.0F)) * peak
                * parzival.cataclysm.character.build.power.morphing.client.render.MorphSway.flicker(transition);

        // Each rim dims as it runs off the end of the body, because that is when its band stops being
        // drawn: the glow is only ever on geometry, and past the head or below the feet there is none.
        // Judging the light by the transformation's clock instead kept it burning after there was
        // visibly nothing left to burn, which is the mismatch in timing.
        float tallest = frame.height(Math.max(MorphTransition.heightOf(transition.from()),
                MorphTransition.heightOf(transition.to())));
        float bottom = frame.bottom();

        Rims rims = LIVE.get(player.getUuid());
        if (rims == null) {
            rims = new Rims(
                    new LineLightBehavior(new Vector3d(), new Vector3d(), 0),
                    new LineLightBehavior(new Vector3d(), new Vector3d(), 0));
            manager.add(rims.lower());
            manager.add(rims.upper());
            LIVE.put(player.getUuid(), rims);
        }

        place(rims.lower(), player, lower, onBody(waist - span, bottom, tallest, strength));
        place(rims.upper(), player, upper, onBody(waist + span, bottom, tallest, strength));
    }

    /**
     * How bright a rim at this height should be, given the body only reaches so far.
     *
     * <p>Full strength anywhere on the body, fading over the last half-block beyond either end rather
     * than cutting out — a light that vanishes in one tick reads as a bug, and the rims spend their
     * last moments leaving.</p>
     */
    private static int onBody(float rim, float bottom, float tallest, float strength) {
        float beyond = Math.max(0.0F, Math.max(bottom - rim, rim - tallest));
        float visible = MathHelper.clamp(1.0F - beyond / FADE_BEYOND, 0.0F, 1.0F);

        // Snapped to whole steps of two, for the same reason the position is snapped to half a block:
        // a change of any size costs the same rebuild. Measured after the position fix, the light was
        // still changing on half of all ticks, and this was why — the envelope is continuous, so the
        // rounded luminance walked one level at a time all the way up and back down again. Two levels
        // at a time over a fade of a second or two is not a visible difference in the light; it is
        // half the rebuilds. Zero stays exactly zero, because that is off rather than dim.
        int level = MathHelper.clamp(Math.round(strength * visible), 0, 15);
        return level == 0 ? 0 : Math.round(level / (float) LUMINANCE_STEP) * LUMINANCE_STEP;
    }

    /** Whole steps the light's brightness moves in. See {@link #onBody}. */
    private static final int LUMINANCE_STEP = 2;

    private static void place(LineLightBehavior light, PlayerEntity player, org.joml.Vector3f offset,
                              int luminance) {
        // Snapped to a grid, and this is the whole performance story of the feature.
        //
        // LambDynamicLights asks every behaviour hasChanged() each tick, and a behaviour that says yes
        // has every chunk section inside its bounding box queued for a mesh rebuild. A light of
        // luminance 8 reaches eight blocks, so that box covers a good handful of sections — and the
        // rims move continuously, so the honest answer was yes on all twenty ticks a second for the
        // whole transformation. That is the world being re-meshed around the player, over and over,
        // and it is invisible to any timing of the render code because none of it happens there.
        //
        // Half a block is under a rim pixel at the default ratio, so nothing visible is lost, and a
        // rim crossing a body of 1.8 blocks now changes its answer three or four times instead of
        // forty. A player who is walking moves the light anyway; a player standing still to transform
        // costs almost nothing.
        double x = snap(player.getX() + offset.x);
        double z = snap(player.getZ() + offset.z);
        double snappedY = snap(player.getY() + offset.y);

        org.joml.Vector3d at = light.getStartPoint();
        boolean changed = at == null
                || light.getLuminance() != luminance
                || at.y != snappedY
                || at.x != x - HALF_WIDTH
                || at.z != z;

        MorphLightStats.ticks++;
        if (!changed) return;
        MorphLightStats.moves++;

        light.setStartPoint(x - HALF_WIDTH, snappedY, z);
        light.setEndPoint(x + HALF_WIDTH, snappedY, z);
        light.setLuminance(luminance);
    }

    /** The grid the light sits on: half a block, which is finer than a rim pixel. */
    private static final double GRID = 0.5;

    private static double snap(double value) {
        return Math.round(value / GRID) * GRID;
    }

    /**
     * How strong the light is over the life of a change: a smooth hump, and nothing flat anywhere.
     *
     * <p>It used to borrow the band's own envelope, which ramps up over the first sixth, <b>holds at
     * full</b> for most of the change, and ramps down over the last. That is right for a glow, whose
     * brightness the eye reads against the body it sits on — and wrong for a light, whose brightness
     * the eye reads against the whole room. A held maximum makes the room look switched on and then
     * switched off again; what it should look like is something bright passing through it.</p>
     *
     * <p>A half sine is the shape with no flat part anywhere in it, and no corner where the ramp meets
     * the hold. It is rising or falling at every moment, which is what makes it read as movement.</p>
     */
    private static float envelope(float progress) {
        return MathHelper.sin(MathHelper.clamp(progress, 0.0F, 1.0F) * (float) Math.PI);
    }

    private static void remove(UUID player) {
        Rims rims = LIVE.remove(player);
        if (rims == null) return;

        manager.remove(rims.lower());
        manager.remove(rims.upper());
    }

    private static void clear() {
        if (manager != null) {
            LIVE.values().forEach(rims -> {
                manager.remove(rims.lower());
                manager.remove(rims.upper());
            });
        }
        LIVE.clear();
    }
}
