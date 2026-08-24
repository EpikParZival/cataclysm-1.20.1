package parzival.cataclysm.compat;

import java.lang.reflect.Method;
import org.jetbrains.annotations.Nullable;

/**
 * Saves and restores ETF's render state across a nested entity render.
 *
 * <h2>The problem this exists for</h2>
 * <p>A transformation draws the same player three to five extra times per frame — the two clipped
 * bodies of the crossfade and a pass per rim — by calling {@code EntityRenderDispatcher.render}
 * again from <b>inside</b> the render that is already in progress. Vanilla does not mind; it keeps no
 * per-render state of its own that a nested call disturbs.</p>
 *
 * <p><b>ETF does.</b> {@code ETFRenderContext} is entirely {@code static} single-slot state — one
 * {@code currentEntity}, one {@code currentModelPartDepth} counter, one overlay-phase flag — with a
 * {@code reset()} that a finishing render calls. So each of our nested passes overwrites the outer
 * pass's state and then clears it, and when control returns the outer render carries on with a null
 * entity and a depth of zero.</p>
 *
 * <p>What that broke is not obvious from the description, which is why it took so long to find: EMF
 * resolves its custom entity models through ETF's render state — the log says so on startup, with
 * {@code Modifying ETF Render State constructor because: for EMF} and six random properties
 * registered by EMF — so a corrupted state means EMF cannot resolve the Fresh Animations player
 * model, falls back to the vanilla one, and <b>the eye parts that only exist in the custom model stop
 * being drawn.</b> Eyes vanish for the duration of the transformation and come back when it ends.</p>
 *
 * <p>That is exactly the pair of conditions observed: only during a transformation, because that is
 * the only time anything renders re-entrantly, and only with ETF's skin features on, because that is
 * the only time this state machine is engaged for a player.</p>
 *
 * <h2>Reflective, like {@link ArmorHideCompat}</h2>
 * <p>ETF is not a compile dependency and adding it for one class of static getters would couple the
 * build to a jar it otherwise never needs. Every method here is public and static on ETF's side, so
 * reflection costs nothing but the lookup. Absent mod, renamed class or changed shape: {@link #capture}
 * answers null and every bracket becomes a no-op, which is the behaviour without ETF anyway.</p>
 *
 * <h2>Why save-and-restore rather than not nesting</h2>
 * <p>The alternative is to stop rendering re-entrantly and drive the model directly, which means
 * reimplementing what {@code LivingEntityRenderer} does to poses, features and layers — the same
 * mistake the {@code OtherClientPlayerEntity} proxy made, where every hand-copied piece of state
 * revealed another one missing. Nesting is right; it just has to leave the state as it found it.</p>
 */
public final class EtfRenderContextCompat {

    private static final String CONTEXT_CLASS = "traben.entity_texture_features.features.ETFRenderContext";

    /** Resolved once. Null throughout when ETF is absent or has moved. */
    @Nullable
    private static final Handles HANDLES = resolve();

    private EtfRenderContextCompat() {
    }

    /**
     * ETF's render state as it stands right now, or null when there is nothing to preserve.
     *
     * <p>Read before a nested render and handed back to {@link #restore} afterwards.</p>
     */
    @Nullable
    public static Snapshot capture() {
        if (HANDLES == null) return null;

        try {
            return new Snapshot(
                    HANDLES.getCurrentEntity.invoke(null),
                    (int) HANDLES.getDepth.invoke(null),
                    (boolean) HANDLES.isOverlayPhase.invoke(null),
                    (boolean) HANDLES.isRenderingFeatures.invoke(null),
                    (boolean) HANDLES.isLayerModifyAllowed.invoke(null),
                    (boolean) HANDLES.isPatchAllowed.invoke(null),
                    (boolean) HANDLES.isRandomLimited.invoke(null));
        } catch (ReflectiveOperationException | ClassCastException unusable) {
            return null;
        }
    }

