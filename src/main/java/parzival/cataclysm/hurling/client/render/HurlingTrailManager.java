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
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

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
    /**
     * Lodestone's {@code renderTrail} early-returns below 2 points, so 2 is the real
     * floor. Kept at the floor so a draining trail (weapon caught/recalled) shrinks
     * all the way out instead of popping when it drops below a higher threshold.
     */
    private static final int MIN_TRAIL_POINTS = 2;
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
     * How far along the weapon's length (model-space **Y**) the trail anchors sit,
     * as a fraction of the sprite-derived tip offset (~±0.47). Only Y is used — see
     * {@link #tipWorld}: the tips' X component was pushing the anchors sideways off
     * the blade. 1.0 puts them at the model's ends; lower pulls them in toward the
     * centre if the trail starts slightly past the visible tip.
     */
    private static final float TIP_SCALE = 1.0F;
    /**
     * Blocks to push the drawn head past the anchor along its outward direction.
     * Left at 0: with {@link #TIP_SCALE} pulling the anchor onto the blade, an
     * outward nudge only re-opens the gap. Kept as a knob in case a slight overhang
     * is wanted later.
     */
    private static final double HEAD_NUDGE = 0.0D;
    /**
     * Diagnostic toggle — draws a red sphere exactly where each trail's head anchor
     * is computed to be. Off by default; flip to true if the trail ever looks
     * detached from the weapon again. This is what finally located the anchor bug
     * (changelog #31) after several wrong guesses: if the sphere sits on the blade
     * the anchor is right and the problem is the ribbon/fade, and if it floats
     * beside the weapon the tip maths is off — and the offset direction tells you
     * which axis. Measure, don't guess.
     */
    private static final boolean DEBUG_TIP_MARKERS = false;

    /**
     * Live trail state per weapon. Deliberately a strong map, not a WeakHashMap:
     * when the weapon is caught or recalled its entity is removed, and the streak
     * has to outlive it long enough to drain out instead of vanishing mid-air.
     * Entries are dropped by {@link #tickTrails} once an orphaned trail is empty.
     */
    private static final Map<HurledWeaponEntity, State> STATES = new HashMap<>();

    /** One-time confirmation that geometry actually reached the buffer. */
    private static boolean debugDrawReported = false;

    private static final class State {
        private final List<Deque<Vec3d>> trails = new ArrayList<>();
        private int lastSampledAge = Integer.MIN_VALUE;
        /**
         * World-space points (tail → head) staged by {@link #sampleTrails} during the
         * entity pass and consumed by {@link #renderQueued} in the late world-render
         * pass. Null when the weapon didn't render this frame — then the trail is
         * drawn from history alone, which is what lets an orphaned streak finish.
         */
        private List<List<Vec3d>> pendingDraw;
    }

    private HurlingTrailManager() {
    }

    /**
     * Advances each trail's history for this frame and queues its world-space
     * points for drawing. Called from the entity renderer (which has the item's
     * transforms), but does NOT draw — see {@link #renderQueued}.
     *
     * @param tipLocalMatrix the item's local render matrix (rotations/scale),
     *                       before its display transform is applied
     */
    public static void sampleTrails(HurledWeaponEntity entity, ItemStack stack, BakedModel model,
                                    Matrix4f tipLocalMatrix, float tickDelta) {
        List<Vector3f> tips = HurlingTipLocator.getTips(stack, model);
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

        Matrix4f tipMatrix = withDisplayTransform(model, tipLocalMatrix);

        // History (body/tail) is only appended once per entity tick, so the
        // streak's length stays framerate-independent.
        boolean sampleThisTick = entity.age != state.lastSampledAge;
        if (sampleThisTick) {
            state.lastSampledAge = entity.age;
        }

        List<List<Vec3d>> perTrail = new ArrayList<>(state.trails.size());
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

            // The history keeps the TRUE tip; only the drawn head is nudged
            // outward so it overhangs the blade while the body stays accurate.
            List<Vec3d> worldPoints = new ArrayList<>(trail.size() + 1);
            worldPoints.addAll(trail);
            if (liveTip != null) {
                worldPoints.add(nudgeOutward(liveTip, renderPos, HEAD_NUDGE));
            }
            perTrail.add(worldPoints);
        }
        state.pendingDraw = perTrail;
    }

    /**
     * Drains trails whose weapon is gone (caught, recalled, or otherwise removed) so
     * the streak finishes naturally instead of popping out of existence with the
     * entity. One point per client tick — the same rate the trail is laid down — and
     * the state is dropped once empty. Also clears everything when leaving a world.
     */
    public static void tickTrails(boolean inWorld) {
        if (!inWorld) {
            STATES.clear();
            return;
        }

        Iterator<Map.Entry<HurledWeaponEntity, State>> iterator = STATES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<HurledWeaponEntity, State> entry = iterator.next();
            if (!entry.getKey().isRemoved()) continue;  // still flying: sampleTrails owns it

            State state = entry.getValue();
            boolean anyLeft = false;
            for (Deque<Vec3d> trail : state.trails) {
                if (!trail.isEmpty()) {
                    trail.pollFirst();
                    anyLeft |= !trail.isEmpty();
                }
            }
            if (!anyLeft) iterator.remove();
        }
    }

    /**
     * Draws every queued trail, then clears the queue. Called once per frame from
     * a late world-render callback ({@code WorldRenderEvents.LAST}), by which point
     * translucent water and clouds are already drawn — so the streak sits over them
     * rather than behind. Points are world-space; the matrix stack here carries only
     * the camera rotation, so each point is offset by the camera position (exactly
     * how entities are placed), giving identical positioning to the old entity-pass
     * draw.
     */
    public static void renderQueued(MatrixStack matrices, Vec3d cameraPos, VertexConsumerProvider consumers) {
        if (STATES.isEmpty()) return;
        if (matrices == null || cameraPos == null || consumers == null) {
            for (State state : STATES.values()) state.pendingDraw = null;
            return;
        }

        // Under Fabulous the depth buffer has been overwritten by the time LAST runs, and the trail is
        // depth-tested; the scene's depth goes back first. See LateWorldDraw.
        parzival.cataclysm.client.render.LateWorldDraw.prepareDepth();

        boolean submittedAny = false;
        for (State state : STATES.values()) {
            // Staged points when the weapon rendered this frame (they carry the live
            // head); otherwise fall back to the history, so a trail whose weapon was
            // caught or recalled keeps drawing while it drains.
            List<List<Vec3d>> perTrail = state.pendingDraw;
            if (perTrail == null) {
                perTrail = new ArrayList<>(state.trails.size());
                for (Deque<Vec3d> trail : state.trails) {
                    perTrail.add(new ArrayList<>(trail));
                }
            }
            state.pendingDraw = null;

            for (List<Vec3d> worldPoints : perTrail) {
                submittedAny |= submitTrail(worldPoints, cameraPos, matrices, consumers);
                if (DEBUG_TIP_MARKERS && !worldPoints.isEmpty()) {
                    debugMarker(worldPoints.get(worldPoints.size() - 1), cameraPos, matrices, consumers);
                    submittedAny = true;
                }
            }
        }

        // Flush our layer once, with the shader colour pinned to white so the
        // trail's colour never depends on whatever else drew this frame.
        if (submittedAny && consumers instanceof VertexConsumerProvider.Immediate immediate) {
            float[] prev = RenderSystem.getShaderColor().clone();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            immediate.draw(HurlingTrailRenderTypes.trail());
            RenderSystem.setShaderColor(prev[0], prev[1], prev[2], prev[3]);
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
     * World position of a tip this frame. The tip's model-space offset is scaled by
     * {@link #TIP_SCALE} toward the item centre (so the trail anchors on the blade,
     * not in the empty space beyond the sprite corner) and then transformed by the
     * item's render matrix and added to the entity's interpolated render position.
     */
    private static Vec3d tipWorld(Matrix4f tipMatrix, Vector3f tip, Vec3d renderPos) {
        // X is used again now that HurlingTipLocator returns the *middle* of the
        // topmost/bottommost opaque rows: that X is the horizontal centre of the
        // artwork at the weapon's ends, so it sits ON the model. (It had to be
        // zeroed while the tips were diagonal sprite corners, whose X shoved the
        // anchor off to one side — changelog #31.) TIP_SCALE still trims the reach
        // along the length only.
        Vector4f offset = tipMatrix.transform(
                new Vector4f(tip.x, tip.y * TIP_SCALE, tip.z, 1.0F));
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

    /**
     * Diagnostic: a small sphere at a world position, drawn with Lodestone's
     * {@code renderSphere} so it is visible from every angle. Used to show exactly
     * where the trail's head anchor lands relative to the weapon model.
     */
    private static void debugMarker(Vec3d world, Vec3d cameraPos,
                                    MatrixStack matrices, VertexConsumerProvider consumers) {
        matrices.push();
        matrices.translate(world.x - cameraPos.x, world.y - cameraPos.y, world.z - cameraPos.z);
        VFXBuilders.createWorld()
                .setVertexConsumer(HurlingTrailRenderTypes.buffer(consumers, HurlingTrailRenderTypes.trail()))
                .setFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT)
                .setColorRaw(1.0F, 0.15F, 0.15F)
                .setAlpha(1.0F)
                .renderSphere(matrices, 0.05F, 8, 8);
        matrices.pop();
    }

    /**
     * Submits one ribbon (points ordered tail → head) into the trail layer's
     * buffer via Lodestone's {@code VFXBuilders.renderTrail}. Positions are
     * camera-relative; the matrix stack carries the camera rotation.
     */
    private static boolean submitTrail(List<Vec3d> worldPoints, Vec3d cameraPos,
                                       MatrixStack matrices, VertexConsumerProvider consumers) {
        if (worldPoints.size() < MIN_TRAIL_POINTS) return false;

        List<TrailPoint> points = new ArrayList<>(worldPoints.size());
        for (Vec3d worldPoint : worldPoints) {
            points.add(new TrailPoint(worldPoint.subtract(cameraPos)));
        }

        if (!debugDrawReported) {
            debugDrawReported = true;
            Cataclysm.LOGGER.debug("[trail] first draw: points={} renderType={}",
                    points.size(), HurlingTrailRenderTypes.TRAIL);
        }

        // Use setColorRaw + setAlpha, NOT setColor: VFXBuilders.setColor(r,g,b)
        // DIVIDES each channel by 255 (changelog #28). The vertex consumer is
        // overridden to the world's immediate buffer so the draw lands in the
        // WorldRenderEvents.LAST pass rather than Lodestone's deferred VFX buffer.
        VFXBuilders.createWorld()
                .setVertexConsumer(HurlingTrailRenderTypes.buffer(consumers, HurlingTrailRenderTypes.trail()))
                .setFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT)
                .setColorRaw(TRAIL_RED, TRAIL_GREEN, TRAIL_BLUE)
                .setAlpha(TRAIL_ALPHA)
                .renderTrail(matrices, points, progress ->
                        TRAIL_WIDTH * MathHelper.lerp(progress, TRAIL_TAIL_WIDTH_FRACTION, 1.0F));
        return true;
    }
}
