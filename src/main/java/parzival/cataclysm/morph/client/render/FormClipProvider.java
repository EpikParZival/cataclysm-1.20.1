package parzival.cataclysm.morph.client.render;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.morph.client.render.FormClipVertexConsumer.Plane;

/**
 * Wraps every layer a form asks for so its polygons are clipped to a height range.
 *
 * <p>Deliberately does <b>not</b> swap the layer. An earlier version rebuilt each requested layer as
 * its translucent counterpart so the form could be faded out, and that is exactly what made the
 * result see-through — a half-transparent body shows its own interior and the world behind it. The
 * cut is geometric now, so every layer keeps the opacity and the texture its renderer chose.</p>
 *
 * <p>One wrapper per layer for the duration of a form's draw, because a clipper holds a partly
 * assembled quad: handing out a fresh one mid-model would drop whichever vertices were buffered in
 * the old one.</p>
 */
public final class FormClipProvider implements VertexConsumerProvider {

    private final VertexConsumerProvider delegate;
    private final Matrix4f toEntitySpace;
    private final Plane[] planes;

    private final Map<RenderLayer, VertexConsumer> wrapped = new HashMap<>();

    public FormClipProvider(VertexConsumerProvider delegate, Matrix4f toEntitySpace,
                            Plane... planes) {
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.planes = planes;
    }

    /**
     * Complains if any clipper finished a pass mid-quad.
     *
     * <p>Called after each form's draw. A clipper holds up to three vertices while it assembles a
     * quad, and a model that emits a count not divisible by four leaves them stranded — every
     * vertex after that is off by one and the geometry comes apart. Reported rather than assumed
     * because armour vanishing only when a chestplate <em>and</em> leggings are worn together is
     * exactly the shape a desync like that would have, and two rounds of reasoning about it from
     * screenshots came out wrong.</p>
     */
    public void reportPending(String pass) {
        if (DIAGNOSE) {
            Cataclysm.LOGGER.info("[MorphClip] {} {}", pass,
                    parzival.cataclysm.compat.EtfRenderContextCompat.describe());
        }

        wrapped.forEach((layer, consumer) -> {
            String texture = RenderLayerTextures.of(layer).map(Object::toString).orElse("<none>");

            if (!(consumer instanceof FormClipVertexConsumer clipper)) {
                // Layers that pass through unclipped were previously invisible to this report, which
                // hid the question that mattered: whether ETF asks for its emissive layer during a
                // transformation at all. A layer that is never requested and one that is requested
                // and drops everything look identical on screen and must not look identical here.
                if (DIAGNOSE) {
                    Cataclysm.LOGGER.info("[MorphClip] {} {} unclipped format={}",
                            pass, texture, layer.getVertexFormat());
                }
                return;
            }

            if (clipper.bufferedVertices() != 0) {
                String line = pass + " " + texture + " left " + clipper.bufferedVertices() + " vertices buffered";
                if (REPORTED.add(line)) {
                    Cataclysm.LOGGER.warn("[MorphClip] {}", line);
                }
            }

            // Toggled by /morphdebug clip, because it is per layer per pass per frame.
            if (DIAGNOSE) {
                Cataclysm.LOGGER.info("[MorphClip] {} {} in={} out={}",
                        pass, texture, clipper.verticesIn(), clipper.verticesOut());
            }
        });
    }

    /**
     * Whether to log every layer's vertex counts, toggled by {@code /morphdebug clip}.
     *
     * <h2>Why this is the measurement that matters</h2>
     * <p>Four theories about geometry vanishing during a transformation were argued from bytecode and
     * all four were wrong. This distinguishes the only two things that can actually be happening, and
     * does it in one line per layer:</p>
     *
     * <ul>
     *   <li><b>A layer that never appears</b> — the renderer did not draw that geometry at all, so the
     *       fault is upstream of this mod, in whichever mod decides what model to use.</li>
     *   <li><b>A layer with {@code in} high and {@code out} zero or much lower</b> — the geometry
     *       arrived and this clipper discarded it, so the fault is here.</li>
     * </ul>
     *
     * <p>Comparing the totals against a frame outside a transformation also says whether the same
     * model is being drawn: a custom entity model carries several times the vertices of the vanilla
     * one, so a collapse in {@code in} means a different model, not a clipping bug.</p>
     */
    public static boolean DIAGNOSE = false;

    /** One during-render sample per pass is enough; getBuffer is called hundreds of times. */
    private boolean sampled;

    private static final java.util.Set<String> REPORTED = new java.util.HashSet<>();

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        // The delegate is asked EVERY time, never cached.
        //
        // VertexConsumerProvider.Immediate is not a lookup table: it tracks a current layer and
        // flushes the previous one when that changes. Handing back a wrapper that still points at a
        // builder obtained on an earlier visit therefore writes into a buffer vanilla has already
        // drawn and moved past.
        //
        // ArmorFeatureRenderer is what exposed it. It renders HEAD, CHEST, LEGS, FEET, and leggings
        // are the one slot on the inner model — so the layers go layer_1, layer_1, layer_2,
        // layer_1. A chestplate alone or leggings alone never alternates; wearing BOTH does, and
        // the return trip to layer_1 landed in a stale builder. That is exactly why the armour only
        // vanished with the two of them on.
        // Sampled here, not in reportPending: that runs after dispatcher.render has returned, by which
        // point ETF has reset its own state, so a healthy pass and a broken one read identically. This
        // is mid-render — the model is being drawn right now — which is the only moment the answer
        // means anything.
        if (DIAGNOSE && !sampled) {
            sampled = true;
            Cataclysm.LOGGER.info("[MorphClip] DURING-RENDER {}",
                    parzival.cataclysm.compat.EtfRenderContextCompat.describe());
        }

        VertexConsumer buffer = delegate.getBuffer(layer);

        // The clipper itself is kept, because it may be holding a partly assembled quad that would
        // be lost if it were rebuilt mid-model. Only its target moves.
        VertexConsumer existing = wrapped.get(layer);
        if (existing instanceof FormClipVertexConsumer clipper) {
            clipper.retarget(buffer);
            return clipper;
        }
        if (existing != null) {
            return buffer;
        }

        // Gear is clipped exactly like a body, and that is what gives it a transition.
        //
        // It was exempted for a while — drawn whole by one nominated pass — to fix armour vanishing
        // when a chestplate or leggings were worn. That was aimed at the wrong cause twice over:
        // first the pacing, which consumed an entire player within a few ticks when the target was
        // enormous, and then the stale buffer above. Neither had anything to do with gear as such.
        //
        // The three passes cover complementary regions, so clipping gear draws it exactly once
        // across them — the departing form's armour cut away as the arriving form's appears.

        // Only the entity vertex format is clipped. The clipper rebuilds every vertex through the
        // fourteen-argument overload, which carries colour, overlay, light and a normal — handing
        // that to a layer whose format has no such elements writes nonsense into the buffer. The
        // armour glint is the case that matters, drawing on a texture-only layer, so enchanted gear
        // arrives here with a format that cannot take these vertices. Those layers pass through
        // unclipped, which leaves them whole rather than corrupt.
        if (layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL) {
            wrapped.put(layer, buffer);
            return buffer;
        }

        FormClipVertexConsumer clipper = new FormClipVertexConsumer(buffer, toEntitySpace, planes);
        clipper.owner = this;
        wrapped.put(layer, clipper);
        return clipper;
    }
}
