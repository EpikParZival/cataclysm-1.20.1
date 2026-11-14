package parzival.cataclysm.character.build.power.morphing.client.render;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.AnimalModel;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;

/**
 * The first-person hand of whatever the wearer is.
 *
 * <ul>
 *   <li><b>A block</b> has no hands, so nothing is drawn where the arm was.</li>
 *   <li><b>A mob</b> shows whatever it has that reads as a hand, from its model, by vanilla's own
 *       part names, best first ({@link #RIGHT}): an arm (zombie, golem, allay, frog, warden, snow
 *       golem's stick), a front leg or paw (wolf, cat, horse, spider, axolotl, turtle's flipper), a
 *       fin (dolphin, fish), a bee's front legs, a wing (chicken, parrot, bat, phantom), a villager's,
 *       trader's or witch's folded arms, a leg (strider), a tentacle (squid, ghast), a blaze's rod. Failing
 *       every name, the foremost leg on that side of an animal's body, by shape. A mob with none of
 *       these (a slime, a shulker, a silverfish, an armour stand without its arms) shows nothing.</li>
 *   <li><b>A player</b>, or yourself, is a player's arm, as vanilla draws it.</li>
 * </ul>
 *
 * <h2>Drawn as a hand</h2>
 * <p>Always vanilla's limb, from vanilla's model, even where a resource pack has remodelled the mob
 * ({@link #vanillaOf}). It is drawn with the mob's own texture where the player's arm hangs:
 * <ul>
 *   <li><b>Pointed along the arm.</b> A spider's leg, a turtle's flipper, a snow golem's stick and a
 *       dolphin's fin are built lying sideways and only angled down by their animations, so at rest
 *       they lay crooked across the view. Whichever way a limb reaches furthest from where it joins
 *       the body, it is turned so that reaches down the arm to the fist ({@link #turnAlongArm}).</li>
 *   <li><b>Its far end at the fist</b>, so a long arm reaches back out of view rather than off into
 *       the screen. A short one starts at the forearm instead, so it is not stranded out at the
 *       fist — which is where a frog's stubby arm was.</li>
 *   <li><b>Never tiny.</b> A fish's fin or an allay's arm is a pixel or two, and is drawn up to six
 *       sixteenths, at most two and a half times its size.</li>
 * </ul>
 *
 * <h2>In the mob's own look</h2>
 * <p>The form is drawn once, unseen, through its own renderer ({@link #dryRun}), and every layer its
 * model went into is noted ({@code ModelDrawnMixin}): its texture as its renderer picks it, the
 * clothing a villager's biome and profession put over it, a golem's cracks, a fish's tint. The hand
 * is drawn in each of them. So whatever a variant changes is on the hand too, a modded variant
 * included: VanillaBackport's wolf, pig and cow variants change the texture and swap in a model of
 * their own only while their renderer draws that mob, which the unseen draw is.</p>
 *
 * <p>Layers that are a second model laid over the first (a sheep's wool, a tropical fish's pattern,
 * a drowned's or stray's outer layer) are found the same way, and that model's own copy of the limb
 * (the one built at the same place, the same size or a little bigger) is drawn over the limb, posed
 * as the limb is. Armour is left off: a player's arm never shows it either.</p>
 *
 * <p>Folded arms are the exception ({@link #drawFolded}): one piece across the chest, for both hands,
 * which hung off to one side as an arm looked like nothing at all. They are drawn once, in the middle
 * of the view, folded in front of you. An illager's own arms are proper arms and drawn as arms.</p>
 *
 * <p>During a transformation both ends are drawn and cut along the rims
 * ({@code MorphTransitionRenderer.drawFirstPersonArm}), so the arm dissolves into the paw, or into
 * nothing at all, the way the body does.</p>
 */
public final class FirstPersonFormHand {

    /** Vanilla's names for what reads as a hand, best first. */
    private static final String[] RIGHT = {"right_arm", "right_front_leg", "right_fin", "right_front_fin",
            "front_legs", "right_wing_base", "right_wing", "arms", "right_leg", "tentacle0", "part0"};
    private static final String[] LEFT = {"left_arm", "left_front_leg", "left_fin", "left_front_fin",
            "front_legs", "left_wing_base", "left_wing", "arms", "left_leg", "tentacle2", "part2"};

    /** Vanilla's name for one piece holding both arms folded: a villager's, a trader's, a witch's. */
    private static final String[] FOLDED = {"arms"};

