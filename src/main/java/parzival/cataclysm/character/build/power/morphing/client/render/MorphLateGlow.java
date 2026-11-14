package parzival.cataclysm.character.build.power.morphing.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.client.render.LateWorldDraw;

/**
 * Holds a transformation's glow — the band, the plate and the rays — until the end of the world render.
 *
 * <h2>Why: the glow was drawn behind clouds</h2>
 * <p>All three layers blend additively and deliberately write <b>colour only, no depth</b>, so the body
 * they sit on never hides them and they never hide each other. They were drawn during the entity pass,
 * and vanilla draws clouds — and translucent water, particles and weather — <em>after</em> entities.
 * Those found only the sky's depth where the glow was, passed the depth test, and painted straight over
 * it: a cloud miles behind a transforming player drawn in front of their light.</p>
 *
 * <p>Drawn here instead, in {@code WorldRenderEvents.LAST}, everything else is already down. The glow is
 * still depth-tested, so a cloud or a wall that is really in front of it still hides it; one behind it no
 * longer can. The hurled weapon's trail was moved to the same place for the same reason.</p>
 *
 * <h2>Why the vertices can wait unchanged</h2>
 * <p>Entity geometry is transformed on the CPU into the camera's rotated space before it reaches a
 * buffer, and that is exactly the space these are recorded in. The matrices at {@code LAST} are the
 * same frame's camera, so the recorded positions replay as they are.</p>
 *
 * <h2>Only inside the world render</h2>
 * <p>The same entity renderer draws the player in the inventory screen and other GUI previews, after the
 * world has finished, in screen space. Deferring those would draw their glow into the next frame's
 * world. So deferral is on only between {@code START} and {@code LAST}; anything drawn outside that goes
 * straight to its buffer, as it always did. The first-person arm is drawn after the world too, and never
 * used this path.</p>
 *
 * <h2>Not from the shadow pass</h2>
 * <p>With a shader pack, Iris draws every entity again from the sun, inside the world render, so inside the
 * window where this is recording. The renderer leaves the glow out of that pass altogether — see
 * {@code IrisCompat} — or it would be replayed here from the wrong point of view.</p>
 *
 * <h2>Fabulous and shader packs</h2>
 * <p>Drawn through {@link LateWorldDraw}, which puts back the depth Fabulous has overwritten by now and
 * provides a buffer that a shader pack's batching cannot swallow.</p>
 */
public final class MorphLateGlow {

    private static final DeferredVertexBuffer BAND = new DeferredVertexBuffer();

    /** The plate and rays: position and alpha, four floats a vertex, already in camera space. */
    private static float[] seam = new float[4 * 8192];
    private static int seamVertices;

    private static boolean inWorld;

    private MorphLateGlow() {
    }

    public static void register() {
        WorldRenderEvents.START.register(context -> {
            // Anything left from a frame whose LAST never ran is from the wrong camera.
            BAND.reset();
            seamVertices = 0;
            inWorld = true;
        });

        WorldRenderEvents.LAST.register(MorphLateGlow::draw);

        // Belt and braces: if LAST was skipped, stop deferring anyway, or the glow would vanish for good.
        WorldRenderEvents.END.register(context -> {
            inWorld = false;
            BAND.reset();
            seamVertices = 0;
        });
    }

    /** Whether glow drawn now should wait for the end of the world render. */
    public static boolean deferring() {
        return inWorld;
    }

    /** Where the band is recorded while deferring. */
    public static VertexConsumer band() {
        return BAND;
    }

    /** One plate or ray vertex, in camera space. */
    public static void seam(float x, float y, float z, float alpha) {
        if ((seamVertices + 1) * 4 > seam.length) {
            seam = java.util.Arrays.copyOf(seam, seam.length * 2);
        }

        int at = seamVertices * 4;
        seam[at] = x;
        seam[at + 1] = y;
        seam[at + 2] = z;
        seam[at + 3] = alpha;
        seamVertices++;
    }

    private static void draw(WorldRenderContext context) {
        // From here on the world is done, and anything else drawn this frame goes straight out.
        inWorld = false;

        if (BAND.isEmpty() && seamVertices == 0) return;

        // Our own buffer rather than the context's, and the scene's depth put back first: under a shader
        // pack the context's buffer ignores a draw of one layer, and under Fabulous the depth buffer has
        // been overwritten by now. See LateWorldDraw.
        VertexConsumerProvider.Immediate immediate = LateWorldDraw.consumers();
        LateWorldDraw.prepareDepth();

        // Pinned to white, so the glow's colour never depends on whatever drew last this frame.
        float[] previous = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            if (!BAND.isEmpty()) {
                RenderLayer band = MorphTransitionRenderTypes.band();
                BAND.flush(immediate.getBuffer(band));
                immediate.draw(band);
            }

            if (seamVertices > 0) {
                RenderLayer seamLight = MorphTransitionRenderTypes.seamLight();
                VertexConsumer out = immediate.getBuffer(seamLight);
                for (int vertex = 0; vertex < seamVertices; vertex++) {
                    int at = vertex * 4;
                    MorphTransitionRenderTypes.seamVertex(out, seam[at], seam[at + 1], seam[at + 2], seam[at + 3]);
                }
                immediate.draw(seamLight);
            }
        } catch (RuntimeException failed) {
            // A glow that cannot draw must never take the frame down with it.
            Cataclysm.LOGGER.warn("[MorphClip] late glow failed to draw", failed);
        } finally {
            BAND.reset();
            seamVertices = 0;
            RenderSystem.setShaderColor(previous[0], previous[1], previous[2], previous[3]);
        }
    }
}
