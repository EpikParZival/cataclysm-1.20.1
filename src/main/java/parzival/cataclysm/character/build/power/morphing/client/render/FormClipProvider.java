package parzival.cataclysm.character.build.power.morphing.client.render;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.client.render.FormClipVertexConsumer.Plane;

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
    private final Plane[][] groups;

    /**
     * Where this pass's band comes from, or null when it draws none.
     *
     * <p>Asked per layer, because the band has its own opinion about what deserves a rim: a body always,
     * gear only when this change moves or alters it, and nothing at all for the rest — for which it
     * answers with a consumer that discards. Passing that answer to the clipper is what lets one walk of
     * the body serve both.</p>
     */
    private VertexConsumerProvider band;

    // Handed in by the renderer, which built it once for the whole frame — so every clipper and every
    // band pass this frame cuts and lights along the same curve, and an edit to the config can never
    // land between two of them.
    private final MorphSway sway;

    private final Map<RenderLayer, VertexConsumer> wrapped = new HashMap<>();

    public FormClipProvider(VertexConsumerProvider delegate, Matrix4f toEntitySpace,
                            MorphSway sway, Plane[]... groups) {
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.sway = sway;
        this.groups = groups;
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
    /**
     * Whether this layer's geometry is echoed to the band as well as clipped.
     *
     * <h2>The shadow is cut but never lit</h2>
     * <p>The entity shadow shares the body's vertex format — checked in the class file, not assumed —
     * so anything that treats "the body's format" as "the body" catches it too. It should be
     * <b>clipped</b>, because it belongs to the form and ought to go with it: the shadow thinning away
     * as its owner does is most of what sells the change reaching the ground.</p>
     *
     * <p>It must never be <b>lit</b>. The shadow is a quad lying flat on the ground under the feet, so
     * a rim crossing it is not an edge running around a body — it is a bright line drawn across the
     * floor, and with the rim's own glow on top of it the whole ground around the player lights up.
     * The band's job is to light a silhouette, and a shadow does not have one.</p>
     *
     * <p>Both walks clip it, and that is safe rather than double-drawn: the arriving pass keeps what
     * lies between the rims and the departing pass keeps everything outside them, so the two regions
     * meet exactly and every part of the shadow is drawn once by one of them. That also means it never
     * blinks out mid-change, which one pass alone could not manage — at the start of a change the
     * ground is entirely outside the arriving slab, and at the end it is entirely inside it.</p>
     */
    private boolean lights(RenderLayer layer) {
        return band != null && !RenderLayerTextures.isShadow(layer);
    }

    /**
     * Whether a layer's vertices can be cut and rebuilt: the entity format, and the world's block
     * format.
     *
     * <p>The block format is how a block form is drawn now that it is lit like a placed block, so
     * leaving it out made block forms pop in whole, with no cut and no rim. It takes the same
     * fourteen-argument vertex: vanilla's buffer builder writes it on the same fast path as the entity
     * format and simply skips the overlay, which the block format does not have.</p>
     */
    public static boolean isClippable(RenderLayer layer) {
        return layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL
                || layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL;
    }

    /** Gives this pass a band to draw alongside its geometry. */
    public FormClipProvider withBand(VertexConsumerProvider band) {
        this.band = band;
        return this;
    }

    public void reportPending(String pass) {
        if (DIAGNOSE) {
            Cataclysm.LOGGER.info("[MorphClip] {} {}", pass,
                    parzival.cataclysm.compat.EtfRenderContextCompat.describe());
        }

        wrapped.forEach((layer, consumer) -> {
            if (!(consumer instanceof FormClipVertexConsumer clipper)) {
                // Layers that pass through unclipped were previously invisible to this report, which
                // hid the question that mattered: whether ETF asks for its emissive layer during a
                // transformation at all. A layer that is never requested and one that is requested
                // and drops everything look identical on screen and must not look identical here.
                if (DIAGNOSE) {
                    Cataclysm.LOGGER.info("[MorphClip] {} {} unclipped format={}",
                            pass, textureOf(layer), layer.getVertexFormat());
                }
                return;
            }

            // The texture's name is only worked out when there is something to say about it. This
            // runs once per layer per pass per frame, and building a string that is then thrown away
            // is the kind of cost that hides in a profile as "rendering".
            if (clipper.bufferedVertices() != 0) {
                String line = pass + " " + textureOf(layer) + " left " + clipper.bufferedVertices()
                        + " vertices buffered";
                if (REPORTED.add(line)) {
                    Cataclysm.LOGGER.warn("[MorphClip] {}", line);
                }
            }

            // Toggled by /morphdebug clip, because it is per layer per pass per frame.
            if (DIAGNOSE) {
                Cataclysm.LOGGER.info("[MorphClip] {} {} in={} out={}",
                        pass, textureOf(layer), clipper.verticesIn(), clipper.verticesOut());
            }
        });
    }

    private static String textureOf(RenderLayer layer) {
        return RenderLayerTextures.of(layer).map(Object::toString).orElse("<none>");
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
    /**
     * Names every layer this pass was asked for and whether it was clipped, once per distinct answer.
     *
     * <p>Unlike {@link #reportPending} this is not behind the switch, for the same reason the trinket
     * trace is not: a layer that never reaches a clipper and a layer that clips to nothing look
     * identical on screen, and that question has now been asked once too often to keep re-deriving.</p>
     */
    public void reportClipped(String pass) {
        wrapped.forEach((layer, consumer) -> {
            // Keyed on the layer itself so the string is only ever built for a layer not yet named.
            if (!REPORTED_LAYERS.add(new Seen(pass, layer))) return;

            Cataclysm.LOGGER.info("[MorphClip] {} {} clipped={}", pass, textureOf(layer),
                    consumer instanceof FormClipVertexConsumer);
        });
    }

    private record Seen(String pass, RenderLayer layer) {
    }

    private static final java.util.Set<Seen> REPORTED_LAYERS = new java.util.HashSet<>();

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

        MorphTransitionRenderer.Profiler.layers++;

        VertexConsumer buffer = delegate.getBuffer(layer);

        // The clipper itself is kept, because it may be holding a partly assembled quad that would
        // be lost if it were rebuilt mid-model. Only its target moves.
        VertexConsumer existing = wrapped.get(layer);
        if (existing instanceof FormClipVertexConsumer clipper) {
            clipper.retarget(buffer);
            if (lights(layer)) clipper.band(band.getBuffer(layer));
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

        // Only formats that can take a rebuilt vertex are clipped. The clipper rebuilds every vertex
        // through the fourteen-argument overload, which carries colour, overlay, light and a normal —
        // handing that to a layer whose format has no such elements writes nonsense into the buffer.
        // The armour glint is the case that matters, drawing on a texture-only layer, so enchanted
        // gear arrives here with a format that cannot take these vertices. Those layers pass through
        // unclipped, which leaves them whole rather than corrupt.
        if (!isClippable(layer)) {
            wrapped.put(layer, buffer);
            return buffer;
        }

        FormClipVertexConsumer clipper = new FormClipVertexConsumer(buffer, toEntitySpace, sway, groups);
        if (lights(layer)) clipper.band(band.getBuffer(layer));
        clipper.owner = this;
        wrapped.put(layer, clipper);
        return clipper;
    }
}