    /**
     * Where folded arms sit, in the view, before the arm's own pose: their middle this far down and
     * this far ahead, leaned back this many degrees to be seen from above, at this size.
     */
    private static final float FOLDED_DOWN = -0.5F;
    private static final float FOLDED_AHEAD = -0.8F;
    private static final float FOLDED_LEAN = 55.0F;
    private static final float FOLDED_SIZE = 0.65F;

    /** A pass drawn in whatever light the hand is in, rather than a light of its own (eyes, glow). */
    private static final int OWN_LIGHT = -1;

    /** How long, in ticks, a form's unseen draw is trusted before it is drawn again. */
    private static final int DRY_RUN_EVERY = 20;

    /** The last unseen draw of each form's body. Weak, so a body nobody wears any more goes. */
    private static final Map<Entity, Dry> DRY_RUNS = new WeakHashMap<>();

    /** While a form is drawn unseen: every model drawn, and the layers it went into. Null otherwise. */
    @Nullable
    private static Map<Model, Map<RenderLayer, Pass>> recording;
    private static int recordingLight;

    /**
     * The view as it stood before vanilla posed the arm on the screen's side ({@link #armPoseStarted}),
     * and how far into equipping and swinging that arm is; null outside an arm's draw.
     */
    @Nullable
    private static Matrix4f armBase;
    private static final Matrix3f ARM_BASE_NORMAL = new Matrix3f();
    private static float equipProgress;
    private static float swingProgress;

    /** The player's arm box about its pivot, in sixteenths: its middle across, and its far end. */
    private static final float ARM_MIDDLE = 6.0F;
    private static final float FIST = 12.0F;

    /** Shorter than this, a limb starts where the forearm comes into view rather than reaching the fist. */
    private static final float SHORT = 8.0F;
    private static final float FOREARM = 4.0F;

    /** The smallest a hand is drawn, along or across, and the most it is enlarged to get there. */
    private static final float SMALLEST = 6.0F;
    private static final float MOST_ENLARGED = 2.5F;

    private FirstPersonFormHand() {}

    /** Whether this form's first-person hand is its own rather than a player's arm. */
    public static boolean replacesArm(@Nullable MorphState form) {
        return form != null && (form.kind() == MorphState.Kind.BLOCK || form.kind() == MorphState.Kind.ENTITY);
    }

    /**
     * Draws the wearer's own form's hand instead of their arm, outside a transformation. Returns
     * whether it did, so the caller leaves vanilla's arm undrawn.
     */
    public static boolean drawInstead(MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                      AbstractClientPlayerEntity player, boolean rightArm) {
        // A transformation's own pass of a player's arm goes through vanilla's draw on purpose.
        if (MorphRenderScopes.isDrawingBand() || !(player instanceof MorphHolder holder)) return false;
        MorphState form = holder.cataclysm$getMorph();
        if (!replacesArm(form)) return false;
        draw(form, matrices, consumers, light, player, rightArm);
        return true;
    }

    /**
     * Vanilla is about to pose the arm on its side of the screen, from the view as {@code matrices}
     * has it now. Kept, so folded arms can be drawn in the middle of the view instead.
     */
    public static void armPoseStarted(MatrixStack matrices, float equip, float swing) {
        MatrixStack.Entry entry = matrices.peek();
        armBase = new Matrix4f(entry.getPositionMatrix());
        ARM_BASE_NORMAL.set(entry.getNormalMatrix());
        equipProgress = equip;
        swingProgress = swing;
    }

    /** The arm's draw is over. */
    public static void armPoseEnded() {
        armBase = null;
    }

    /** One layer a model was drawn in: its light ({@link #OWN_LIGHT} for the hand's own) and tint. */
    private record Pass(RenderLayer layer, int light, float red, float green, float blue, float alpha) {

        static Pass of(RenderLayer layer) {
            return new Pass(layer, OWN_LIGHT, 1.0F, 1.0F, 1.0F, 1.0F);
        }

        void render(ModelPart part, MatrixStack matrices, VertexConsumerProvider consumers, int handLight) {
            part.render(matrices, consumers.getBuffer(layer), light == OWN_LIGHT ? handLight : light,
                    OverlayTexture.DEFAULT_UV, red, green, blue, alpha);
        }
    }

    /** A model drawn over the form's own, and the layers it was drawn in. */
    private record Drawn(Model model, List<Pass> passes) {}

    /** The over-model's own copy of the limb, and the layers to draw it in. */
    private record Layered(ModelPart part, List<Pass> passes) {}

