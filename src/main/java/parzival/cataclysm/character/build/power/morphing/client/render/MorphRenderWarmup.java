package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;

/**
 * Runs the transformation's vertex path against invented geometry once, at start-up, so the first
 * real transformation is not the one that pays for compiling it.
 *
 * <h2>The measurement this exists to answer</h2>
 * <p>Every profiled run showed the same shape: the first frame of the first change in a session cost
 * 40 to 61 ms — a plainly visible stutter — while every frame after it cost between three and four,
 * and the {@code worst} column settled under 7 ms within two report windows. Two runs with three
 * changes between them produced exactly <b>one</b> such frame each, so it is once per session rather
 * than once per change: the cost of getting this code compiled, not of doing the work.</p>
 *
 * <p>The arithmetic agrees. That first frame pushes about ten thousand vertices through consumers the
 * JVM has never run before, and twenty milliseconds over ten thousand vertices is two microseconds
 * each — interpreter speed, not compiled speed. A method is only compiled once it has been called
 * enough times, and nothing says those calls have to come from a real body.</p>
 *
 * <h2>Why invented geometry is enough</h2>
 * <p>What needs compiling is {@link FormClipVertexConsumer} and {@link BandVertexConsumer} — plain
 * vertex consumers with no connection to the world, the window, or OpenGL. They can be fed a few
 * thousand quads writing into a consumer that discards, on the main thread during client
 * initialisation, before anything is drawn. The quads sweep across both rims so that faces which fall
 * outside, faces which fall wholly inside, and faces the rims actually cross are all compiled rather
 * than only the cheap one.</p>
 *
 * <p>Both edge modes are warmed. They take different branches through nearly every method here, and
 * warming only the configured one would leave the other to stutter the first time somebody changes
 * the setting — which, given the setting exists to be experimented with, is exactly when it would be
 * noticed.</p>
 */
public final class MorphRenderWarmup {

    /**
     * Quads per mode.
     *
     * <p>Comfortably past the threshold where the JVM stops interpreting a hot method and compiles
     * it, at four vertices a quad. Costs a few milliseconds during start-up, where a few milliseconds
     * are invisible, in exchange for the same work not landing in the middle of a frame later.</p>
     */
    private static final int QUADS = 6000;

    private MorphRenderWarmup() {
    }

    /** Called once from client initialisation. Draws nothing and touches nothing outside this package. */
    public static void run() {
        long started = System.nanoTime();

        warm(true);
        warm(false);

        // The invented faces are not part of anybody's frame and must not appear in a report.
        MorphTransitionRenderer.Profiler.cells = 0;
        MorphTransitionRenderer.Profiler.bandFaces = 0;
        MorphTransitionRenderer.Profiler.vertices = 0;
        MorphTransitionRenderer.Profiler.bandVertices = 0;
        MorphTransitionRenderer.Profiler.layers = 0;

        Cataclysm.LOGGER.info("[MorphPerf] warm-up: {} quads through both edge modes in {}ms",
                QUADS * 2, String.format("%.1f", (System.nanoTime() - started) / 1_000_000.0));
    }

    private static void warm(boolean pixel) {
        // A shape with real amplitude, so the curved paths compile too rather than only the level cut.
        MorphSway sway = new MorphSway(0.2F, 3, 0.5F, pixel, 0.2F, 0.25F,
                1.0F / 16.0F, 1.0F / 8.0F, true, 8, 0.0F, 0.0F,
                parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig.style(
                        parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig.MISCHIEF),
                new float[] {1.0F, 1.0F, 1.0F}, new float[] {1.0F, 1.0F, 1.0F});

        MorphSway.Rim lowerShape = sway.lower(0.4F, 0x5EED);
        MorphSway.Rim upperShape = sway.upper(0.4F, 0x5EED);

        float lower = 0.5F;
        float upper = 1.3F;
        Matrix4f identity = new Matrix4f();

        // The arriving pass's shape: one region, keeping what lies between the two rims.
        FormClipVertexConsumer clipper = new FormClipVertexConsumer(
                NullConsumer.INSTANCE, identity, sway,
                new FormClipVertexConsumer.Plane[][] {{
                        new FormClipVertexConsumer.Plane(lower, true, lowerShape),
                        new FormClipVertexConsumer.Plane(upper, false, upperShape)
                }});

        // Through a real recorder, not straight into the void. The first measured change spent
        // 13.7 ms in the band's flush against 0.1 ms every time after, because this buffer's record
        // and replay were being compiled — and warming the band into a consumer that discards would
        // never have touched them.
        DeferredVertexBuffer recorder = new DeferredVertexBuffer();
        clipper.band(new BandVertexConsumer(recorder, identity,
                new float[] {lower, upper}, 4.0F, sway,
                new MorphSway.Rim[] {lowerShape, upperShape},
                1.0F, new float[] {1.0F, 1.0F, 1.0F}, 1.0F, new float[] {1.0F, 1.0F, 1.0F}, null));

        for (int i = 0; i < QUADS; i++) {
            // Swept up the body and around it, so every face lands somewhere different relative to
            // the rims: below them, between them, above them, and astride each of them.
            float height = (i % 90) / 50.0F;
            float angle = i * 0.37F;
            feed(clipper, height, (float) Math.cos(angle) * 0.3F, (float) Math.sin(angle) * 0.3F);

            // Drained the way a frame drains it, so the replay is compiled as well as the recording.
            if ((i & 0xFF) == 0xFF) recorder.flush(NullConsumer.INSTANCE);
        }
        recorder.flush(NullConsumer.INSTANCE);
    }

    /** One quad, four vertices, through the overload a model actually emits on. */
    private static void feed(VertexConsumer into, float y, float x, float z) {
        corner(into, x, y, z);
        corner(into, x + 0.25F, y, z);
        corner(into, x + 0.25F, y + 0.25F, z);
        corner(into, x, y + 0.25F, z);
    }

    private static void corner(VertexConsumer into, float x, float y, float z) {
        into.vertex(x, y, z, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0, 0xF000F0, 0.0F, 1.0F, 0.0F);
    }
}
