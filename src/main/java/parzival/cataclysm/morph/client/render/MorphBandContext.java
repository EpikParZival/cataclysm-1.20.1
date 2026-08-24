package parzival.cataclysm.morph.client.render;

/**
 * Whether the renderer is currently drawing the transformation band rather than a body.
 *
 * <p>The band is the entity's <b>own model</b>, drawn a second time into an additive layer — so the
 * band pass goes back through {@code EntityRenderDispatcher.render} and straight through the morph
 * mixin that decides which form to draw. Without a flag that second pass would start a third, and
 * so on.</p>
 *
 * <p>A counter rather than a boolean, for the reason {@code MorphGuiContext} is one: the pass can
 * legitimately nest — a morph proxy is rendered from inside another render call — and a plain flag
 * would be cleared by the first one to unwind.</p>
 *
 * <p>It also answers "should this draw a nameplate", which the band pass must not: the label is not
 * part of the body and drawing it twice puts a second, additive copy over the first.</p>
 */
public final class MorphBandContext {

    private static int depth = 0;

    private MorphBandContext() {
    }

    public static void push() {
        depth++;
    }

    public static void pop() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean isDrawingBand() {
        return depth > 0;
    }
}
