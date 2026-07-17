package parzival.cataclysm.hurling.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;
import team.lodestar.lodestone.systems.rendering.VFXBuilders;
import team.lodestar.lodestone.systems.rendering.trail.TrailPoint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Contrails streaming off the tips of a hurled weapon.
 *
 * <p>The tips come from the item's own texture ({@link HurlingTipLocator}) and
 * are sampled with the exact matrix the item is rendered with — display
 * transform included — so a trail stays pinned to the blade point no matter how
 * the weapon banks, spins or lays over.</p>
 *
 * <p>Sampling happens once per entity tick (the renderer runs per frame), which
 * keeps the streak's length independent of framerate. The ribbon geometry, the
 * camera-facing math and the batching are all Lodestone's
 * {@code WorldVFXBuilder#renderTrail}; this only supplies the points.</p>
 *
 * <p>State lives here rather than on the entity so that no Lodestone or
 * client-only class is ever referenced from the common entity class.</p>
 */
public final class HurlingTrailManager {
    /** Ticks of history kept — the visible length of the streak. */
    private static final int TRAIL_LENGTH = 8;
    /** Half-width of the ribbon at the weapon, in blocks. */
    private static final float TRAIL_WIDTH = 0.3F;
    /** Width kept at the very tail — the streak thins to a fine point as it dissipates. */
    private static final float TRAIL_TAIL_WIDTH_FRACTION = 0.08F;
    /** Lodestone will not draw a trail shorter than this. */
    private static final int MIN_TRAIL_POINTS = 3;
    /** Silver-white: reads against sky, grass and stone alike. */
    private static final float TRAIL_RED = 0.97F;
    private static final float TRAIL_GREEN = 0.97F;
    private static final float TRAIL_BLUE = 1.0F;
    /**
     * Overall opacity of the streak (peak, at the tail/middle). Deliberately low so
     * it reads as air being cut rather than a solid ribbon. The head additionally
     * fades in via the texture's V gradient, so the weapon end is fainter still.
     * Tunable — raise toward 1.0 for a bolder trail. Note the shader discards
     * fragments below 0.1 final alpha, so the very faintest head sliver is clipped
     * (hidden inside the blade by {@link #HEAD_NUDGE}).
     */
    private static final float TRAIL_ALPHA = 0.28F;
    /**
     * Blocks to push the drawn head past the blade tip, along the tip's outward
     * direction, so the faded-in head overhangs the blade and the solid part of the
     * streak reaches the weapon instead of starting in a visible gap behind it.
     */
    private static final double HEAD_NUDGE = 0.16D;

    private static final Map<HurledWeaponEntity, State> STATES = new WeakHashMap<>();

    /** One-time confirmation that geometry actually reached the buffer. */
    private static boolean debugDrawReported = false;

    private static final class State {
        private final List<Deque<Vec3d>> trails = new ArrayList<>();
        private int lastSampledAge = Integer.MIN_VALUE;
    }

    private HurlingTrailManager() {
    }

    /**
     * Samples this tick's tip positions and draws the trails.
     *
     * @param modelMatrix the matrix the item model is rendered with, before its
     *                    display transform is applied
     * @param matrices    the stack at the entity's render origin
     */
    public static void renderTrails(HurledWeaponEntity entity, ItemStack stack, BakedModel model,
                                    Matrix4f tipLocalMatrix, MatrixStack matrices,
                                    VertexConsumerProvider consumers, float tickDelta) {
        List<Vector3f> tips = HurlingTipLocator.getTips(stack);
        if (tips.isEmpty()) return;

        State state = STATES.computeIfAbsent(entity, ignored -> new State());
        while (state.trails.size() < tips.size()) {
            state.trails.add(new ArrayDeque<>());
        }

        Vec3d renderPos = new Vec3d(
                MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX()),
                MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY()),
                MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ()));

        // A stuck or pinned weapon is not cutting the air any more: let the
        // streak drain out behind it instead of hanging frozen in place.
        boolean emitting = !entity.isStuckRenderState() && !entity.isPinnedRenderState();

        // The tip's world position THIS frame — recomputed every frame from the
        // interpolated render position, so the head of the ribbon stays glued to
        // the blade instead of lagging a tick behind it.
        Matrix4f tipMatrix = withDisplayTransform(model, tipLocalMatrix);

        // History (body/tail) is only appended once per entity tick, so the
        // streak's length stays framerate-independent.
        boolean sampleThisTick = entity.age != state.lastSampledAge;
        if (sampleThisTick) {
            state.lastSampledAge = entity.age;
        }

        for (int i = 0; i < state.trails.size(); i++) {
            Deque<Vec3d> trail = state.trails.get(i);
            Vec3d liveTip = (emitting && i < tips.size())
                    ? tipWorld(tipMatrix, tips.get(i), renderPos)
                    : null;

            if (sampleThisTick) {
                if (liveTip != null) {
                    trail.addLast(liveTip);
                } else if (!trail.isEmpty()) {
                    // Draining: retire the oldest point so the streak recedes.
                    trail.pollFirst();
                }
                while (trail.size() > TRAIL_LENGTH) {
                    trail.pollFirst();
                }
            }

            // Draw the sampled history, then extend it past the live tip so the
            // head reaches (and overhangs) the weapon even mid-tick. History keeps
            // the TRUE tip; only the drawn head is nudged outward, so the body
            // stays accurate while the faded head laps onto the blade.
            Vec3d drawHead = liveTip == null ? null : nudgeOutward(liveTip, renderPos, HEAD_NUDGE);
            drawTrail(trail, drawHead, renderPos, matrices, consumers);
        }
    }

    /** Push {@code tip} a little further along its direction from {@code center}. */
    private static Vec3d nudgeOutward(Vec3d tip, Vec3d center, double amount) {
        Vec3d dir = tip.subtract(center);
        double len = dir.length();
        if (len < 1.0E-6D) return tip;
        return tip.add(dir.multiply(amount / len));
    }

    /**
     * World position of a tip this frame. The matrix is rotation-only, so the
     * transformed tip is a plain offset from the weapon's centre; adding the
     * entity's interpolated render position gives a world point.
     */
    private static Vec3d tipWorld(Matrix4f tipMatrix, Vector3f tip, Vec3d renderPos) {
        Vector4f offset = tipMatrix.transform(new Vector4f(tip.x, tip.y, tip.z, 1.0F));
        return renderPos.add(offset.x(), offset.y(), offset.z());
    }

    /**
     * The item's display transform is applied inside {@code renderItem}, after
     * the matrix handed to the renderer, so the tip has to walk through it too
     * or the trail would ignore the item's own scale and rotation.
     */
    private static Matrix4f withDisplayTransform(BakedModel model, Matrix4f modelMatrix) {
        MatrixStack scratch = new MatrixStack();
        scratch.peek().getPositionMatrix().mul(modelMatrix);
        model.getTransformation()
                .getTransformation(ModelTransformationMode.THIRD_PERSON_RIGHT_HAND)
                .apply(false, scratch);
        return new Matrix4f(scratch.peek().getPositionMatrix());
    }

    private static void drawTrail(Deque<Vec3d> trail, Vec3d liveHead, Vec3d renderPos,
                                  MatrixStack matrices, VertexConsumerProvider consumers) {
        // Oldest point first: Lodestone feeds the width function 0 at the head
        // of the list and 1 at the end, so ordering tail-to-tip tapers the
        // ribbon to nothing behind the weapon and leaves it full at the blade.
        // The live tip is appended last so the ribbon reaches the actual blade.
        List<TrailPoint> points = new ArrayList<>(trail.size() + 1);
        for (Vec3d worldPoint : trail) {
            points.add(new TrailPoint(worldPoint.subtract(renderPos)));
        }
        if (liveHead != null && (trail.isEmpty() || !trail.peekLast().equals(liveHead))) {
            points.add(new TrailPoint(liveHead.subtract(renderPos)));
        }

        if (points.size() < MIN_TRAIL_POINTS) return;

        if (!debugDrawReported) {
            debugDrawReported = true;
            Cataclysm.LOGGER.info("[trail] first draw: points={} first={} last={} renderType={}",
                    points.size(), points.get(0).getPosition(), points.get(points.size() - 1).getPosition(),
                    HurlingTrailRenderTypes.TRAIL);
        }

        // Width ramps from a thin tail to full at the blade, but never all the
        // way to zero — a hard taper to nothing makes the streak read as a
        // faint sliver rather than a solid contrail.
        //
        // ALL shaping is done here by the width function; hurling_trail.png is a
        // flat opaque white square with no alpha gradient of its own. The render
        // type's shader (vanilla position_color_tex_lightmap) is just
        // `texture * vertexColor` with an alpha discard at 0.1 and no lightmap or
        // fog term, so RGB out is always white — the streak can never be black.
        // What LOOKED like a "fade to black" was low-alpha texels going
        // transparent and showing the dark scene behind; a feather baked into the
        // texture only hurt, because the ribbon is thin and its edges (which take
        // u=0/u=1) dominate what you see, so any transparent edge swallowed the
        // whole streak. Keep the texture opaque and let width do the tapering.
        // Submit the ribbon into the entity's buffer. We only borrow Lodestone's
        // geometry — setFormat wires up the vertex writer for our format, and the
        // explicit vertex consumer overrides the deferred one createWorld() picks.
        //
        // Use setColorRaw + setAlpha, NOT setColor: VFXBuilders.setColor(r,g,b)
        // DIVIDES each channel by 255 (it expects a 0-255 range), so passing our
        // 0-1 values through it produced ~0.004 — an opaque *black* ribbon. That
        // single units mismatch was the whole "trail is black" saga.
        VFXBuilders.createWorld()
                .setVertexConsumer(consumers.getBuffer(HurlingTrailRenderTypes.TRAIL))
                .setFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT)
                .setColorRaw(TRAIL_RED, TRAIL_GREEN, TRAIL_BLUE)
                .setAlpha(TRAIL_ALPHA)
                .renderTrail(matrices, points, progress ->
                        TRAIL_WIDTH * MathHelper.lerp(progress, TRAIL_TAIL_WIDTH_FRACTION, 1.0F));

        // Flush THIS layer now with the shader colour pinned to white. The vanilla
        // shader also multiplies by ColorModulator (the global RenderSystem shader
        // colour); it measured white here, but pinning it costs nothing and keeps
        // the trail's colour independent of whatever else drew this frame.
        if (consumers instanceof VertexConsumerProvider.Immediate immediate) {
            float[] prev = RenderSystem.getShaderColor().clone();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            immediate.draw(HurlingTrailRenderTypes.TRAIL);
            RenderSystem.setShaderColor(prev[0], prev[1], prev[2], prev[3]);
        }
    }
}
