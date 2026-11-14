package parzival.cataclysm.character.build.power.morphing.client.render;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.character.build.power.morphing.MorphLoadout;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.EquipmentSlot;
import parzival.cataclysm.compat.EtfRenderContextCompat;
import parzival.cataclysm.compat.IrisCompat;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.client.ClientMorphs;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;

/**
 * Draws the transformation band — the light that travels over a body as it changes form.
 *
 * <h2>The band is the body, drawn again</h2>
 * <p>The first version was a cylinder around the player and it was wrong in every way that
 * mattered: it floated off the body instead of hugging it, it was round where the game is square,
 * and being its own geometry it could only ever be a ring rather than a line following a shape. It
 * looked like a prop standing near somebody, which is precisely what it was.</p>
 *
 * <p>The form's <b>own model</b> is now rendered a second time into an additive layer, through
 * {@link BandVertexConsumer}, which keeps every vertex position and replaces every colour. So the
 * glow is exactly the silhouette of whatever is being worn, and a horizontal slice of it lights up
 * — a line travelling over the body rather than a hoop travelling past it.</p>
 *
 * <p>Going back through {@code EntityRenderDispatcher.render} is what makes this work for every
 * kind of morph without knowing anything about models: the morph mixin substitutes the form on the
 * way through exactly as it does for the real pass, so a mob form bands as its mob, a player form
 * as that player, and a block form as its block. {@code MorphRenderScopes} stops the second pass
 * starting a third.</p>
 *
 * <h2>Why our own geometry was abandoned rather than the texture route resumed</h2>
 * <p>Dissolving the form's own <em>texture</em> was the original plan and remains rejected: ETF
 * replaces mob textures at the {@code RenderLayer} factory rather than at {@code getTexture}, so a
 * dissolve built there fades artwork that is not on screen. Re-rendering the model sidesteps that
 * entirely — it never touches a texture identifier, and the flat white square the layer carries is
 * sampled at one texel regardless of what ETF did.</p>
 *
 * <p>Grayscale on purpose. Colour belongs to the character, exactly as it does for the picker's
 * {@code PickerTheme}, and arrives the same way when a second god carries the power.</p>
 */
public final class MorphTransitionRenderer {

    /** How far past the body the rims travel by the end, as a fraction of its height. */
    private static final float OVERSHOOT = 0.12F;

    private static final float PEAK_INTENSITY = 1.0F;

    /** Fraction of the transformation spent fading the rim in, and again fading it out. */
    /**
     * Colour enters the edge in one place — {@code rimColor} in the sway config, white by default, and
     * applied per vertex by {@link BandVertexConsumer} so the line keeps white edges.
     *
     * <p>Read per band rather than kept, because the config re-reads itself a couple of seconds after the
     * file changes, and the whole point of that is turning a value until it looks right with the game
     * open. The band is additive, so a colour multiplies the texture and can only take a channel away —
     * which is why white is the brightest the edge goes.</p>
     */

    /**
     * Where the band's vertices wait while the body is being drawn.
     *
     * <p>One instance, reused: rendering is single-threaded and no pass that uses it nests inside
     * another, so a fresh one per frame per player would be allocation for its own sake.</p>
     */
    private static final DeferredVertexBuffer BAND_BUFFER = new DeferredVertexBuffer();

    /**
     * The first-person arm, measured in the model's own space: it hangs from the shoulder at y=2 to
     * the fingertips at y=14 in model pixels, which is 0.125 to 0.875 once divided by sixteen.
     */
    private static final float ARM_LENGTH = 0.75F;

    private static final float ARM_MIDPOINT = 0.5F;

    /**
     * Pace of the arm's rims against the body's, once both are measured in their own lengths.
     *
     * <p>Proportional is the principled answer and it still read a shade slow, because only part of the
     * arm is on screen: the rims spend some of their travel past the edge of the frame, where the body's
     * spend theirs in plain sight. This is the one number to turn if it wants tuning again.</p>
     */
    private static final float ARM_RATE = 1.35F;



    private MorphTransitionRenderer() {
    }

    /**
     * Draws every running transformation. Registered on {@code WorldRenderEvents.AFTER_ENTITIES} so
     * the band lands over the bodies it belongs to rather than being buried under them.
     */
    /**
     * One rim's consumer.
     *
     * <p>The envelope rides on the vertex colour, which additive blending multiplies into the texture —
     * so the band fades in and out without the texture's own edge ever softening.</p>
     */
    private static VertexConsumer rimConsumer(VertexConsumer buffer, Matrix4f toEntitySpace,
                                              float[] rims, float window, float intensity,
                                              MorphSway sway, MorphSway.Rim[] shapes,
                                              @Nullable MorphRimProfile.Frame profile) {
        // The edge's colour is the change's own look's, carried by its sway.
        parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig.Style look = sway.style();

        return new BandVertexConsumer(buffer, toEntitySpace, rims, window, sway, shapes,
                intensity, sway.tint(), look.rimColorStrength, sway.edge(), profile);
    }

    /**
     * The whole transformation on the first-person arm — both forms clipped against the rims, with the
     * band on top — rather than only the band.
     *
     * <p>{@link #render} skips your own body in first person on purpose: the camera is inside the
     * model, culling is off, and an additive layer drawn from in there whites out the screen. So the
     * one viewpoint that never misses a transformation had no sign of it, and the arm simply became
     * somebody else's between two frames.</p>
     *
     * <p>Vanilla's own draw is <b>cancelled</b> when this takes over, because otherwise a whole
     * undissolved arm sits underneath the crossfade. Returns whether it did.</p>
     *
     * <h2>Sweeping along the arm rather than up the world</h2>
     * <p>The body's rims are measured in world height, which means nothing to an arm posed in front of
     * the camera. Inverting the matrix that pose was built with lands back in the model's own space,
     * where the arm runs shoulder to fingertip along Y whatever the hand is doing — so the rims sweep
     * along the limb, the only axis a viewer can read from in there. They keep time with the body's own
     * rims rather than running to a private clock.</p>
     */
    public static boolean drawFirstPersonArm(MatrixStack matrices, VertexConsumerProvider consumers,
                                             int light,
                                             net.minecraft.client.network.AbstractClientPlayerEntity player,
                                             boolean rightArm) {
        // Re-entry guard: every pass below draws the arm again through this very hook.
        if (MorphRenderScopes.isDrawingBand()) return false;

        if (!(player instanceof MorphHolder holder)) {
            reportFirstPerson("declined: not a morph holder");
            return false;
        }

        MorphTransition transition = holder.cataclysm$getTransition();
        if (!transition.isRunning()) {
            reportFirstPerson("declined: no transition running on " + player.getName().getString());
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.getEntityRenderDispatcher().getRenderer(player)
                instanceof net.minecraft.client.render.entity.PlayerEntityRenderer)) {
            // Nothing to draw with, so vanilla keeps the arm rather than the player losing it.
            reportFirstPerson("declined: no player renderer");
            return false;
        }

        reportFirstPerson("taking over the arm");

        long armStarted = Profiler.start();
        float tickDelta = client.getTickDelta();

        // The body's rims measured in the arm's own length, rather than as a fraction of the phase
        // they are in. Normalising against the phase was the first attempt and it ran visibly slow:
        // the body's rims leave its silhouette about halfway through, because they travel further than
        // the body is tall and the change is over before the phase is. An arm normalised to the phase
        // instead keeps sweeping for the whole of it. Scaling the distance keeps that overshoot, so
        // the arm's rim reaches the fingertips exactly when the body's reaches the top of its head.
        float waist = MorphTransition.waistOf(transition.from());
        float span = waist <= 0.0F
                ? ARM_LENGTH
                : transition.spanBlocks(tickDelta) * (ARM_LENGTH * 0.5F / waist) * ARM_RATE;

        float lower = ARM_MIDPOINT - span;
        float upper = ARM_MIDPOINT + span;