    /**
     * What the unseen draw of a form found: the model its renderer drew it with, the layers that
     * model went into, and every other model drawn over it.
     */
    private record Dry(LivingEntityRenderer<?, ?> renderer, EntityModel<LivingEntity> model, List<Pass> passes,
                       List<Drawn> others, long at) {}

    /** Called as any entity model starts drawing ({@code ModelDrawnMixin}); notes it during a dry run. */
    public static void modelDrawn(Model model, VertexConsumer vertices, int light,
                                  float red, float green, float blue, float alpha) {
        Map<Model, Map<RenderLayer, Pass>> drawn = recording;
        if (drawn == null || !(vertices instanceof DryConsumer dry)) return;
        // Put rather than kept: a tinted model is reached again, tint applied, through the base it
        // extends, and that second word on the same layer is the one to draw with.
        drawn.computeIfAbsent(model, unused -> new LinkedHashMap<>()).put(dry.layer,
                new Pass(dry.layer, light == recordingLight ? OWN_LIGHT : light, red, green, blue, alpha));
    }

    /**
     * Draws the form's body once through its own renderer into nothing, noting every model drawn and
     * the layers it went into; then reads which model the renderer drew it with. Kept for a second,
     * since what the body looks like does not change from frame to frame, and a renderer that swaps
     * its model per mob (VanillaBackport's variants, a tropical fish's two shapes) has swapped it
     * back for somebody else by the next one.
     */
    private static Dry dryRun(EntityRenderer<Entity> renderer, LivingEntityRenderer<?, ?> livingRenderer,
                              LivingEntity living, int light) {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = client.world == null ? 0L : client.world.getTime();
        Dry kept = DRY_RUNS.get(living);
        if (kept != null && kept.renderer() == livingRenderer && now >= kept.at() && now - kept.at() < DRY_RUN_EVERY) {
            return kept;
        }

        Map<Model, Map<RenderLayer, Pass>> drawn = new IdentityHashMap<>();
        recording = drawn;
        recordingLight = light;
        try {
            renderer.render(living, living.getYaw(), client.getTickDelta(), new MatrixStack(), new DryProvider(), light);
        } catch (RuntimeException failed) {
            // A renderer that would rather not be drawn this way; its texture alone is drawn instead.
        } finally {
            recording = null;
        }

        @SuppressWarnings("unchecked")
        EntityModel<LivingEntity> model = (EntityModel<LivingEntity>) livingRenderer.getModel();
        Map<RenderLayer, Pass> own = drawn.remove(model);
        List<Drawn> others = new ArrayList<>();
        drawn.forEach((other, layers) -> {
            List<Pass> passes = layers.values().stream().filter(pass -> !isArmour(pass.layer())).toList();
            if (!passes.isEmpty()) others.add(new Drawn(other, passes));
        });
        Dry dry = new Dry(livingRenderer, model, own == null ? List.of() : List.copyOf(own.values()),
                List.copyOf(others), now);
        DRY_RUNS.put(living, dry);
        return dry;
    }

    /** Armour, horse armour, a wolf's armour, their trims: none of it is drawn on the hand. */
    private static boolean isArmour(RenderLayer layer) {
        return layer.toString().contains("armor");
    }

