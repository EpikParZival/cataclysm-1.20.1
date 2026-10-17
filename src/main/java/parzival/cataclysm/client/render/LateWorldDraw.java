package parzival.cataclysm.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexConsumerProvider;

/**
 * What anything drawn in {@code WorldRenderEvents.LAST} needs, so that it still draws under Fabulous
 * graphics and under a shader pack. The Bloodspark arc, drawn earlier at {@code AFTER_TRANSLUCENT} where
 * the depth is still whole, uses the buffer for the second reason only.
 *
 * <p>The transformation's glow and the hurled weapon's trail are both drawn there on purpose: everything
 * else in the world is down by then, so clouds and water drawn after the entity pass cannot paint over
 * them. Both broke the same two ways.</p>
 *
 * <h2>Fabulous: the depth buffer is not the scene's by then</h2>
 * <p>Fabulous draws water, particles, clouds and weather into framebuffers of their own and merges them in
 * a post pass just before {@code LAST}. That pass's final step writes the result back into the main
 * framebuffer by <b>clearing it</b> — depth included — and drawing a screen-sized quad over it. Whatever
 * the depth buffer holds afterwards, it is not the world: a depth-tested draw at {@code LAST} is no longer
 * compared against the blocks and bodies in front of it.</p>
 *
 * <p>The scene's depth survives in the translucent framebuffer. Fabulous copies the main depth into it
 * after every entity is drawn and then draws water and glass into it, so it holds the opaque world, the
 * entities and the translucent blocks in front of them — the depth the rest of the frame was drawn
 * against. It is copied back before the first late draw, once a frame and only on a frame that has
 * something to draw. Nothing reads the main depth after {@code LAST}: the hand is drawn over a cleared
 * one.</p>
 *
 * <p>What it cannot hold is clouds, particles and rain, whose depth lives only in their own framebuffers,
 * so a cloud really in front of the glow no longer covers it. That takes being above the cloud layer
 * looking down at somebody below it; a cloud far behind a player painting over their light — the thing
 * drawing late fixed — stays fixed.</p>
 *
 * <h2>Shader packs: the world's buffer ignores a draw of one layer</h2>
 * <p>With a pack loaded, Iris swaps the world's entity buffer for one that holds every layer until the
 * entity pass is over and sorts them itself, and its {@code draw(RenderLayer)} is an empty method. Both
 * late draws fetched that buffer from the render context and asked it to draw their layer, which did
 * nothing; the vertices sat there until the next frame's entity pass flushed them, a frame late and from
 * last frame's camera. Late draws now go through a buffer of their own that draws when asked.</p>
 */
public final class LateWorldDraw {

    /** Grows on demand; the glow of one transformation is a few thousand vertices. */
    private static final BufferBuilder BUFFER = new BufferBuilder(1 << 16);

    private static final VertexConsumerProvider.Immediate CONSUMERS = VertexConsumerProvider.immediate(BUFFER);

    private static boolean depthReady;

    private LateWorldDraw() {
    }

    public static void register() {
        WorldRenderEvents.START.register(context -> depthReady = false);
    }

    /**
     * The buffer late draws go through. Every layer drawn from it has to be drawn with
     * {@link VertexConsumerProvider.Immediate#draw(net.minecraft.client.render.RenderLayer)} before
     * returning, as with any immediate buffer.
     */
    public static VertexConsumerProvider.Immediate consumers() {
        return CONSUMERS;
    }

    /**
     * Puts the scene's depth back where a depth-tested draw will find it. Call before the first draw of a
     * late pass that has something to draw; repeated calls in the same frame cost nothing.
     */
    public static void prepareDepth() {
        if (depthReady) return;
        depthReady = true;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.worldRenderer == null) return;

        // Present only while Fabulous is actually running: null on Fast and Fancy, and null when a shader
        // pack has turned Fabulous off.
        Framebuffer translucent = client.worldRenderer.getTranslucentFramebuffer();
        if (translucent == null) return;

        Framebuffer main = client.getFramebuffer();
        main.copyDepthFrom(translucent);
        // The copy leaves the default framebuffer bound, not the world's.
        main.beginWrite(false);
    }
}