        // How long the arm's rim takes over one of its pixels, for how much the flare smooths: the same
        // measurement the body's light uses, taken along the arm's own length.
        float armSpan = waist <= 0.0F
                ? ARM_LENGTH
                : transition.spanBlocks(tickDelta + 1.0F) * (ARM_LENGTH * 0.5F / waist) * ARM_RATE;
        float armSpeed = (armSpan - span) * 20.0F;

        // Sized for an arm rather than a body. Amplitude is in blocks and an arm is a fraction of a
        // body's height, so the curl that reads as a gentle wave across a torso was nearly two and a
        // half times as strong here — which is what made the first-person edge look like a different
        // effect from the one everybody else was watching. The band's window was already scaled this
        // way; the shape was not.
        MorphSway sway = MorphSway.of(transition).scaled(ARM_LENGTH / MorphTransition.PLAYER_HEIGHT);
        MorphSway.Rim lowerShape = sway.lower(span, MorphSway.seedAt(transition));
        MorphSway.Rim upperShape = sway.upper(span, MorphSway.seedAt(transition));

        // Moved onto the arm's own long axis, and this is what made the first-person edge a
        // straight line while the body's was a curve.
        //
        // The shape is a function of the angle around the vertical axis, and "the axis" had been
        // taken as the origin of whatever space the pass was drawn in. For a body that is right: the
        // model straddles its own origin, so its surface sweeps the whole turn and the wave runs
        // around it. An arm does not. In arm space the limb hangs a third of a block off to one side,
        // so every point on it reads back roughly the same angle — and one angle is one offset, which
        // is a level cut. The waves were being computed correctly and evaluated in a place where they
        // could not vary.
        //
        // Taken from the model rather than guessed: the part's pivot is placed by ModelPart.rotate
        // inside this very space, so the pivot lands at pivot/16 whatever the outer transform did to
        // get here, and the cuboid supplies the rest. That also handles slim arms being a pixel
        // narrower than classic ones without knowing which is which.
        Matrix4f toArmSpace = new Matrix4f(matrices.peek().getPositionMatrix()).invert();
        float[] axis = armAxis(client, player, rightArm);
        if (axis != null) {
            toArmSpace = new Matrix4f().translation(-axis[0], 0.0F, -axis[1]).mul(toArmSpace);
        }

        // Built before the passes so the arriving one can carry it, exactly as the body does.
        BandProvider armBand = null;
        BandProvider armDepartingBand = null;
        float armIntensity = transition.rimEnvelope(tickDelta) * PEAK_INTENSITY * MorphSway.flicker(transition);

        if (armIntensity > 0.02F && sway.rim()) {
            // The sway was scaled to the arm above, thickness included, so the line keeps the weight
            // it has on the body rather than filling the screen at arm's length. That scaling is about
            // the arm being drawn a hand's width from the camera, which is a different question from
            // how big the form is — forms of every size share one thickness, see windowFor.
            float armWindow = BandVertexConsumer.windowFor(sway.thickness());

            BAND_BUFFER.reset();
            GearMotion armGear =
                    analysisFor(client.getEntityRenderDispatcher(), player, transition).gear();
            // The arm's band reports where it lit, into the arm's own profile, so the flare can stand on
            // it the way the body's light stands on the body's.
            MorphRimProfile.ARM_FRAME.begin(lower, upper);
            VertexConsumer armRims = rimConsumer(BAND_BUFFER, toArmSpace,
                    new float[] {lower, upper}, armWindow, armIntensity, sway,
                    new MorphSway.Rim[] {lowerShape, upperShape}, MorphRimProfile.ARM_FRAME);

            // Split the same way the body is: the glove being taken off is a different object from
            // the one being put on, and both deserve an edge.
            armBand = new BandProvider(armRims, NullConsumer.INSTANCE, armGear,
                    java.util.Set.of(), true);
            armDepartingBand = new BandProvider(armRims, NullConsumer.INSTANCE, armGear,
                    java.util.Set.of(), armGear.arms());
        }

        MorphRenderScopes.pushBand();
        try {
            // The arriving form owns the slab between the rims; the departing form owns everything
            // outside it, which is two draws because "outside a slab" is not a convex region and
            // Sutherland-Hodgman only cuts convex polygons. Exactly the body's own three passes.
            MorphRenderScopes.setFormOverride(transition.to());
            FormClipProvider arriving = new FormClipProvider(consumers, toArmSpace, sway,
                    new FormClipVertexConsumer.Plane[] {
                            new FormClipVertexConsumer.Plane(lower, true, lowerShape),
                            new FormClipVertexConsumer.Plane(upper, false, upperShape)});
            if (armBand != null) arriving.withBand(armBand);
            drawArm(client, matrices, arriving, light, player, rightArm);

            // Both halves of the departing form in one walk, exactly as the body does it.
            MorphRenderScopes.setFormOverride(transition.from());
            FormClipProvider departing = new FormClipProvider(consumers, toArmSpace, sway,
                    new FormClipVertexConsumer.Plane[] {
                            new FormClipVertexConsumer.Plane(lower, false, lowerShape)},
                    new FormClipVertexConsumer.Plane[] {
                            new FormClipVertexConsumer.Plane(upper, true, upperShape)});
            if (armDepartingBand != null) departing.withBand(armDepartingBand);
            drawArm(client, matrices, departing, light, player, rightArm);
            MorphRenderScopes.clearFormOverride();

            if (armBand != null && !BAND_BUFFER.isEmpty()) {
                BAND_BUFFER.flush(consumers.getBuffer(MorphTransitionRenderTypes.band()));
            }

            // A subtle flare on the arm's rims: a few short rays and a thin sheet, a hand's width from
            // the eye. Recording stopped first, whatever happens next.
            MorphRimProfile.ARM_FRAME.end();
            if (armBand != null) {
                MorphSeamLight.renderArm(consumers, toArmSpace, new ArmKey(player.getUuid(), rightArm),
                        transition, tickDelta, new float[] {lower, upper}, armIntensity,
                        MorphRimProfile.crossingSeconds(sway.texel(), armSpeed),
                        ARM_MIDPOINT - ARM_LENGTH * 0.5F, ARM_MIDPOINT + ARM_LENGTH * 0.5F);
            }

            // Which layers this pass actually clipped, once per distinct answer. Whether a glove on
            // the first-person hand dissolves comes down to whether its layer reached a clipper at
            // all, and that is not a thing to reason about twice when it can simply say so.
            arriving.reportClipped("first-person-arriving");
            departing.reportClipped("first-person-departing");

        } finally {
            MorphRimProfile.ARM_FRAME.end();
            MorphRenderScopes.clearFormOverride();
            MorphRenderScopes.popBand();
            Profiler.firstPerson(armStarted, 2);
            Profiler.report();
        }