    /** Hands every layer a consumer that keeps nothing but which layer it is. */
    private static final class DryProvider implements VertexConsumerProvider {
        private final Map<RenderLayer, DryConsumer> consumers = new IdentityHashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderLayer layer) {
            return consumers.computeIfAbsent(layer, DryConsumer::new);
        }
    }

    private static final class DryConsumer implements VertexConsumer {
        private final RenderLayer layer;

        DryConsumer(RenderLayer layer) {
            this.layer = layer;
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float u, float v, int overlay, int light, float normalX, float normalY, float normalZ) {
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int red, int green, int blue, int alpha) { return this; }
        @Override public VertexConsumer texture(float u, float v) { return this; }
        @Override public VertexConsumer overlay(int u, int v) { return this; }
        @Override public VertexConsumer light(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void next() { }
        @Override public void fixedColor(int red, int green, int blue, int alpha) { }
        @Override public void unfixColor() { }
    }

    /** Draws {@code form}'s hand where the player's arm on that side hangs, or nothing for a block. */
    public static void draw(MorphState form, MatrixStack matrices, VertexConsumerProvider consumers, int light,
                            AbstractClientPlayerEntity player, boolean rightArm) {
        if (form.kind() != MorphState.Kind.ENTITY) return;

        Entity proxy = ClientMorphs.proxyFor(player, form);
        if (!(proxy instanceof LivingEntity living)) return;
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity> renderer = (EntityRenderer<Entity>) (EntityRenderer<?>)
                MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(proxy);
        if (!(renderer instanceof LivingEntityRenderer<?, ?> livingRenderer)) return;

        Dry dry = dryRun(renderer, livingRenderer, living, light);
        EntityModel<LivingEntity> model = dry.model();
        List<Pass> passes = dry.passes();
        try {
            // Standing still, so the limb is found at rest rather than mid-stride.
            model.setAngles(living, 0.0F, 0.0F, living.age, 0.0F, 0.0F);
            if (passes.isEmpty()) passes = List.of(Pass.of(RenderLayer.getEntityCutoutNoCull(renderer.getTexture(proxy))));
        } catch (RuntimeException failed) {
            return;
        }

        ModelPart limb = limbOf(model, rightArm);
        if (limb == null) return;
        // Its own folded arms hide an illager's; anything else hiding its arms has none to show (an
        // armour stand without them).
        if (!limb.visible && !(model instanceof IllagerEntityModel<?>)) return;
        limb = vanillaOf(limb, rightArm);
        if (limb == null) return;
        List<Layered> overlays = overlaysOf(limb, dry.others());
        if (isFolded(model, limb) && drawFolded(limb, passes, overlays, matrices, consumers, light)) return;
        drawLimb(limb, passes, overlays, matrices, consumers, light, rightArm);
    }

    /** The limb in each of its layers, then each over-model's copy of it posed and sized the same. */
    private static void renderLayered(ModelPart limb, List<Pass> passes, List<Layered> overlays,
                                      MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        for (Pass pass : passes) pass.render(limb, matrices, consumers, light);
        for (Layered overlay : overlays) {
            ModelPart part = overlay.part();
            ModelTransform kept = part.getTransform();
            boolean wasVisible = part.visible;
            float keptX = part.xScale, keptY = part.yScale, keptZ = part.zScale;
            try {
                part.visible = true;
                part.setTransform(limb.getTransform());
                part.xScale = limb.xScale;
                part.yScale = limb.yScale;
                part.zScale = limb.zScale;
                for (Pass pass : overlay.passes()) pass.render(part, matrices, consumers, light);
            } finally {
                part.setTransform(kept);
                part.visible = wasVisible;
                part.xScale = keptX;
                part.yScale = keptY;
                part.zScale = keptZ;
            }
        }
    }

    /**
     * Each over-model's own copy of {@code limb}: the part it built at the same place and turn, with
     * boxes the limb's own, or the same grown by up to a pixel each way (a wool coat, an outer layer).
     * Searched among vanilla's parts, as the limb is.
     */
    private static List<Layered> overlaysOf(ModelPart limb, List<Drawn> others) {
        if (others.isEmpty()) return List.of();
        float[] box = ownBoxOf(limb);
        if (box == null) return List.of();
        ModelTransform at = limb.getDefaultTransform();
        List<Layered> overlays = new ArrayList<>();
        for (Drawn other : others) {
            ModelPart match = null;
            for (ModelPart top : topPartsOf(other.model())) {
                ModelPart root = isRemodelled(top) ? vanillaRootOf(top) : top;
                if (root != null) match = copyIn(root, limb, at, box, 0);
                if (match != null) break;
            }
            if (match != null) overlays.add(new Layered(match, other.passes()));
        }
        return overlays;
    }

    @Nullable
    private static ModelPart copyIn(ModelPart part, ModelPart limb, ModelTransform at, float[] box, int depth) {
        if (part != limb && sameShape(part, at, box)) return part;
        if (depth >= 8) return null;
        for (ModelPart child : part.children.values()) {
            ModelPart found = copyIn(child, limb, at, box, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean sameShape(ModelPart part, ModelTransform at, float[] box) {
        ModelTransform its = part.getDefaultTransform();
        if (Math.abs(its.pivotX - at.pivotX) > 0.01F || Math.abs(its.pivotY - at.pivotY) > 0.01F
                || Math.abs(its.pivotZ - at.pivotZ) > 0.01F || Math.abs(its.pitch - at.pitch) > 0.01F
                || Math.abs(its.yaw - at.yaw) > 0.01F || Math.abs(its.roll - at.roll) > 0.01F) {
            return false;
        }
        float[] own = ownBoxOf(part);
        if (own == null) return false;
        for (int axis = 0; axis < 3; axis++) {
            float under = box[axis * 2] - own[axis * 2];
            float over = own[axis * 2 + 1] - box[axis * 2 + 1];
            if (under < -0.01F || over < -0.01F || under > 1.01F || over > 1.01F) return false;
        }
        return true;
    }

    /** A part's own boxes as built, {minX, maxX, minY, maxY, minZ, maxZ}, or null if it has none. */
    @Nullable
    private static float[] ownBoxOf(ModelPart part) {
        float[] box = null;
        for (ModelPart.Cuboid cuboid : part.cuboids) {
            box = include(box, cuboid.minX, cuboid.minY, cuboid.minZ);
            box = include(box, cuboid.maxX, cuboid.maxY, cuboid.maxZ);
        }
        return box;
    }

    /**
     * Folded arms, drawn once in the middle of the view rather than as a hand on one side: below the
     * middle, leaned back to be seen from above, so they read as arms folded in front of you. They
     * rise into view as an arm does on equipping, and jab forward on a swing.
     *
     * <p>Drawn from the view as it was before vanilla posed the arm, so where they sit does not depend
     * on which hand is the main one. A transformation still cuts them along its rims, measured in the
     * arm's space as ever; they sit within the arm's own length there, so the change sweeps across
     * them in the same time it takes the arm. Returns false, to be drawn as a hand after all, if the
     * view before the arm's pose was never seen.</p>
     */
    private static boolean drawFolded(ModelPart arms, List<Pass> passes, List<Layered> overlays,
                                      MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        Matrix4f base = armBase;
        if (base == null) return false;
        ModelTransform kept = arms.getTransform();
        boolean wasVisible = arms.visible;
        float keptX = arms.xScale, keptY = arms.yScale, keptZ = arms.zScale;
        matrices.push();
        try {
            arms.visible = true;
            scale(arms, 1.0F);
            // Their own lean kept, the arms reaching forward from the shoulders, about their middle.
            arms.setTransform(ModelTransform.of(0.0F, 0.0F, 0.0F, kept.pitch, kept.yaw, kept.roll));
            float[] bounds = boundsOf(arms, true, false);
            if (bounds == null) return true;
            arms.setTransform(ModelTransform.of(-(bounds[0] + bounds[1]) * 0.5F, -(bounds[2] + bounds[3]) * 0.5F,
                    -(bounds[4] + bounds[5]) * 0.5F, kept.pitch, kept.yaw, kept.roll));

            MatrixStack.Entry entry = matrices.peek();
            entry.getPositionMatrix().set(base);
            entry.getNormalMatrix().set(ARM_BASE_NORMAL);
            float swing = swingProgress;
            float bob = 0.15F * MathHelper.sin(MathHelper.sqrt(swing) * MathHelper.TAU);
            float jab = -0.25F * MathHelper.sin(swing * MathHelper.PI);
            matrices.translate(0.0F, FOLDED_DOWN + bob - equipProgress * 0.6F, FOLDED_AHEAD + jab);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(FOLDED_LEAN));
            // A model's right is its negative x and its down is positive y; the view's are the other way.
            matrices.scale(-FOLDED_SIZE, -FOLDED_SIZE, FOLDED_SIZE);
            renderLayered(arms, passes, overlays, matrices, consumers, light);
        } catch (RuntimeException failed) {
            // A model another mod draws its own way, which would rather not be drawn a part at a time.
        } finally {
            matrices.pop();
            arms.setTransform(kept);
            arms.visible = wasVisible;
            arms.xScale = keptX;
            arms.yScale = keptY;
            arms.zScale = keptZ;
        }
        return true;
    }

    /** Whether {@code limb}, vanilla's, is the model's folded arms rather than an arm of its own. */
    private static boolean isFolded(EntityModel<?> model, ModelPart limb) {
        for (ModelPart top : topPartsOf(model)) {
            ModelPart root = isRemodelled(top) ? vanillaRootOf(top) : top;
            if (root != null && named(List.of(root), FOLDED) == limb) return true;
        }
        return false;
    }

    /** One limb drawn as a hand: turned along the arm, never tiny, lined up where the arm hangs. */
    private static void drawLimb(ModelPart limb, List<Pass> passes, List<Layered> overlays, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light, boolean rightArm) {
        ModelTransform kept = limb.getTransform();
        boolean wasVisible = limb.visible;
        float keptX = limb.xScale, keptY = limb.yScale, keptZ = limb.zScale;
        try {
            limb.visible = true;
            scale(limb, 1.0F);
            limb.setTransform(ModelTransform.NONE);
            // Which way it reaches, judged without the flat pieces hung off it: a frog's webbed hand is
            // wider than its arm is long, and counted, it turned the arm on its side.
            float[] raw = boundsOf(limb, true, true);
            if (raw == null) return;

            float[] turn = turnAlongArm(raw);
            limb.setTransform(ModelTransform.of(0.0F, 0.0F, 0.0F, turn[0], 0.0F, turn[1]));
            float[] whole = boundsOf(limb, true, false);
            float length = whole[3] - whole[2];
            float across = Math.max(whole[1] - whole[0], whole[5] - whole[4]);
            scale(limb, MathHelper.clamp(SMALLEST / Math.max(Math.max(length, across), 0.01F), 1.0F, MOST_ENLARGED));

            whole = boundsOf(limb, true, false);
            // Centred on its own boxes where it has some, so a flat webbed hand or a fin hung off the
            // end does not pull the arm off the middle.
            float[] own = boundsOf(limb, false, false);
            if (own == null) own = whole;
            length = whole[3] - whole[2];
            float down = length >= SHORT ? FIST - whole[3] : FOREARM - whole[2];
            float middle = rightArm ? -ARM_MIDDLE : ARM_MIDDLE;
            limb.setTransform(ModelTransform.of(middle - (own[0] + own[1]) * 0.5F, down, -(own[4] + own[5]) * 0.5F,
                    turn[0], 0.0F, turn[1]));

            // The arm is seen almost end-on, from the shoulder, so its front and back are edge-on to
            // the view. A limb flat that way (a bee's legs, an axolotl's, a fish's fin) is turned a
            // quarter about its length to show its face instead of its edge.
            boolean edgeOn = whole[5] - whole[4] < (whole[1] - whole[0]) * 0.6F;
            matrices.push();
            if (edgeOn) {
                matrices.translate(middle / 16.0F, 0.0F, 0.0F);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation(MathHelper.HALF_PI));
                matrices.translate(-middle / 16.0F, 0.0F, 0.0F);
            }
            try {
                renderLayered(limb, passes, overlays, matrices, consumers, light);
            } finally {
                matrices.pop();
            }
        } catch (RuntimeException failed) {
            // A model another mod draws its own way, which would rather not be drawn a limb at a time.
        } finally {
            limb.setTransform(kept);
            limb.visible = wasVisible;
            limb.xScale = keptX;
            limb.yScale = keptY;
            limb.zScale = keptZ;
        }
    }

    private static void scale(ModelPart part, float scale) {
        part.xScale = scale;
        part.yScale = scale;
        part.zScale = scale;
    }

    /**
     * The turn, as {pitch, roll}, that points a limb along the arm: whichever way it reaches furthest
     * from where it joins the body becomes down the arm, towards the fist. One already reaching
     * mostly downward is left as it is, so a wing hangs as a wing rather than being stood on end.
     */
    private static float[] turnAlongArm(float[] bounds) {
        float x = Math.abs(bounds[1]) >= Math.abs(bounds[0]) ? bounds[1] : bounds[0];
        float y = Math.abs(bounds[3]) >= Math.abs(bounds[2]) ? bounds[3] : bounds[2];
        float z = Math.abs(bounds[5]) >= Math.abs(bounds[4]) ? bounds[5] : bounds[4];
        float most = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
        float quarter = MathHelper.HALF_PI;

        // A model's down is +y. Turning about z by a quarter takes +x down, about x by minus a quarter
        // takes +z down — what ModelPart#rotate does with roll and pitch.
        if (Math.abs(y) >= most * 0.66F) return new float[] {0.0F, y >= 0.0F ? 0.0F : MathHelper.PI};
        if (Math.abs(x) >= Math.abs(z)) return new float[] {0.0F, x >= 0.0F ? quarter : -quarter};
        return new float[] {z >= 0.0F ? -quarter : quarter, 0.0F};
    }

    // -------------------------------------------------------------------------
    // Finding the limb
    // -------------------------------------------------------------------------

    /** The model's part that reads as a hand on that side, or null if it has nothing that does. */
    @Nullable
    private static ModelPart limbOf(EntityModel<?> model, boolean right) {
        if (model instanceof BipedEntityModel<?> biped) return right ? biped.rightArm : biped.leftArm;

        String[] names = right ? RIGHT : LEFT;
        List<ModelPart> top = topPartsOf(model);
        ModelPart named = named(top, names);
        if (named != null) return named;

        // A model's own top-level parts carry no names; a remodelled one's vanilla model does.
        for (ModelPart part : top) {
            if (!isRemodelled(part)) continue;
            ModelPart vanilla = vanillaRootOf(part);
            if (vanilla == null) continue;
            ModelPart found = named(List.of(vanilla), names);
            if (found != null) return found;
            return foremostLeg(vanilla.children.values(), right);
        }

        // Compared as vanilla's parts, so a remodelled leg is judged by vanilla's shape.
        List<ModelPart> parts = new ArrayList<>();
        for (ModelPart part : top) {
            ModelPart twin = twinOf(part);
            if (twin != null) parts.add(twin);
        }
        return foremostLeg(parts, right);
    }

    /**
     * The parts at the top of a model: a single-part model's root's children; an animal's head and
     * body parts; for anything else, every part it keeps in a field.
     */
    private static List<ModelPart> topPartsOf(Model model) {
        List<ModelPart> parts = new ArrayList<>();
        if (model instanceof SinglePartEntityModel<?> single) {
            parts.add(single.getPart());
            return parts;
        }
        if (model instanceof AnimalModel<?> animal) {
            animal.getHeadParts().forEach(parts::add);
            animal.getBodyParts().forEach(parts::add);
            return parts;
        }
        for (Class<?> type = model.getClass(); type != null && type != EntityModel.class && type != Model.class;
             type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != ModelPart.class) continue;
                try {
                    field.setAccessible(true);
                    if (field.get(model) instanceof ModelPart part && !parts.contains(part)) parts.add(part);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Not one it will let us read.
                }
            }
        }
        return parts;
    }

    /** The first of {@code names}, in the order given, anywhere under {@code roots}. */
    @Nullable
    private static ModelPart named(List<ModelPart> roots, String[] names) {
        for (String name : names) {
            Deque<ModelPart> open = new ArrayDeque<>(roots);
            while (!open.isEmpty()) {
                Map<String, ModelPart> children = open.poll().children;
                ModelPart found = children.get(name);
                if (found != null) return found;
                open.addAll(children.values());
            }
        }
        return null;
    }

    /**
     * An animal's front leg on that side, read off its parts by shape: something hanging below the
     * body, taller than it is wide, on that side of the middle (a model's right is its negative x),
     * and furthest forward (negative z) of those.
     */
    @Nullable
    private static ModelPart foremostLeg(Iterable<ModelPart> parts, boolean right) {
        ModelPart best = null;
        float bestZ = Float.MAX_VALUE;
        for (ModelPart part : parts) {
            ModelTransform kept = part.getTransform();
            float[] bounds;
            try {
                part.setTransform(ModelTransform.NONE);
                bounds = boundsOf(part, true, false);
            } finally {
                part.setTransform(kept);
            }
            if (bounds == null) continue;
            float height = bounds[3] - bounds[2];
            float width = Math.max(bounds[1] - bounds[0], bounds[5] - bounds[4]);
            if (part.pivotY < 10.0F || height < 3.0F || height < width) continue;
            if (right ? part.pivotX >= 0.0F : part.pivotX <= 0.0F) continue;
            if (part.pivotZ < bestZ) {
                bestZ = part.pivotZ;
                best = part;
            }
        }
        return best;
    }

    // -------------------------------------------------------------------------
    // Vanilla's model, under a remodelled one
    // -------------------------------------------------------------------------

    /**
     * The vanilla model's own part for {@code limb}, where another mod has remodelled it; the limb
     * itself otherwise. Null if the vanilla one cannot be found.
     *
     * <p>Entity Model Features, carrying Fresh Animations, swaps a mob's model parts for its own —
     * custom boxes hung under emptied vanilla parts, placed by its own transforms and posed by its
     * animations — and a limb taken from that came out at odd sizes, turned, and floating far off in
     * the view. It keeps the untouched vanilla model it started from
     * ({@code EMFModelPartRoot.vanillaRoot}), with vanilla's part names, so the same limb is looked
     * up there by name. Read by reflection, so nothing here needs the mod.</p>
     */
    @Nullable
    private static ModelPart vanillaOf(ModelPart limb, boolean right) {
        if (!isRemodelled(limb)) return limb;
        ModelPart vanilla = vanillaRootOf(limb);
        if (vanilla == null) return null;
        ModelPart found = twinIn(vanilla, limb);
        if (found == null) found = named(List.of(vanilla), right ? RIGHT : LEFT);
        if (found == null) {
            found = foremostLeg(vanilla.children.values(), right);
        }
        return found;
    }

    /** Vanilla's part of the same name as a remodelled one, or the part itself if it is vanilla's. */
    @Nullable
    private static ModelPart twinOf(ModelPart part) {
        if (!isRemodelled(part)) return part;
        ModelPart vanilla = vanillaRootOf(part);
        return vanilla == null ? null : twinIn(vanilla, part);
    }

    private static boolean isRemodelled(ModelPart part) {
        return part.getClass().getName().startsWith("traben.entity_model_features.");
    }

    /** The untouched vanilla model a remodelled part's model was built from, or null. */
    @Nullable
    private static ModelPart vanillaRootOf(ModelPart part) {
        try {
            Object root = part.getClass().getMethod("getRoot").invoke(part);
            return root.getClass().getField("vanillaRoot").get(root) instanceof ModelPart vanilla ? vanilla : null;
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return null;
        }
    }

    /** The part under {@code vanilla} named as the remodelled {@code part} is, or null. */
    @Nullable
    private static ModelPart twinIn(ModelPart vanilla, ModelPart part) {
        try {
            for (Class<?> type = part.getClass(); type != null; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!field.getName().equals("name") || field.getType() != String.class) continue;
                    field.setAccessible(true);
                    String name = (String) field.get(part);
                    return name == null ? null : named(List.of(vanilla), new String[] {name});
                }
            }
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return null;
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Measuring
    // -------------------------------------------------------------------------

    /**
     * Everything a part draws, as {minX, maxX, minY, maxY, minZ, maxZ} in sixteenths about where it
     * joins the body, placed as it would be drawn with its transform as it is now; null if it draws
     * nothing. Walked the way it is drawn — each part's own {@code rotate}, so its offset, turn and
     * scale, down the tree — leaving out hidden parts, as drawing does.
     *
     * @param children whether its children count, or only its own boxes
     * @param solidChildren whether only children's boxes with some thickness every way count, leaving
     *                      out flat ones such as a webbed hand or a fin
     */
    @Nullable
    private static float[] boundsOf(ModelPart part, boolean children, boolean solidChildren) {
        float[][] bounds = {null};
        walk(part, new MatrixStack(), bounds, children ? 8 : 0, solidChildren, true);
        return bounds[0];
    }

    private static void walk(ModelPart part, MatrixStack matrices, float[][] bounds, int depthLeft,
                             boolean solidChildren, boolean top) {
        matrices.push();
        part.rotate(matrices);
        Matrix4f position = matrices.peek().getPositionMatrix();
        if (!part.hidden) {
            for (ModelPart.Cuboid cuboid : part.cuboids) {
                boolean flat = cuboid.maxX - cuboid.minX <= 0.0F || cuboid.maxY - cuboid.minY <= 0.0F
                        || cuboid.maxZ - cuboid.minZ <= 0.0F;
                if (solidChildren && !top && flat) continue;
                for (int corner = 0; corner < 8; corner++) {
                    Vector4f point = position.transform(new Vector4f(
                            ((corner & 1) == 0 ? cuboid.minX : cuboid.maxX) / 16.0F,
                            ((corner & 2) == 0 ? cuboid.minY : cuboid.maxY) / 16.0F,
                            ((corner & 4) == 0 ? cuboid.minZ : cuboid.maxZ) / 16.0F, 1.0F));
                    bounds[0] = include(bounds[0], point.x * 16.0F, point.y * 16.0F, point.z * 16.0F);
                }
            }
        }
        if (depthLeft > 0) {
            for (ModelPart child : part.children.values()) {
                if (child.visible) walk(child, matrices, bounds, depthLeft - 1, solidChildren, false);
            }
        }
        matrices.pop();
    }

    private static float[] include(@Nullable float[] bounds, float x, float y, float z) {
        if (bounds == null) return new float[] {x, x, y, y, z, z};
        bounds[0] = Math.min(bounds[0], x);
        bounds[1] = Math.max(bounds[1], x);
        bounds[2] = Math.min(bounds[2], y);
        bounds[3] = Math.max(bounds[3], y);
        bounds[4] = Math.min(bounds[4], z);
        bounds[5] = Math.max(bounds[5], z);
        return bounds;
    }
}