    /**
     * Puts back what {@link #capture} found. Safe with null, which is the no-ETF case.
     *
     * <p>The part depth has no setter — only increment, decrement and reset — so it is rebuilt by
     * resetting and counting back up. It is a small number: the depth of one model part inside
     * another.</p>
     */
    public static void restore(@Nullable Snapshot snapshot) {
        if (HANDLES == null || snapshot == null) return;

        try {
            HANDLES.setCurrentEntity.invoke(null, snapshot.currentEntity);
            HANDLES.setRenderingFeatures.invoke(null, snapshot.renderingFeatures);

            HANDLES.resetDepth.invoke(null);
            for (int i = 0; i < snapshot.modelPartDepth; i++) {
                HANDLES.incrementDepth.invoke(null);
            }

            // Each of these is a pair of no-argument methods rather than a setter, so the current
            // value has to be compared before deciding which to call.
            if (snapshot.overlayPhase != (boolean) HANDLES.isOverlayPhase.invoke(null)) {
                (snapshot.overlayPhase ? HANDLES.startOverlayPhase : HANDLES.endOverlayPhase).invoke(null);
            }
            if (snapshot.layerModifyAllowed != (boolean) HANDLES.isLayerModifyAllowed.invoke(null)) {
                (snapshot.layerModifyAllowed ? HANDLES.allowLayerModify : HANDLES.preventLayerModify).invoke(null);
            }
            if (snapshot.patchAllowed != (boolean) HANDLES.isPatchAllowed.invoke(null)) {
                (snapshot.patchAllowed ? HANDLES.allowPatching : HANDLES.preventPatching).invoke(null);
            }
            if (snapshot.randomLimited != (boolean) HANDLES.isRandomLimited.invoke(null)) {
                (snapshot.randomLimited ? HANDLES.limitRandom : HANDLES.allowAllRandom).invoke(null);
            }
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            // A restore that cannot complete leaves ETF's own reset to sort itself out on the next
            // frame; it must not take the frame down with it.
        }
    }

    /**
     * ETF's render state as a line of text, for the transformation's clip diagnostics.
     *
     * <p>The one reading that matters is {@code renderingEntity}. ETF attaches its emissive data to a
     * buffer inside vanilla's {@code VertexConsumerProvider.Immediate.getBuffer}, gated on exactly
     * that flag — so if it is false during a nested pass, ETF silently draws no emissive layer, and
     * anything whose artwork lives only in that layer disappears. Nothing logs when that happens,
     * which is why it has to be read from here.</p>
     */
    public static String describe() {
        if (HANDLES == null) return "etf=absent";

        try {
            return "etf renderingEntity=" + HANDLES.isRenderingEntity.invoke(null)
                    + " entity=" + (HANDLES.getCurrentEntity.invoke(null) == null ? "null" : "set")
                    + " depth=" + HANDLES.getDepth.invoke(null)
                    + " overlayPhase=" + HANDLES.isOverlayPhase.invoke(null)
                    + " features=" + HANDLES.isRenderingFeatures.invoke(null)
                    + " layerModify=" + HANDLES.isLayerModifyAllowed.invoke(null);
        } catch (ReflectiveOperationException unusable) {
            return "etf=unreadable";
        }
    }

    /**
     * The exact values ETF's own feature-renderer guard reads, off the renderer it reads them from.
     *
     * <p>{@code ETFPlayerFeatureRenderer.render} is:</p>
     *
     * <pre>
     * t = skinHolder.etf$getETFPlayerTexture();
     * if (t != null &amp;&amp; t.hasFeatures) renderFeatures(...);
     * </pre>
     *
     * <p>It has been confirmed to run during a transformation's nested passes and to draw nothing, so
     * one of those two is false. Reading them rather than reasoning about them, because the last six
     * attempts at reasoning were all wrong.</p>
     */
    public static String describePlayerTexture(Object renderer) {
        try {
            Method get = renderer.getClass().getMethod("etf$getETFPlayerTexture");
            Object texture = get.invoke(renderer);
            if (texture == null) return "etfPlayerTexture=NULL";

            Class<?> type = texture.getClass();
            Object emissive = type.getMethod("getBaseTextureEmissiveIdentifierOrNullForNone").invoke(texture);

            return "etfPlayerTexture hasFeatures=" + type.getField("hasFeatures").get(texture)
                    + " hasEmissives=" + type.getField("hasEmissives").get(texture)
                    + " emissiveId=" + emissive
                    + " canUseFeatures=" + type.getMethod("canUseFeaturesForThisPlayer").invoke(texture);
        } catch (ReflectiveOperationException | RuntimeException unreadable) {
            return "etfPlayerTexture=unreadable(" + unreadable + ")";
        }
    }