        return true;
    }

    /** Whose arm a flare's easing belongs to. Each arm is measured in its own space. */
    private record ArmKey(java.util.UUID wearer, boolean right) {
    }

    /**
     * One pass of the arm.
     *
     * <p>The renderer is resolved per pass rather than once, because the dispatcher picks the slim rig
     * or the classic one from the player's model string — which {@code MorphRenderScopes} is answering
     * at that moment. That is what lets a wide arm dissolve into a slim one, instead of both passes
     * being drawn on whichever rig the wearer happens to own.</p>
     */
    /**
     * Says once, per distinct answer, what the first-person hook decided.
     *
     * <p>Present because the clip report below never printed a line while the arm was visibly
     * transitioning, and those two facts cannot both be true. A hook that declines and a hook that is
     * never called look identical from outside, and that is the difference worth one log line.</p>
     */
    private static final java.util.Set<String> FIRST_PERSON_REPORTED = new java.util.HashSet<>();

    private static void reportFirstPerson(String what) {
        if (FIRST_PERSON_REPORTED.add(what)) {
            Cataclysm.LOGGER.info("[MorphClip] first-person {}", what);
        }
    }

    /**
     * The centre of the arm's cuboid in arm space, as {@code {x, z}}, or null if it cannot be read.
     *
     * <p>Only the horizontal pair matters: the edge's height is measured along Y, which a sideways
     * shift leaves alone, and the angle it is a function of is measured in the XZ plane.</p>
     */
    @Nullable
    private static float[] armAxis(MinecraftClient client,
                                   net.minecraft.client.network.AbstractClientPlayerEntity player,
                                   boolean rightArm) {
        if (!(client.getEntityRenderDispatcher().getRenderer(player)
                instanceof net.minecraft.client.render.entity.PlayerEntityRenderer renderer)) {
            return null;
        }

        net.minecraft.client.render.entity.model.PlayerEntityModel<?> model = renderer.getModel();
        net.minecraft.client.model.ModelPart part = rightArm ? model.rightArm : model.leftArm;

        java.util.List<net.minecraft.client.model.ModelPart.Cuboid> cuboids =
                part.cuboids;

        float x = 0.0F;
        float z = 0.0F;

        for (net.minecraft.client.model.ModelPart.Cuboid cuboid : cuboids) {
            x += (cuboid.minX + cuboid.maxX) * 0.5F;
            z += (cuboid.minZ + cuboid.maxZ) * 0.5F;
        }

        if (!cuboids.isEmpty()) {
            x /= cuboids.size();
            z /= cuboids.size();
        }

        // Model units are sixteenths of a block, and the pivot is applied in this same space.
        return new float[] {(part.pivotX + x) / 16.0F, (part.pivotZ + z) / 16.0F};
    }

    private static void drawArm(MinecraftClient client, MatrixStack matrices,
                                VertexConsumerProvider provider, int light,
                                net.minecraft.client.network.AbstractClientPlayerEntity player,
                                boolean rightArm) {
        // A block's pass draws nothing and a mob's draws its own arm or paw, so the arm dissolves into
        // that rather than into another copy of itself.
        MorphState form = MorphRenderScopes.formOverride();
        if (FirstPersonFormHand.replacesArm(form)) {
            FirstPersonFormHand.draw(form, matrices, provider, light, player, rightArm);
            return;
        }
        if (!(client.getEntityRenderDispatcher().getRenderer(player)
                instanceof net.minecraft.client.render.entity.PlayerEntityRenderer renderer)) return;

        if (rightArm) {
            renderer.renderRightArm(matrices, provider, light, player);
        } else {
            renderer.renderLeftArm(matrices, provider, light, player);
        }
    }

    public static void renderCrossfade(EntityRenderDispatcher dispatcher, PlayerEntity player,
                                       MorphTransition transition,
                                       double x, double y, double z, float yaw, float tickDelta,
                                       MatrixStack matrices, VertexConsumerProvider consumers,
                                       int light) {
        // Started before the shapes are built rather than after, because building them is work too:
        // a rim samples itself a thousand times around the body the first time a change asks for it.
        long crossfadeStarted = Profiler.start();

        float progress = transition.progress(tickDelta);

        // The body's own upright space, whatever pose it is drawn in — see MorphPoseFrame. Standing, it
        // is the entity's space and changes nothing. Every height below is a standing height moved onto
        // the body as posed, and every piece of rim maths runs in this space instead of the world's.
        MorphPoseFrame.Frame frame = MorphPoseFrame.of(player, transition);
        float waist = frame.height(MorphTransition.waistOf(transition.from()));

        // Sized to the form: the line's thickness and the waves' height grow with whatever is wearing
        // them, while the pixel grid they step on does not. See formScale.
        MorphSway sway = MorphSway.of(transition).scaled(formScale(transition));

        // The travel is continuous. It used to snap to the rim's pixel grid so the edge descended a
        // whole row at a time, and that reads fine at the pace a derived change runs at — but a change
        // can now be ten seconds long, and the arithmetic turns nasty: a body is about 1.8 blocks, a
        // rim pixel at ratio 16 is 0.0625, so the edge crosses it in roughly twenty-nine steps however
        // long it takes. Over a second that is thirty steps a second and looks like motion; over five
        // it is six a second and looks like a stutter. Snapping something that moves slowly is what
        // makes it look broken.
        //
        // Nothing is lost. The pixel look lives in the *silhouette* — offsetAt snaps each angle's
        // offset to the grid, so the edge is still built from whole-pixel steps around the body. Only
        // the height they all sit at glides, which is the difference between pixel art that moves and
        // pixel art that jumps.
        float span = transition.spanBlocks(tickDelta) * frame.scale();

        // How fast the rims are moving, for how much the light standing on them smooths. A slow hold is
        // where the light hopped visibly from pixel row to pixel row; see MorphRimProfile.
        float rimSpeed = (transition.spanBlocks(tickDelta + 1.0F) * frame.scale() - span) * 20.0F;

        // Named for what every consumer below calls it, though it now lands in the body's space: the
        // camera and the entity's translation cancelled, then the pose undone.
        Matrix4f toEntitySpace = new Matrix4f(frame.entityToBody()).mul(
                new Matrix4f(matrices.peek().getPositionMatrix())
                        .translate((float) x, (float) y, (float) z)
                        .invert());

        float lower = waist - span;
        float upper = waist + span;

        MorphSway.Rim lowerShape = sway.lower(span, MorphSway.seedAt(transition));
        MorphSway.Rim upperShape = sway.upper(span, MorphSway.seedAt(transition));

        // Three bodies, one label. Cleared here rather than per pass so the first pass that can draw a
        // label wins, whichever of them that turns out to be.
        int walks = 0;

        // The band rides on the crossfade's own walk of the body. It used to be a third full render —
        // model, every feature renderer, another set of layer switches — to draw a line two pixels
        // tall, and that was about as expensive as drawing the entire player once more.
        float intensity = transition.rimEnvelope(tickDelta) * PEAK_INTENSITY * MorphSway.flicker(transition);
        BandProvider band = null;
        BandProvider departingBand = null;

        // Iris draws every entity a second time from the sun, for its shadow map, and that pass comes
        // through here too. The body still transforms in it, so the shadow changes with the body; the
        // light does not, because light casts no shadow — and because the glow is held for the end of the
        // frame, anything recorded now would be replayed there from the sun's point of view. Nor does the
        // light's easing get a second step per frame from a pass nobody sees.
        boolean lit = sway.rim() && !IrisCompat.renderingShadowPass();

        if (intensity > 0.02F && lit) {
            GearMotion gear = analysisFor(dispatcher, player, transition).gear();
            float window = windowFor(sway);

            boolean wantsLower = reaches(lower, transition, frame, sway, lowerShape);
            boolean wantsUpper = reaches(upper, transition, frame, sway, upperShape);

            if (wantsLower || wantsUpper) {
                // Recorded rather than written. The band draws on its own layer, and Immediate flushes
                // whenever the layer changes — writing it inline would either land in a buffer already
                // drawn (a smear of stretched geometry across the body) or force a flush per face.
                BAND_BUFFER.reset();
                VertexConsumer buffer = BAND_BUFFER;
                VertexConsumer rims;

                // The seam light stands on what the band lights, so the band reports where that is.
                MorphRimProfile.Frame profile = MorphRimProfile.FRAME;
                profile.begin(lower, upper);

                // One consumer for however many rims still reach the body, so the walk's vertices
                // are transformed once rather than once per rim.
                if (wantsLower && wantsUpper) {
                    rims = rimConsumer(buffer, toEntitySpace, new float[] {lower, upper}, window,
                            intensity, sway, new MorphSway.Rim[] {lowerShape, upperShape}, profile);
                } else if (wantsLower) {
                    rims = rimConsumer(buffer, toEntitySpace, new float[] {lower}, window,
                            intensity, sway, new MorphSway.Rim[] {lowerShape}, profile);
                } else {
                    rims = rimConsumer(buffer, toEntitySpace, new float[] {upper}, window,
                            intensity, sway, new MorphSway.Rim[] {upperShape}, profile);
                }

                // One consumer, two views of it. The arriving pass lights the body and whatever
                // gear this change moves; the departing pass lights its own gear, and the body only
                // when the two forms are not the same shape — a slim arm giving way to a classic one
                // is geometry the arriving silhouette does not cover, and it used to appear with no
                // edge on it. Where the shapes do match, the arriving glow already covers the seam.
                band = new BandProvider(rims, NullConsumer.INSTANCE, gear, java.util.Set.of(), true);
                departingBand = new BandProvider(rims, NullConsumer.INSTANCE, gear,
                        java.util.Set.of(), gear.arms());
            }
        }

        MorphRenderScopes.beginLabelFrame();

        // Same reason as the rim pass: three nested renders, and ETF's static render state has to be
        // left exactly as the outer render left it.
        EtfRenderContextCompat.Snapshot etfState = EtfRenderContextCompat.capture();

        // What the OUTER render had before we nested anything. If this is already empty, ETF never
        // set it for this player and the nesting is not what broke it.
        if (FormClipProvider.DIAGNOSE) {
            Cataclysm.LOGGER.info("[MorphClip] BEFORE-NESTING {}", EtfRenderContextCompat.describe());
        }

        try {
            // The form being taken owns the slab between the rims: two half-spaces, one draw.
            // Gear follows whichever form is *mechanically* in force, so its attachment point
            // changes on the swap tick rather than when the transformation ends.
            //
            // It is one frame either way — a held item hangs off the arm it is attached to, and a
            // player's arm and a mob's are not in the same place — but the swap is the moment the
            // rims are mid-body and the glow is brightest, which is the whole reason the body's own
            // change is put there. Leaving it until the end instead snapped the item across in the
            // open with nothing covering it.


            MorphRenderScopes.setFormOverride(transition.to());
            FormClipProvider arriving = new FormClipProvider(consumers, toEntitySpace, sway,
                    new FormClipVertexConsumer.Plane[] {
                            new FormClipVertexConsumer.Plane(lower, true, lowerShape),
                            new FormClipVertexConsumer.Plane(upper, false, upperShape)});

            if (band != null) arriving.withBand(band);

            long arrivingStarted = Profiler.start();

            // Everything before the first walk: the rim shapes, the gear analysis, the band's
            // provider, ETF's context snapshot. On the first frame of the first change of a session
            // this was the largest single piece and nothing was measuring it.
            Profiler.setup(crossfadeStarted, arrivingStarted);

            dispatcher.render(player, x, y, z, yaw, tickDelta, matrices, arriving, light);
            Profiler.arriving(arrivingStarted);
            arriving.reportPending("arriving");
            walks++;

            // The form being left owns everything outside it — which is two disjoint regions, and
            // therefore two draws. Clipping "outside a slab" in one pass is not expressible: the
            // region is not convex, and Sutherland–Hodgman only cuts convex polygons by half-spaces.
            MorphRenderScopes.setFormOverride(transition.from());
            // Gear rides on exactly one pass — whole and unclipped — because it belongs to the
            // wearer rather than to either form, and drawing it on more than one would stack it on
            // itself. Before the swap that pass is this one.
            // The departing form owns everything outside the slab, which is two disjoint regions —
            // and two regions of one pass, not two passes. "Outside a slab" cannot be one clip, but the
            // clipper takes a list of regions and emits a face once per region it survives, so this is
            // a single walk of the body. A region whose rim has already run off the end of the body
            // holds no geometry and is simply not asked for.
            java.util.List<FormClipVertexConsumer.Plane[]> outside = new java.util.ArrayList<>(2);

            if (holds(lower, false, transition, frame, sway, lowerShape)) {
                outside.add(new FormClipVertexConsumer.Plane[] {
                        new FormClipVertexConsumer.Plane(lower, false, lowerShape)});
            }
            if (holds(upper, true, transition, frame, sway, upperShape)) {
                outside.add(new FormClipVertexConsumer.Plane[] {
                        new FormClipVertexConsumer.Plane(upper, true, upperShape)});
            }

            if (!outside.isEmpty()) {
                FormClipProvider departing = new FormClipProvider(consumers, toEntitySpace, sway,
                        outside.toArray(new FormClipVertexConsumer.Plane[0][]));

                // The gear this form is taking off gets its rim from here, and nowhere else.
                if (departingBand != null) departing.withBand(departingBand);

                // Both walks draw a shadow, and both clip it. That is not the double darkness it
                // was before: the two passes keep complementary halves of the world, so each part of
                // the shadow is drawn by exactly one of them. Suppressing the second walk's shadow
                // was the fix while the shadow drew whole and unclipped; now that it is cut like
                // everything else, suppressing it would make the ground vanish for the half of the
                // change where the arriving form does not yet reach it.
                long departingStarted = Profiler.start();
                dispatcher.render(player, x, y, z, yaw, tickDelta, matrices, departing, light);
                Profiler.departing(departingStarted);
                departing.reportPending("departing");
                walks++;
            }

            // After both walks, because both now feed it — but outside the block above, so the band
            // is still written on the frames where the departing pass has nothing left to draw.
            //
            // Inside the world render it waits for the end of it, so clouds and water drawn after the
            // entity pass cannot paint over it — see MorphLateGlow. Outside, in a GUI preview, it goes
            // straight to its buffer as it always did.
            if (band != null && !BAND_BUFFER.isEmpty()) {
                long flushStarted = Profiler.start();
                BAND_BUFFER.flush(MorphLateGlow.deferring()
                        ? MorphLateGlow.band()
                        : consumers.getBuffer(MorphTransitionRenderTypes.band()));
                Profiler.flush(flushStarted);
            }

            // Last, and from the rims rather than from the body. The plate and rays are the rim's own
            // light leaving it, so they follow the same envelope and are off whenever the rim is — but
            // they need none of the machinery the rim does, because a rim is a curve at a known height
            // and that is all they need to start from.
            //
            // Stopped recording first, whatever happens next: the first-person arm draws through a
            // band consumer too, and must not write into the body's outline.
            MorphRimProfile.FRAME.end();
            if (lit) {
                MorphSeamLight.render(matrices, consumers, transition, x, y, z, tickDelta,
                        new float[] {lower, upper},
                        new MorphSway.Rim[] {lowerShape, upperShape},
                        sway, intensity, player.getUuid(), frame,
                        MorphRimProfile.crossingSeconds(sway.texel(), rimSpeed));
            }
        } finally {
            MorphRimProfile.FRAME.end();
            MorphRenderScopes.clearFormOverride();
            EtfRenderContextCompat.restore(etfState);
            Profiler.crossfade(crossfadeStarted, walks);
            Profiler.report();
        }
    }

    /**
     * Rim brightness over the transformation: up quickly, held, down quickly.
     *
     * <p>A half-sine was used first and is wrong for anything long. It peaks at the midpoint and is
     * already dimming through the entire second half, so a transformation into something large —
     * where most of the travel happens late — faded its own rims out while they were still crossing
     * the body. Whatever they had not reached yet then disappeared with no light on it at all.</p>
     *
     * <p>A trapezoid keeps the rim at full strength for the great majority of the sweep, which is
     * what it is for: it has to be visible wherever the cut is happening, not merely near the
     * middle.</p>
     */
    /**
     * How far past a form's own height geometry can still be found.
     *
     * <p>Generous on purpose. A model is not bounded by its entity's height - a hat layer, a headdress,
     * a mob whose art overruns its hitbox - and being wrong in the tight direction deletes geometry
     * that should have drawn. Being wrong in the loose direction costs one pass that was going to be
     * empty anyway, and only near the boundary.</p>
     */
    /**
     * How far outside the boxes a rim may be and still count as on the body.
     *
     * <p>**Taken from the transformation rather than fixed**, and a flat block here was the last of the
     * ghast bug. The sweep's allowance for a model that hangs outside its box was made proportional;
     * this test was not, so the band stopped being drawn one block under the box while the clip went on
     * consuming for another two. The legs were eaten in silence with the rim parked above them — which
     * is why widening the sweep, easing the curve, lengthening the rim's life and capping the ground
     * fade all failed to touch it. Every one of those was downstream of a line that had already decided
     * there was nothing down there to light.</p>
     */
    private static float bodyMargin(MorphTransition transition) {
        return transition.overhang();
    }

    private static float bodyTop(MorphTransition transition) {
        return Math.max(MorphTransition.heightOf(transition.from()),
                MorphTransition.heightOf(transition.to()));
    }

    /** Whether a rim is close enough to the body for its band to light anything. */
    private static boolean reaches(float rim, MorphTransition transition, MorphPoseFrame.Frame frame,
                                   MorphSway sway, MorphSway.Rim shape) {
        float slack = bodyMargin(transition) + sway.maxOffset(shape);
        return rim >= frame.bottom() - slack && rim <= frame.height(bodyTop(transition)) + slack;
    }

    /** Whether the half-space this plane keeps can contain any of the body at all. */
    private static boolean holds(float limit, boolean keepAbove, MorphTransition transition,
                                 MorphPoseFrame.Frame frame, MorphSway sway, MorphSway.Rim shape) {
        float slack = bodyMargin(transition) + sway.maxOffset(shape);
        return keepAbove
                ? limit <= frame.height(bodyTop(transition)) + slack
                : limit >= frame.bottom() - slack;
    }

    /**
     * How long the transformation actually costs per frame, split by which part of it.
     *
     * <p>Present because the frame rate has been reported three times and guessed at twice. Vertex
     * volume was real and was fixed; per-frame stack copying was real and was fixed; neither was the
     * whole of it. The only way to stop proposing a fourth theory is to make the thing say where its
     * time goes. One line roughly every two seconds while a change is running, nothing when none is.</p>
     */
    static final class Profiler {
        private static long thirdNanos, arrivingNanos, departingNanos, flushNanos, firstNanos;
        private static long setupNanos;
        private static int thirdFrames, firstFrames, walks, armDraws;
        private static long nextReport, lastActivityMillis;
        private static int idleFps;

        /**
         * The worst single frame in the window, and how many frames were slow enough to be dropped.
         *
         * <p>An average hides the thing being complained about. A transformation that costs three
         * milliseconds every frame and one that costs one millisecond with an occasional twenty-five
         * average out close together, and only the second reads as a stutter. The first frame of a
         * change has measured 24, 44, 49 and 61 ms across runs, so that gap is not hypothetical.</p>
         */
        private static long worstNanos;
        private static int slowFrames;

        /** Eight milliseconds is a dropped frame at 120fps and most of one at 60. */
        private static final long SLOW_FRAME_NANOS = 8_000_000L;

        private static void record(long elapsed) {
            worstNanos = Math.max(worstNanos, elapsed);
            if (elapsed >= SLOW_FRAME_NANOS) slowFrames++;
        }

        /** Work the consumers actually did, counted by them; all reset with each report. */
        static int cells;
        static int bandFaces;

        /**
         * Vertices and layer fetches, which {@code cells} does not cover.
         *
         * <p>Cells count only the faces a rim crosses. Every vertex of the whole body still passes
         * through the clipper — transformed into body space, buffered, and its face classified — and
         * is echoed to the band, which transforms it again and tests it again. Halving the cells
         * changed the frame time by nothing at all, so these are the numbers that say whether the
         * remaining cost is per-vertex work, per-layer overhead, or neither.</p>
         */
        static int vertices;
        static int bandVertices;
        static int layers;

        static long start() {
            return System.nanoTime();
        }

        static void setup(long from, long until) {
            setupNanos += until - from;
        }

        static void arriving(long from) {
            arrivingNanos += System.nanoTime() - from;
        }

        static void departing(long from) {
            departingNanos += System.nanoTime() - from;
        }

        static void flush(long from) {
            flushNanos += System.nanoTime() - from;
        }

        static void crossfade(long from, int passes) {
            long elapsed = System.nanoTime() - from;
            record(elapsed);
            thirdNanos += elapsed;
            walks += passes;
            thirdFrames++;
            lastActivityMillis = System.currentTimeMillis();
        }

        /**
         * The first-person arm, timed separately — and the reason the last test produced no report at
         * all. A player transforming in first person is never drawn by the entity dispatcher, so the
         * crossfade never runs and every counter here stayed at zero while the frame rate visibly fell.
         * The cost was in the arm path and in the world being re-lit, and neither was being measured.
         */
        static void firstPerson(long from, int draws) {
            long elapsed = System.nanoTime() - from;
            record(elapsed);
            firstNanos += elapsed;
            armDraws += draws;
            firstFrames++;
            lastActivityMillis = System.currentTimeMillis();
        }

        /**
         * Samples the frame rate while no change is running, so a report can say what the change cost
         * against what the game was doing anyway. Milliseconds per frame inside this code are only
         * half the answer: whether they matter depends on the frame they are added to.
         */
        static void install() {
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (System.currentTimeMillis() - lastActivityMillis > 1500L) {
                    idleFps = client.getCurrentFps();
                    MorphLightStats.reset();
                }
            });
        }

        static void report() {
            long now = System.currentTimeMillis();
            int frames = Math.max(thirdFrames, firstFrames);
            if (frames == 0 || now < nextReport) return;
            nextReport = now + 2000L;

            MorphSway sway = MorphSway.current();
            Cataclysm.LOGGER.info(
                    "[MorphPerf] frames={} fps={} idle={} worst={}ms slow={} | third={}ms/frame (setup={} arriving={} departing={} band={}) walks={}"
                            + " | first={}ms/frame draws={} | cells={} bandFaces={}"
                            + " verts={} bandVerts={} layers={} lightMoves={}/{} "
                            + "| pixel={} ratio={} smoothness={} rim={} amplitude={}",
                    frames,
                    MinecraftClient.getInstance().getCurrentFps(),
                    idleFps,
                    String.format("%.2f", worstNanos / 1_000_000.0), slowFrames,
                    per(thirdNanos, frames), per(setupNanos, frames),
                    per(arrivingNanos, frames), per(departingNanos, frames),
                    per(flushNanos, frames),
                    thirdFrames == 0 ? "0" : String.format("%.1f", (float) walks / thirdFrames),
                    per(firstNanos, frames),
                    firstFrames == 0 ? "0" : String.format("%.1f", (float) armDraws / firstFrames),
                    cells / frames, bandFaces / frames,
                    vertices / frames, bandVertices / frames, layers / frames,
                    MorphLightStats.moves, MorphLightStats.ticks,
                    sway.pixel(), Math.round(1.0F / sway.texel()),
                    sway.smoothness(), sway.rim(), sway.amplitude());

            thirdNanos = arrivingNanos = departingNanos = flushNanos = firstNanos = setupNanos = 0L;
            thirdFrames = firstFrames = walks = armDraws = 0;
            cells = bandFaces = vertices = bandVertices = layers = 0;
            worstNanos = 0L;
            slowFrames = 0;
            MorphLightStats.reset();
        }

        private static String per(long nanos, int frames) {
            return String.format("%.2f", nanos / 1_000_000.0 / frames);
        }
    }

    /** Called once at client start; the profiler's idle sample needs a tick to live on. */
    public static void installProfiler() {
        Profiler.install();
    }

    /**
     * How much bigger this change's larger form is than a player — what the edge is sized by.
     *
     * <h2>What scales with the form, and what deliberately does not</h2>
     * <p>Scaling everything in world units was wrong, and so was scaling nothing. The edge has three
     * measurements and they do not want the same treatment:</p>
     *
     * <ul>
     *   <li><b>Line thickness</b> and <b>wave amplitude</b> scale. They are the effect's proportions,
     *       and a fixed line across a giant is a hairline while the same line across something small
     *       swallows it whole. Both belong to how the edge reads against the body wearing it.</li>
     *   <li><b>Pixel size does not.</b> {@code pixelRatio} is a grid the edge steps on, and a grid that
     *       changes size with its subject reads as the effect changing resolution — a giant drawn
     *       chunkier than a player, which looks like a mistake rather than a scale. It stays one size
     *       in world units, so a bigger form simply gets more steps across a bigger wave.</li>
     * </ul>
     *
     * <p>The lead — how far a rim's fast parts run ahead — already scaled, because it is a fraction of
     * the travel and the travel is the form's own height. Amplitude not scaling alongside it was an
     * inconsistency inside a single shape.</p>
     *
     * <p>Clamped at both ends: a very small form would otherwise be given a line thinner than the
     * pixels drawing it, and the ceiling sits above the tallest thing anybody morphs into.</p>
     */
    private static float formScale(MorphTransition transition) {
        float tallest = Math.max(MorphTransition.heightOf(transition.from()),
                MorphTransition.heightOf(transition.to()));

        return MathHelper.clamp(tallest / MorphTransition.PLAYER_HEIGHT, 0.75F, 8.0F);
    }

    /**
     * How much height the rim texture spans, so the lit rows come out the configured thickness.
     *
     * <p>The scaling by form size that used to live here now lives in {@link #formScale}, applied to
     * the shape rather than to the texture window. The difference is the whole complaint: done here it
     * stretched the texture, which scaled the <em>pixels</em> along with the line and made a giant's
     * edge look drawn at a coarser resolution. Done there it scales the thickness and the waves while
     * the pixel grid stays put — the same proportions at the same resolution.</p>
     */
    private static float windowFor(MorphSway sway) {
        return BandVertexConsumer.windowFor(sway.thickness());
    }

    /**
     * The textures the two forms' bodies are drawn with, straight from their own renderers.
     *
     * <p>Both are collected because a transformation shows both bodies at once, and either may be
     * the one a given layer belongs to.</p>
     *
     * <p>Empty if neither could be resolved — a modded renderer that throws, or a form with no
     * proxy — in which case the band falls back to the path heuristic rather than losing its rim.</p>
     */
    /**
     * What this transformation does to the wearer's gear, and which textures its bodies use.
     *
     * <p>Both were worked out <b>every frame, in every pass</b>, and neither can change during a
     * transformation. {@link #gearMotion} copies every armour stack and every trinket stack and deep
     * clones their NBT to normalise enchantments away — for both forms — so a fully kitted player was
     * generating twenty or thirty {@code ItemStack} copies and as many NBT clones per frame, purely to
     * re-derive an answer it had already had since the change began. That is the shape of a frame-rate
     * complaint that gets worse the more somebody is wearing.</p>
     *
     * <p>Held against the transition <em>instance</em> rather than a timer: one transformation is one
     * object for its whole life, so identity is exactly the question "is this still the same change".
     * Gear altered mid-transformation therefore keeps the answer it started with, which is the more
     * correct reading anyway — a rim says what this change is doing, and that was settled when it
     * began.</p>
     */
    private record Analysis(MorphTransition transition, GearMotion gear,
                            java.util.Set<Identifier> bodyTextures) {
    }

    private static final java.util.Map<java.util.UUID, Analysis> ANALYSIS = new java.util.HashMap<>();

    private static Analysis analysisFor(EntityRenderDispatcher dispatcher, PlayerEntity player,
                                        MorphTransition transition) {
        Analysis cached = ANALYSIS.get(player.getUuid());
        if (cached != null && cached.transition() == transition) return cached;

        Analysis fresh = new Analysis(transition, gearMotion(transition, player),
                bodyTexturesOf(dispatcher, player, transition));
        ANALYSIS.put(player.getUuid(), fresh);
        return fresh;
    }

    /** Dropped on disconnect, so a name that never comes back does not keep its last change alive. */
    public static void forget() {
        ANALYSIS.clear();
        MorphRimProfile.forget();
        MorphPoseFrame.forget();
    }

    private static java.util.Set<Identifier> bodyTexturesOf(EntityRenderDispatcher dispatcher,
                                                            PlayerEntity player,
                                                            MorphTransition transition) {
        java.util.Set<Identifier> textures = new java.util.HashSet<>();
        addBodyTexture(textures, dispatcher, player, transition.from());
        addBodyTexture(textures, dispatcher, player, transition.to());
        return textures;
    }

    private static void addBodyTexture(java.util.Set<Identifier> into, EntityRenderDispatcher dispatcher,
                                       PlayerEntity player, MorphState state) {
        try {
            net.minecraft.entity.Entity subject = switch (state.kind()) {
                case ENTITY -> ClientMorphs.proxyFor(player, state);
                // A player form is the wearer drawn with a borrowed skin, so the wearer is the
                // subject; a block has no entity renderer and contributes nothing.
                case NONE, PLAYER -> player;
                default -> null;
            };
            if (subject == null) return;

            Identifier texture = dispatcher.getRenderer(subject).getTexture(subject);
            if (texture != null) into.add(texture);
        } catch (Exception ignored) {
            // A modded renderer that cannot answer costs the fallback, not the frame.
        }
    }

    /**
     * Which kinds of worn thing this transformation actually relocates.
     *
     * <p>Gear itself never changes — the same chestplate is on the same body either side — so the
     * only question is whether it ends up somewhere else, and that is answered separately for
     * things on the arms and things on the back. A cape moves the second and not the first.</p>
     */
    private record GearMotion(boolean arms, boolean back,
                             java.util.Set<EquipmentSlot> changed, boolean backChanged,
                             boolean capeChanged,
                             java.util.Set<String> changedTrinkets) {

        /**
         * Whether this piece earns a rim.
         *
         * <p>Two independent reasons, and either is enough. A piece is rimmed if it <b>moves</b> —
         * the arm model differs, or a cape appears and displaces what hangs on the back — or if what
         * is drawn there <b>changes</b>, which is answered per slot.</p>
         *
         * <p>Position alone was the original rule and it was half of one: swapping a diamond
         * chestplate for a netherite one is the most visible thing a transformation can do to gear,
         * and it went past with no light on it because neither arm had moved. The reverse is just as
         * wrong in the other direction — rimming a chestplate that is the same on both sides is a
         * flash of light announcing that nothing happened.</p>
         *
         * <p>A slot nobody claimed answers null, and falls back to the movement question alone rather
         * than guessing.</p>
         */
        boolean rims(boolean cape, boolean backMounted, @Nullable EquipmentSlot slot) {
            // A cape is the one piece of "gear" that is a whole surface in its own right, and it is
            // different whenever the two forms wear different capes — which is most of the time, since
            // it comes with the face rather than being carried. It was reaching the back-mounted
            // branch and so rimming only when the weapon behind it changed, which is unrelated.
            if (cape) return capeChanged;

            // Trinkets and artifacts, answered per slot like armour: swapping a ring should light the
            // ring, not the gauntlet on the other hand. A draw nothing claimed falls back to the set
            // as a whole, which is the coarse answer this had before and still better than silence.
            if (MorphRenderScopes.isTrinket()) {
                String slotKey = MorphRenderScopes.trinketSlot();
                return slotKey != null
                        ? changedTrinkets.contains(slotKey)
                        : !changedTrinkets.isEmpty();
            }

            // A piece is rimmed when it is DIFFERENT, and for no other reason.
            //
            // Movement was the original rule and it survived three rounds of this bug wearing a new
            // face each time. A slim rig against a wide one, or a cape on one side only, relocates
            // what the arms carry and what hangs on the back — true, and irrelevant, because a rim
            // announces "this changed" to somebody watching, and a chestplate that is the same
            // chestplate has not changed just because the shoulders under it are a pixel narrower.
            // The last of those cost a rim on the chestplate of every armoured morph between two
            // different arm models, which is nearly all of them.
            //
            // `arms` and `back` are still computed, because the gearMotion line is the diagnostic
            // that has answered this every time. They no longer decide anything.
            if (backMounted) return backChanged;
            if (slot != null) return changed.contains(slot);

            // Gear nothing identified: not knowing where a piece hangs is a reason to leave it alone.
            return false;
        }
    }

    private static GearMotion gearMotion(MorphTransition transition, PlayerEntity player) {
        GameProfile before = profileOf(transition.from(), player);
        GameProfile after = profileOf(transition.to(), player);

        // No comparable rig on one side means a mob or a block is involved, and then everything
        // moves — there is nothing to line either up against.
        // Worked out before the mob-and-block shortcut below, because it is the one answer that is
        // just as meaningful there: a form with no trinkets differs from one wearing six.
        java.util.Set<String> changedTrinkets = changedTrinketSlots(
                trinketsOf(transition.from(), player), trinketsOf(transition.to(), player));

        if (before == null || after == null) {
            // A mob or a block on one side means every piece is somewhere else afterwards, and there
            // is nothing to line either up against — so everything is rimmed.
            return new GearMotion(true, true, java.util.EnumSet.allOf(EquipmentSlot.class), true,
                    true, changedTrinkets);
        }

        MorphSkins.Look a = MorphSkins.of(before);
        MorphSkins.Look b = MorphSkins.of(after);

        // A look whose skin has not landed yet answers "default" and "no cape" because that is what
        // the placeholder looks like, not because it is what the person looks like. Reading either as
        // a fact makes a transformation into somebody still downloading claim their arms and cape
        // differ, and then claim the opposite a second later when the skin arrives. Unknown is not
        // the same as different, and only a difference earns a rim.
        boolean known = a.loaded() && b.loaded();

        // Slim arms are a pixel narrower and set a pixel further in, which shifts anything held.
        boolean arms = known && !a.model().equals(b.model());

        // Arsenal nudges its back-slot weapon clear when a cape is present, and the elytra is
        // displaced for the same reason.
        boolean back = known && (a.cape() != null) != (b.cape() != null);

        // Whether the cape itself is a different cape. Compared by texture rather than by presence,
        // because two forms that both wear one still swap it, and that is a change worth lighting.
        // An unresolved look is treated as no change, exactly as the arm model is.
        boolean capeChanged = known && !java.util.Objects.equals(a.cape(), b.cape());

        // Movement is only half the question. What is drawn in a slot can change without the slot
        // moving at all — a different chestplate, or the same one with an enchantment on it — and
        // that is the more visible of the two.
        java.util.Set<EquipmentSlot> changed = changedSlots(transition, player);
        boolean backChanged = !ItemStack.areEqual(
                backOf(transition.from(), player), backOf(transition.to(), player));

        // Once per distinct answer rather than behind the switch: this is the line that says why a
        // piece was or was not rimmed, and it has been needed after the fact every single time.
        String motion = "gearMotion arms=" + arms + " back=" + back + " backChanged=" + backChanged
                + " cape=" + capeChanged + " trinkets=" + changedTrinkets + " changed=" + changed
                + " | from=" + before.getName() + " model=" + a.model() + " cape=" + (a.cape() != null)
                + " loaded=" + a.loaded()
                + " | to=" + after.getName() + " model=" + b.model() + " cape=" + (b.cape() != null)
                + " loaded=" + b.loaded();
        if (SEEN_LAYERS.add(motion)) {
            Cataclysm.LOGGER.info("[MorphClip] {}", motion);
        }

        return new GearMotion(arms, back, changed, backChanged, capeChanged, changedTrinkets);
    }

    /**
     * The slots whose contents differ between the two forms.
     *
     * <p>Compared with {@link ItemStack#areEqual}, which weighs item, count <b>and NBT</b> — so an
     * unenchanted sword and the same sword with Sharpness on it are correctly different, and two
     * identical pieces are correctly the same. That is the distinction that matters here: the glint
     * appearing is a change worth lighting, and a chestplate that was already being worn is not.</p>
     */
    private static java.util.Set<EquipmentSlot> changedSlots(MorphTransition transition, PlayerEntity player) {
        java.util.Set<EquipmentSlot> changed = java.util.EnumSet.noneOf(EquipmentSlot.class);

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!looksTheSame(stackFor(transition.from(), player, slot),
                    stackFor(transition.to(), player, slot))) {
                changed.add(slot);
            }
        }

        return changed;
    }

    /**
     * {@link ItemStack#areEqual} on what can be seen.
     *
     * <p>Raw NBT equality rimmed a piece for things no eye can tell apart: a point of durability, the
     * repair cost from an anvil, or the same two enchantments applied in the other order — which
     * showed up as leggings lighting up while chestplate and boots, matching by luck, did not.
     * Damage and repair cost are dropped and the enchantment list is sorted before comparing, so an
     * item differs only when what is drawn on it differs: the item itself, its enchantments, a trim,
     * a dye.</p>
     */
    private static boolean looksTheSame(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() == b.isEmpty();
        return ItemStack.areEqual(seen(a), seen(b));
    }

    private static ItemStack seen(ItemStack stack) {
        ItemStack copy = stack.copy();
        net.minecraft.nbt.NbtCompound nbt = copy.getNbt();
        if (nbt == null) return copy;

        nbt.remove("Damage");
        nbt.remove("RepairCost");

        if (nbt.contains("Enchantments", net.minecraft.nbt.NbtElement.LIST_TYPE)) {
            net.minecraft.nbt.NbtList enchantments = nbt.getList("Enchantments", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            java.util.List<net.minecraft.nbt.NbtElement> sorted = new java.util.ArrayList<>(enchantments);
            sorted.sort(java.util.Comparator.comparing(net.minecraft.nbt.NbtElement::toString));
            net.minecraft.nbt.NbtList replacement = new net.minecraft.nbt.NbtList();
            replacement.addAll(sorted);
            nbt.put("Enchantments", replacement);
        }

        if (nbt.isEmpty()) copy.setNbt(null);
        return copy;
    }

    /**
     * What a form shows in one slot.
     *
     * <p><b>Never {@code getEquippedStack}.</b> That used to be safe, when the equipment override was
     * scoped to drawing and answered with the wearer's own kit everywhere else. The override is common
     * and unscoped now — the borrowed gear is real — so asking it while a disguise is worn returns the
     * <em>borrowed</em> stack for both sides of the comparison, every slot compares equal, and no piece
     * is ever rimmed. Reading the inventory underneath is the only way to get the wearer's own answer
     * once their equipment genuinely is somebody else's.</p>
     */
    private static ItemStack stackFor(MorphState state, PlayerEntity player, EquipmentSlot slot) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.covers(slot)) return loadout.get(slot);
        }

        return ownStack(player, slot);
    }

    /** Straight out of the inventory, underneath any disguise. */
    private static ItemStack ownStack(PlayerEntity player, EquipmentSlot slot) {
        return switch (slot.getType()) {
            case ARMOR -> player.getInventory().armor.get(slot.getEntitySlotId());
            case HAND -> slot == EquipmentSlot.MAINHAND
                    ? player.getInventory().getMainHandStack()
                    : player.getInventory().offHand.get(0);
        };
    }

    /** What a form wears in its trinket slots, keyed the way the renderer matches them. */
    private static java.util.Map<String, ItemStack> trinketsOf(MorphState state, PlayerEntity player) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.coversTrinkets()) return loadout.trinkets();
        }

        return parzival.cataclysm.compat.TrinketsCompat.ofLive(player);
    }

    /**
     * The trinket slots whose contents differ between the two forms.
     *
     * <p>Keyed the way the renderer matches them — {@code group/slot/index} — and compared with the
     * same "what can be seen" rule as armour, so a point of durability on an artifact does not
     * announce itself as a change. A slot filled on one side and empty on the other counts, which is
     * what makes putting a face on that wears nothing light up the accessories being taken off.</p>
     */
    private static java.util.Set<String> changedTrinketSlots(java.util.Map<String, ItemStack> a,
                                                             java.util.Map<String, ItemStack> b) {
        java.util.Set<String> changed = new java.util.HashSet<>();

        java.util.Set<String> keys = new java.util.HashSet<>(a.keySet());
        keys.addAll(b.keySet());

        for (String key : keys) {
            if (!looksTheSame(a.getOrDefault(key, ItemStack.EMPTY),
                    b.getOrDefault(key, ItemStack.EMPTY))) {
                changed.add(key);
            }
        }

        return changed;
    }

    /** The same question for Arsenal's back slot, which is not an equipment slot. */
    private static ItemStack backOf(MorphState state, PlayerEntity player) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.coversBack()) return loadout.backOrEmpty();
        }

        ItemStack own = ArsenalBackSlotCompat.ofLive(player);
        return own == null ? ItemStack.EMPTY : own;
    }

    private static GameProfile profileOf(MorphState state, PlayerEntity player) {
        return switch (state.kind()) {
            case NONE -> player.getGameProfile();
            case PLAYER -> state.profile();
            default -> null;
        };
    }

    /**
     * Hands every layer the renderer asks for back as the band.
     *
     * <p>A renderer requests whichever layer its texture and render type call for, and its feature
     * layers request more — armour, eyes, elytra, held items. All of them are answered with the one
     * band consumer, so the entire silhouette lights up together instead of only the parts whose
     * layer happened to be recognised.</p>
     */
    /**
     * Every distinct layer the band pass has been offered, logged once each.
     *
     * <p>Present because a white rectangle kept appearing on the body and two rounds of reasoning
     * about which layer it was came out wrong. The band draws on whatever it is handed, so the only
     * reliable way to know what it is painting is to have it say so.</p>
     */
    private static final java.util.Set<String> SEEN_LAYERS = new java.util.HashSet<>();

    /**
     * @param lightsBody whether this pass lights the body itself, as opposed to only its gear
     */
    private record BandProvider(VertexConsumer band, VertexConsumer passThrough, GearMotion gear,
                                java.util.Set<Identifier> bodyTextures, boolean lightsBody)
            implements VertexConsumerProvider {

        @Override
        public VertexConsumer getBuffer(net.minecraft.client.render.RenderLayer layer) {
            // The band draws on body geometry and nothing else, and the vertex format is what says
            // so. Matching on texture paths was not enough: a nameplate's *background* is an
            // untextured coloured quad, so every path test answered "not an atlas" and it was
            // handed the band consumer — which painted it as a solid white bar floating over the
            // head. Vanilla's own label is suppressed during this pass, but a mod drawing its own
            // nameplate is not, and there is no list of those worth maintaining.
            //
            // Text, text backgrounds and every other overlay use formats of their own, so requiring
            // the entity format excludes all of them at once, including ones not yet written.
            report(layer);

            // A block form's world-lit geometry comes in the block format and is body all the same.
            if (!FormClipProvider.isClippable(layer)) {
                return passThrough;
            }

            // Items and blocks are drawn from a stitched atlas, and their models are a
            // mostly-transparent quad with the artwork living in the texture's alpha. The band's
            // rim-lookup replaces every UV, which throws that alpha away -- so on a held scythe or
            // a back-slot weapon it painted the whole rectangle rather than the shape.
            //
            // Gear therefore takes a different route to the same look: keep the item's own UVs,
            // swap the texture for a white copy of the same atlas so the colour is ours while the
            // silhouette stays the item's, and get the hard edge by clipping the geometry to a thin
            // slab instead of by a texture row.
            // Bodies and items, and nothing else.
            //
            // An item's model is a mostly-transparent quad with the artwork living in the texture's
            // alpha, and the band replaces every UV with its own lookup — so the rim crosses the
            // whole bounding quad rather than the shape drawn on it. That is a known and accepted
            // limitation: a bar across a held weapon reads as the effect passing over it, and the
            // alternative was a white copy of an 8192x4096 atlas, which was built, tried and cut.
            //
            // Everything else is excluded by asking what the band *should* paint rather than
            // listing what it should not. That direction is the only one that holds: Essential's
            // cosmetics arrive with the entity format and an ordinary texture, and had their whole
            // quad painted solid white by every blacklist tried before this.
            // Both passes light gear; only one of them lights the body.
            //
            // A body is a body in either form, standing in the same place, so lighting it twice
            // would put two copies of the same glow on one silhouette. Gear is not: the two forms
            // wear different things, and the piece being taken off is a different object from the
            // piece being put on. Lighting only the arriving pass meant everything a form was
            // *leaving behind* dissolved with no edge on it at all — morph into a kitted player and
            // their armour arrived along a rim, morph back out and it simply faded.
            if (isBody()) {
                return lightsBody ? band : passThrough;
            }

            // Everything else is gear, and it is rimmed only when this transformation actually
            // moves *that* piece. Which condition applies depends on where the piece hangs:
            //
            //   back-mounted — the elytra, the cape, Arsenal's back slot — is displaced when the
            //                  wearer has a cape, and does not care what the arms are doing;
            //   everything else — held items, armour, trinkets — follows the arm model.
            //
            // Folding both into one flag was wrong in a way that showed immediately: changing
            // between two skins that differ only by a cape rimmed the held item too, and a cape
            // does not move your hand.
            boolean backMounted = MorphRenderScopes.isBackMounted()
                    || RenderLayerTextures.isBackMounted(layer);

            return gear.rims(RenderLayerTextures.isCape(layer), backMounted,
                    MorphRenderScopes.gearSlot()) ? band : passThrough;
        }

        /**
         * Whether this draw is the body itself, asked of the render pass rather than of the texture.
         *
         * <p>Every attempt to answer this from the texture failed, and the last one failed
         * silently: ETF replaces a player's skin with {@code etf_skin:<uuid>.png}, a namespace built
         * at runtime that matches no path rule, so the band stopped drawing on the client that had
         * an ETF skin configured and kept working on the one that did not. That is a very expensive
         * class of bug — it looks like a desync and it is a classification miss.</p>
         *
         * <p>{@code LivingEntityRenderer} draws the model, then walks its feature renderers. The
         * body is simply what is drawn outside that loop, and everything attached to an entity is
         * inside it by construction. No texture is consulted, so nothing here can be defeated by a
         * mod choosing an unusual name.</p>
         */
        private boolean isBody() {
            return !MorphRenderScopes.isFeature();
        }

        /** Names each layer the band is offered, once, so what it paints is a fact rather than a guess. */
        private static void report(net.minecraft.client.render.RenderLayer layer) {
            // Which pass and which slot claimed this draw, because those two answers decide whether
            // it is painted as body or as gear — and a white line on a pair of leggings can be either.
            // Keyed on the answers themselves rather than a string of them: this runs for every layer
            // of every walk of every frame, and the string only needs building the first time.
            Offer offer = new Offer(layer, MorphRenderScopes.isFeature(), MorphRenderScopes.gearSlot(),
                    MorphRenderScopes.isTrinket(), MorphRenderScopes.isBackMounted());
            if (!SEEN_OFFERS.add(offer)) return;

            String texture = RenderLayerTextures.of(layer).map(Identifier::toString).orElse("<none>");
            Cataclysm.LOGGER.info("[MorphBand] offered layer: {}  format={}  feature={} slot={} trinket={} backMounted={}",
                    texture, layer.getVertexFormat(), offer.feature(), offer.slot(), offer.trinket(),
                    offer.backMounted());
        }

        private record Offer(net.minecraft.client.render.RenderLayer layer, boolean feature,
                             @Nullable EquipmentSlot slot, boolean trinket, boolean backMounted) {
        }

        private static final java.util.Set<Offer> SEEN_OFFERS = new java.util.HashSet<>();

    }
}
