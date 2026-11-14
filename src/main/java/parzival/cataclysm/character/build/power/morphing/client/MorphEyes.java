package parzival.cataclysm.character.build.power.morphing.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Vector4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * Where a morph's eyes are actually <em>drawn</em>, as opposed to where vanilla says they are.
 *
 * <h2>Why vanilla's number is the wrong one</h2>
 * <p>An entity's eye height is a gameplay value: it decides where rays start and how tall the thing
 * is for line-of-sight. It is not art. A horse's is 95% of a 1.6-block hitbox — 1.52 — which lands
 * in the middle of its <b>neck</b>, well below the head the model draws. Wearing one, you look out
 * of its shoulders; talking to one, you have to address its neck to meet its gaze.</p>
 *
 * <h2>Asking the model instead</h2>
 * <p>{@code AnimalModel} publishes its head parts, and a part knows its own boxes and children. The
 * highest box centre under the head parts is a good stand-in for the face, and it generalises: every
 * biped, quadruped, bird and horse-like in the game, and any modded mob built on the same base.</p>
 *
 * <p><b>Approximate on purpose.</b> Part rotations are ignored — only pivots and box extents are
 * accumulated — because a model at rest is what we want to measure, not a model mid-stride. It is
 * far closer than the hitbox arithmetic it replaces, and {@code /morphdebug} prints the number so it
 * can be checked against the mob rather than argued about.</p>
 *
 * <h2>Camera only, deliberately</h2>
 * <p>This never touches {@code getActiveEyeHeight}. {@code Entity#getEyeY} reads the
 * {@code standingEyeHeight} <em>field</em> while {@code Camera} calls the <em>getter</em> — so
 * redirecting the getter moves the view and leaves every raycast, projectile origin and server-side
 * reach check on vanilla's value. The client and server never disagree about anything that matters,
 * which is the whole reason to take this route rather than changing the eye height outright.</p>
 */
public final class MorphEyes {

    /** Where {@code LivingEntityRenderer} plants the model before flipping it: 24 units up. */
    private static final float MODEL_ORIGIN_HEIGHT = 1.5F;
    private static final float MODEL_UNITS_PER_BLOCK = 16.0F;

    /** Vanilla's standard name for a head part, which is what makes the search work at all. */
    private static final String HEAD_PART = "head";

    /**
     * What a form's model turned out to have.
     *
     * @param hasHead whether a head part was found — false means the whole body <em>is</em> the
     *                face, as with a ghast or a slime, which changes how the morph is turned
     * @param eyeHeight where that head is drawn, or negative if there is no head to measure
     */
    private record Head(boolean hasHead, float eyeHeight) {}

    private static final Head NO_HEAD = new Head(false, -1.0F);

    /**
     * "Could not look yet" — as opposed to "looked, and there is no head".
     *
     * <p>Its own instance rather than a value, compared by identity: the two say the same thing about the
     * form and opposite things about whether the answer is worth keeping.</p>
     */
    private static final Head UNKNOWN = new Head(false, -1.0F);

    private static final Map<EntityType<?>, Head> HEADS = new HashMap<>();

    private MorphEyes() {}

    public static void clear() {
        HEADS.clear();
    }

    /**
     * Whether this form has a head that turns independently.
     *
     * <p>When it doesn't — a ghast, a slime, a shulker — the model faces wherever its <em>body</em>
     * points, and a body only turns when the player walks. Standing still and looking around, such a
     * morph would sit there staring in one direction while its wearer looked elsewhere.</p>
     */
    public static boolean hasHead(Entity entity) {
        return lookUp(entity).hasHead();
    }

    /**
     * The height the camera should sit at for this player's form, or a negative value to leave
     * vanilla's alone.
     */
    public static float drawnEyeHeight(Entity entity) {
        return lookUp(entity).eyeHeight();
    }

    private static Head lookUp(Entity entity) {
        if (!(entity instanceof PlayerEntity player) || !(entity instanceof MorphHolder holder)) {
            return NO_HEAD;
        }

        MorphState state = holder.cataclysm$getMorph();
        if (state.kind() != MorphState.Kind.ENTITY) {
            return NO_HEAD;
        }

        Head cached = HEADS.get(state.entityType());
        if (cached != null) {
            return cached;
        }

        Head measured = measure(player, state);

        // A form asked about before its proxy or its renderer existed used to answer "no head", and that
        // answer was kept for the session — so the form turned whole for ever after, body pinned to the
        // look direction, which is the "moves like a Roblox character" of it. A measurement that could not
        // be taken is no longer an answer, and is asked again next frame.
        if (measured != UNKNOWN) {
            HEADS.put(state.entityType(), measured);
        }

        return measured == UNKNOWN ? NO_HEAD : measured;
    }

    /**
     * Finds the head in whichever way this model exposes one.
     *
     * <p>Both families have to be handled, and missing the second is what kept camels and ghasts
     * broken through two attempts at this. {@code AnimalModel} — bipeds, quadrupeds, horses — hands
     * its head parts over directly. Everything newer (camel, frog, warden, sniffer, and most modded
     * mobs) is a {@code SinglePartEntityModel} with one root part and no such accessor, so the tree
     * is searched for a part named {@code "head"} instead; vanilla names them consistently, which is
     * the only reason that works.</p>
     *
     * <p>A model with neither — a ghast, whose entire body is its face — reports no head, and that
     * answer is useful in its own right rather than a failure.</p>
     */
    private static Head measure(PlayerEntity player, MorphState state) {
        Entity proxy = ClientMorphs.proxyFor(player, state);
        if (proxy == null) {
            return UNKNOWN;
        }

        EntityRenderer<?> renderer = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(proxy);
        if (!(renderer instanceof LivingEntityRenderer<?, ?> livingRenderer)) {
            return UNKNOWN;
        }

        EntityModel<?> model = livingRenderer.getModel();

        // Model space runs downwards, so the highest drawn point is the smallest Y.
        float highest = Float.MAX_VALUE;

        if (model instanceof AnimalModel<?> animal) {
            for (ModelPart head : animal.getHeadParts()) {
                highest = Math.min(highest, highestBoxCentre(head, 0.0F));
            }
        } else if (model instanceof SinglePartEntityModel<?> single) {
            highest = findAndMeasureHead(single.getPart(), 0.0F);
        }

        if (highest == Float.MAX_VALUE) {
            return NO_HEAD;
        }

        return new Head(true, toWorldHeight(livingRenderer, (LivingEntity) proxy, highest));
    }

    /**
     * Puts a model-space height through the same transforms the renderer uses to draw it.
     *
     * <p>Model units alone are not the answer, because renderers resize what they draw. A giant is
     * the extreme: {@code GiantEntityRenderer} scales an ordinary zombie model by six, so a head
     * measured at 1.6 blocks is really drawn at about eleven — which is exactly how far out the
     * giant's camera was. Replaying {@code scale(-1,-1,1)}, then the renderer's own sizing, then
     * {@code translate(0,-1.501,0)} onto a scratch matrix reproduces
     * {@code LivingEntityRenderer#render} and gets the answer for any renderer, vanilla or modded,
     * without knowing what it does.</p>
     */
    private static float toWorldHeight(LivingEntityRenderer<?, ?> renderer, LivingEntity proxy,
                                       float modelY) {
        MatrixStack matrices = new MatrixStack();
        matrices.scale(-1.0F, -1.0F, 1.0F);

        try {
            @SuppressWarnings("unchecked")
            LivingEntityRenderer<LivingEntity, ?> sized = (LivingEntityRenderer<LivingEntity, ?>) renderer;
            sized.scale(proxy, matrices, 1.0F);
        } catch (Throwable awkwardRenderer) {
            // A renderer that won't size outside a real draw still gets measured, just unscaled.
            Cataclysm.LOGGER.debug("[Morph] Could not replay {}'s scale; measuring unscaled",
                    renderer.getClass().getSimpleName());
        }

        matrices.translate(0.0F, -1.501F, 0.0F);

        Vector4f point = matrices.peek().getPositionMatrix()
                .transform(new Vector4f(0.0F, modelY / MODEL_UNITS_PER_BLOCK, 0.0F, 1.0F));
        return point.y();
    }

    /**
     * Walks the tree for a part named {@value #HEAD_PART} and measures it where it is found.
     *
     * <p>Searching and measuring in one pass so the pivot accumulated on the way down is the pivot
     * used — finding the part first and then re-deriving its ancestors' offsets is two chances to
     * disagree about the same number.</p>
     *
     * @return the topmost box centre in model space, or {@code Float.MAX_VALUE} if there is no head
     */
    private static float findAndMeasureHead(ModelPart part, float inheritedPivotY) {
        Map<String, ModelPart> children = part.children;
        float pivot = inheritedPivotY + part.pivotY;

        ModelPart head = children.get(HEAD_PART);
        if (head != null) {
            return highestBoxCentre(head, pivot);
        }

        float highest = Float.MAX_VALUE;
        for (ModelPart child : children.values()) {
            highest = Math.min(highest, findAndMeasureHead(child, pivot));
        }
        return highest;
    }

    /**
     * Walks a part and everything hanging off it, accumulating pivots, and returns the topmost box
     * centre in model space.
     */
    private static float highestBoxCentre(ModelPart part, float inheritedPivotY) {
        float pivot = inheritedPivotY + part.pivotY;
        float highest = Float.MAX_VALUE;

        for (ModelPart.Cuboid cuboid : part.cuboids) {
            highest = Math.min(highest, pivot + (cuboid.minY + cuboid.maxY) * 0.5F);
        }

        for (ModelPart child : part.children.values()) {
            highest = Math.min(highest, highestBoxCentre(child, pivot));
        }

        return highest;
    }
}