    /** ETF's render state at one instant. Opaque on purpose — only {@link #restore} reads it. */
    public static final class Snapshot {
        private final Object currentEntity;
        private final int modelPartDepth;
        private final boolean overlayPhase;
        private final boolean renderingFeatures;
        private final boolean layerModifyAllowed;
        private final boolean patchAllowed;
        private final boolean randomLimited;

        private Snapshot(Object currentEntity, int modelPartDepth, boolean overlayPhase,
                         boolean renderingFeatures, boolean layerModifyAllowed,
                         boolean patchAllowed, boolean randomLimited) {
            this.currentEntity = currentEntity;
            this.modelPartDepth = modelPartDepth;
            this.overlayPhase = overlayPhase;
            this.renderingFeatures = renderingFeatures;
            this.layerModifyAllowed = layerModifyAllowed;
            this.patchAllowed = patchAllowed;
            this.randomLimited = randomLimited;
        }
    }

    private record Handles(Method isRenderingEntity,
                           Method getCurrentEntity, Method setCurrentEntity,
                           Method getDepth, Method resetDepth, Method incrementDepth,
                           Method isOverlayPhase, Method startOverlayPhase, Method endOverlayPhase,
                           Method isRenderingFeatures, Method setRenderingFeatures,
                           Method isLayerModifyAllowed, Method allowLayerModify, Method preventLayerModify,
                           Method isPatchAllowed, Method allowPatching, Method preventPatching,
                           Method isRandomLimited, Method limitRandom, Method allowAllRandom) {
    }

    @Nullable
    private static Handles resolve() {
        try {
            Class<?> context = Class.forName(CONTEXT_CLASS);

            // setCurrentEntity takes ETF's own render-state type, which is not on our classpath, so
            // it is found by shape rather than by signature.
            Method setCurrentEntity = null;
            for (Method method : context.getDeclaredMethods()) {
                if (method.getName().equals("setCurrentEntity") && method.getParameterCount() == 1) {
                    setCurrentEntity = method;
                    break;
                }
            }
            if (setCurrentEntity == null) return null;

            return new Handles(
                    context.getMethod("isCurrentlyRenderingEntity"),
                    context.getMethod("getCurrentEntityState"), setCurrentEntity,
                    context.getMethod("getCurrentModelPartDepth"),
                    context.getMethod("resetCurrentModelPartDepth"),
                    context.getMethod("incrementCurrentModelPartDepth"),
                    context.getMethod("isIsInSpecialRenderOverlayPhase"),
                    context.getMethod("startSpecialRenderOverlayPhase"),
                    context.getMethod("endSpecialRenderOverlayPhase"),
                    context.getMethod("isRenderingFeatures"),
                    context.getMethod("setRenderingFeatures", boolean.class),
                    context.getMethod("isAllowedToRenderLayerTextureModify"),
                    context.getMethod("allowRenderLayerTextureModify"),
                    context.getMethod("preventRenderLayerTextureModify"),
                    context.getMethod("isAllowedToPatch"),
                    context.getMethod("allowTexturePatching"),
                    context.getMethod("preventTexturePatching"),
                    context.getMethod("isRandomLimitedToProperties"),
                    context.getMethod("allowOnlyPropertiesRandom"),
                    context.getMethod("allowAllRandom"));
        } catch (ReflectiveOperationException | LinkageError absent) {
            return null;
        }
    }
}
