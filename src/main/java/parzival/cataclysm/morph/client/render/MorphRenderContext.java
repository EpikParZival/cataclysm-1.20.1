package parzival.cataclysm.morph.client.render;

/**
 * Whether a player's body is being drawn right now.
 *
 * <p>A borrowed appearance must only ever answer "what should I <b>draw</b> in this slot". Asked
 * outside a render, the same question is what the HUD uses to decide whether to show an off-hand
 * slot, and what Spell Engine uses to work out what is equipped — so an unscoped answer stops being
 * an illusion and starts rearranging the wearer's own interface.</p>
 *
 * <p>Bracketed around {@code PlayerEntityRenderer.render}, which is where every player body is
 * drawn and which the morph system never cancels — so the pop always runs.</p>
 *
 * <p>A counter rather than a boolean, matching {@code MorphGuiContext} and {@code MorphBandContext}:
 * a transformation draws a body up to three times and the passes nest.</p>
 */
public final class MorphRenderContext {

    private static int depth = 0;

    private MorphRenderContext() {
    }

    public static void push() {
        depth++;
    }

    public static void pop() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean isRendering() {
        return depth > 0;
    }
}
