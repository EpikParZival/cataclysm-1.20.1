package parzival.cataclysm.morph.client;

/**
 * Whether the renderer is currently drawing into a GUI rather than into the world.
 *
 * <p>A counter rather than a boolean because {@code InventoryScreen.drawEntity} is static and can
 * legitimately be reached more than once before unwinding — the picker's own grid draws dozens of
 * entities per frame — and a plain flag would be cleared by the first one to finish.</p>
 */
public final class MorphGuiContext {

    private static int depth = 0;

    private MorphGuiContext() {}

    public static void push() {
        depth++;
    }

    public static void pop() {
        if (depth > 0) depth--;
    }

    public static boolean isDrawingIntoGui() {
        return depth > 0;
    }
}
