package parzival.cataclysm.morph.client.render;

import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.morph.MorphState;

/**
 * Which form the current draw should render, overriding the one the player is actually wearing.
 *
 * <p>A transformation shows <b>two</b> bodies at once — the form being left and the form being
 * taken — and both are drawn by re-entering {@code EntityRenderDispatcher.render} on the same
 * player. The morph mixin decides what to draw from the player's own state, which is a single
 * value, so the second body has to be asked for some other way.</p>
 *
 * <p>Setting it here rather than passing it down is the smaller change: the alternative is widening
 * the dispatcher's signature, and every renderer and feature layer between here and the model would
 * have to carry an argument that means nothing to any of them.</p>
 *
 * <p>Being non-null is also the re-entrancy guard — the crossfade branch checks it and steps aside,
 * so a form's own draw cannot start another crossfade. Client-render only, hence a plain static.</p>
 */
public final class MorphFormOverride {

    @Nullable
    private static MorphState current;

    private MorphFormOverride() {
    }

    @Nullable
    public static MorphState get() {
        return current;
    }

    public static boolean isActive() {
        return current != null;
    }

    public static void set(@Nullable MorphState state) {
        current = state;
    }

    public static void clear() {
        current = null;
    }
}
