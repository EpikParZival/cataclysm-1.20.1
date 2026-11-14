package parzival.cataclysm.character.build.power.morphing.client.render;

import java.util.UUID;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import parzival.cataclysm.character.build.power.morphing.MorphTransition;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;

/**
 * The light at the seam: a plate running along each rim, and a seeded scatter of very soft rays on it.
 *
 * <h2>What this replaced, and the bug that was hiding under all three earlier attempts</h2>
 * <p>These used to be shafts thrown outward from the rims — a narrowing strip, then a widening one,
 * then triangles copied from the ender dragon's death rays. All three read as hard geometry, and the
 * shape was blamed each time. Part of it was the shape. But the layer blended with vanilla's
 * {@code ADDITIVE_TRANSPARENCY}, which is {@code ONE, ONE}: it <b>ignores alpha entirely</b>. Every
 * fade written into a vertex's alpha was thrown away and the triangles drew as solid white. The dragon
 * uses {@code LIGHTNING_TRANSPARENCY} — {@code SRC_ALPHA, ONE} — which is still additive but lets
 * alpha say how much. That is what the layer uses now, and it is why alpha is the only fade here.</p>
 *
 * <h2>Attached to the rim as drawn</h2>
 * <p>Everything is placed from {@link MorphRimProfile}: an actual lit point on each rim in each slice
 * of angle around the body, with the normal of the face it lies on. Two earlier placements were not
 * attached. The first was a cylinder sized from the hitboxes, which only fits a player standing up. The
 * second was an outline — the furthest-out radius per slice, interpolated — which follows poses and
 * shapes but floats: between an arm and the torso it jumps from one to the other, and a ray standing on
 * the interpolation stood in the gap on neither.</p>
 *
 * <p>Now a ray stands on a lit point, and the plate runs from lit point to lit point and is not drawn
 * across a gap.</p>
 *
 * <h2>Shining along the surface</h2>
 * <p>A ray points the way the rim is travelling <em>along the surface it is on</em>, tipped a little
 * out of that surface. On an upright body that is straight up the side, as before. On a face that
 * tilts — a head bowed to look down, a body leaning into a crouch — it runs up that face at that face's
 * slant, so the light follows the slant the rim visibly has there. On a face turned toward the rim's
 * travel, where there is no "along" left — the top of a head for the rim going up — it points straight
 * out of the surface, which is up. One formula; no special cases for either end.</p>
 *
 * <p>The plate leans with the surface the same way, lifting toward vertical on faces that face up.</p>
 *
 * <h2>The sweep</h2>
 * <p>On top of that the plate tilts, and the tilt moves: the rim going up starts tilted down and ends
 * tilted up; the rim going down does the opposite. Rays lean further out or back in with it. Each part
 * of the rim runs a little ahead of or behind the sweep, smooth around the body.</p>
 *
 * <h2>Soft both ways, and not fog</h2>
 * <p>A ray is a grid of five columns and six rows: a rounded profile across, an eased falloff along,
 * and a root that begins a little inside the surface at zero. Light on a face turned toward the camera
 * is dimmed — soft light laid over somebody's chest reads as haze, not as light coming off their
 * edge.</p>
 */
public final class MorphSeamLight {

    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static final int BUCKETS = MorphRimProfile.BUCKETS;

    /** The most rays a rim can carry; the config is clamped to it. */
    public static final int MAX_RAYS = 64;

    /**
     * How far ahead of or behind the sweep a part of the rim may run, as a fraction of the rim's
     * travel. A fifth is enough that some of the plate is visibly still tilted down while the rest has
     * come level.
     */
    private static final float SWEEP_LAG = 0.2F;

    /**
     * How far out of the surface a ray is tipped, as a share of its direction along the surface. A
     * quarter is about fourteen degrees: enough to stand off the body, not enough to become a spike.
     */
    private static final float RAY_OUTWARD = 0.25F;

    /** How much the sweep adds to or takes from that tip, per unit of the plate's slope. */
    private static final float RAY_LEAN = 0.8F;

    /** The least a ray is ever tipped out of its surface, so the sweep cannot lay it flat against it. */
    private static final float RAY_MIN_OUTWARD = 0.05F;

    /**
     * How far off the surface a ray's root sits, in blocks, grown with the form. Barely any: the point
     * is that it is on the rim. Just enough that the face under it does not cut the root off.
     */
    private static final float RAY_GAP = 0.03F;

    /**
     * How far above the body's feet the ground fade is allowed to begin.
     *
     * <p>Fixed rather than proportional, because the thing it prevents is fixed: an additive sheet
     * lying <em>on the floor</em>. A form ten times a player's size does not have a floor ten times
     * further away.</p>
     */
    private static final float MAX_GROUND_CLEARANCE = 0.75F;

    /** The longest a ray takes to fade when what it stands on dims, in seconds. See emitRays. */
    private static final float RAY_FALL_SECONDS = 0.04F;

    /** A ray kept out of the floor that ends up shorter than this is not drawn at all. */
    private static final float RAY_SHORTEST = 0.08F;

    /**
     * How much the plate lifts per unit of its surface facing upward. On the top of a head the plate
     * rises at forty-five degrees instead of lying flat across it.
     */
    private static final float PLATE_NORMAL_TILT = 1.0F;

    /** How far a plate's outward direction leans toward "away from the body's axis" over the normal. */
    private static final float PLATE_RADIAL = 0.35F;

    /** How much of a ray on a face turned squarely toward the camera is taken away. */
    private static final float FRONT_DIM = 0.85F;

    /**
     * The same for the plate, lighter, and only when seen from the side. From above, the front of the
     * plate is not over anything but the ground and is half of what makes it a plate; from the side,
     * when it tilts, it is a sheet across the torso.
     */
    private static final float PLATE_FRONT_DIM = 0.65F;

    /**
     * The plate's rings, from the inside out: how far along its outward direction, as a share of its
     * reach, plus a fixed part in blocks grown with the form, and how bright. The innermost is a little
     * inside the surface — hidden, and there so the sheet starts inside the body rather than at a hard
     * edge on it.
     */
    private static final float[] RING_REACH = {0.0F, 0.0F, 0.3F, 0.65F, 1.0F};
    private static final float[] RING_FIXED = {-0.06F, 0.01F, 0.0F, 0.0F, 0.0F};
    private static final float[] RING_ALPHA = {0.25F, 1.0F, 0.4F, 0.12F, 0.0F};

    /**
     * A ray's rows, root to tip: where along its length, how bright, and how wide against its base.
     *
     * <p>Seven, and the brightest a little way <em>up</em> the ray rather than at its root. With the peak
     * at the root, every ray began with a hard bright point on the rim, a row of dots along it; easing
     * up to the peak over the first tenth takes the dot away and leaves light rising off a line.</p>
     */
    private static final float[] ROW_T = {-0.12F, 0.0F, 0.1F, 0.25F, 0.45F, 0.7F, 1.0F};
    private static final float[] ROW_ALPHA = {0.0F, 0.7F, 0.85F, 0.6F, 0.32F, 0.1F, 0.0F};
    private static final float[] ROW_WIDTH = {0.8F, 1.0F, 1.06F, 1.16F, 1.3F, 1.45F, 1.6F};

    /**
     * A ray's columns, edge to edge: where across its half-width, and how bright.
     *
     * <p>Seven, shaped like a bell rather than a tent. Five columns with straight ramps still had a
     * shoulder the eye could find; this falls away gently from the middle and gently into nothing.</p>
     */
    private static final float[] COL_X = {-1.0F, -0.66F, -0.33F, 0.0F, 0.33F, 0.66F, 1.0F};
    private static final float[] COL_ALPHA = {0.0F, 0.28F, 0.72F, 1.0F, 0.72F, 0.28F, 0.0F};

    // The ray map, rebuilt per rim per frame. Render thread only.
    private static final float[] RAY_ANGLE = new float[MAX_RAYS];
    private static final float[] RAY_LENGTH = new float[MAX_RAYS];
    private static final float[] RAY_HALF_WIDTH = new float[MAX_RAYS];
    private static final float[] RAY_GLOW = new float[MAX_RAYS];
    private static final int[] RAY_BUCKET = new int[MAX_RAYS];

    // The plate's per-slice values, likewise.
    private static final float[] SEG_OUT_X = new float[BUCKETS];
    private static final float[] SEG_OUT_Z = new float[BUCKETS];
    private static final float[] SEG_TILT = new float[BUCKETS];
    private static final float[] SEG_STREAK = new float[BUCKETS];
    private static final float[] SEG_FADE = new float[BUCKETS];
    private static final boolean[] SEG_JOINED = new boolean[BUCKETS];

    // One ray's grid, likewise.
    private static final float[] GRID_X = new float[ROW_T.length * COL_X.length];
    private static final float[] GRID_Y = new float[ROW_T.length * COL_X.length];
    private static final float[] GRID_Z = new float[ROW_T.length * COL_X.length];
    private static final float[] GRID_A = new float[ROW_T.length * COL_X.length];

    private MorphSeamLight() {
    }

    /**
     * The sizes and strengths one kind of seam light is drawn at.
     *
     * <p>Two kinds share every line of the drawing: the body's, sized to the form, and the first-person
     * arm's, which is a hand's width from the camera and has to be a flare rather than the same light
     * scaled down — fewer rays, a fraction of the length, barely any plate.</p>
     */
    private record Look(int count, float length, float width, float gap, float reach, float scale,
                        float rayOpacity, float plateOpacity, float rayFrontDim, float plateFrontDim,
                        float jump) {
    }

    /**
     * Draws both rims' plates and rays on a body, if the config wants them and this moment has any.
     *
     * @param rims      the rims' heights, lower then upper
     * @param intensity the same envelope the band is drawn at, so the two rise and fall together
     * @param wearer    whose rim this is, for {@link MorphRimProfile}'s easing
     * @param frame     the body's own space, which the rims and everything recorded about them are in
     * @param crossing  how long the rim is taking over one of its pixels, for how much to smooth
     */
    public static void render(MatrixStack matrices, VertexConsumerProvider consumers,
                              MorphTransition transition, double x, double y, double z, float tickDelta,
                              float[] rims, MorphSway.Rim[] shapes, MorphSway sway, float intensity,
                              UUID wearer, MorphPoseFrame.Frame frame, float crossing) {
        MorphSwayConfig.Style config = MorphSwayConfig.style(transition.style());
        MorphTransitionRenderTypes.seamColour(config.lightRayRgb(transition.secondary()));
        boolean plate = config.seamPlate && config.plateOpacity > 0.0F && config.plateReach > 0.0F;
        boolean rays = config.lightRays && config.lightRayCount > 0
                && config.lightRayOpacity > 0.0F && config.lightRayLength > 0.0F;
        if (!plate && !rays) return;
        if (intensity <= 0.02F) return;

        float tallest = Math.max(MorphTransition.heightOf(transition.from()),
                MorphTransition.heightOf(transition.to()));

        // Grown with the form, never shrunk below a player's: a small form's light is still light.
        float size = Math.max(1.0F, tallest / MorphTransition.PLAYER_HEIGHT);

        Look look = new Look(
                rays ? Math.min(MAX_RAYS, config.lightRayCount) : 0,
                config.lightRayLength * size,
                size,
                RAY_GAP * size,
                config.plateReach * size,
                size,
                rays ? config.lightRayOpacity : 0.0F,
                plate ? config.plateOpacity : 0.0F,
                FRONT_DIM,
                PLATE_FRONT_DIM,
                // Further than a rim moves between two frames, and less than the distance between two
                // parts of a body, so a slice whose point moves this far has changed part.
                0.15F * size);

        MorphRimProfile.Settled profile =
                MorphRimProfile.settle(wearer, transition, look.jump(), crossing, MorphRimProfile.FRAME);

        // Null while the world render is still going: the vertices wait for its end, so clouds and water
        // drawn after the entity pass cannot paint over them. See MorphLateGlow.
        VertexConsumer buffer = MorphLateGlow.deferring()
                ? null
                : consumers.getBuffer(MorphTransitionRenderTypes.seamLight());

        matrices.push();
        matrices.translate(x, y, z);

        // Into the body's own space, where the rims were measured. Standing, this changes nothing; lying
        // down in water, it is what makes a plate stand across the body instead of lying along it.
        matrices.multiplyPositionMatrix(frame.bodyToEntity());
        Matrix4f pose = matrices.peek().getPositionMatrix();

        // The camera, in the same space: in the entity's it sits at minus the translation, because the
        // pose was the camera's view followed by that translation; the body's pose is then undone.
        org.joml.Vector3f camera = frame.entityToBody().transformPosition((float) -x, (float) -y, (float) -z,
                new org.joml.Vector3f());

        draw(buffer, pose, camera.x, camera.y, camera.z, transition, tickDelta, rims, profile,
                frame.bottom(), frame.height(tallest), frame.upright(), intensity, look, config);

        matrices.pop();
    }

    /** How long the arm's rays are, as a share of the body's. A flare, not a sunrise. */
    private static final float ARM_LENGTH_SHARE = 0.18F;

    /** How much smaller everything fixed-size is on the arm: widths, the gap, the plate's inner ring. */
    private static final float ARM_SCALE = 0.3F;

    /** How bright the arm's rays and plate are against the body's. Subtle: this is inches from the eye. */
    private static final float ARM_RAY_OPACITY = 0.6F;
    private static final float ARM_PLATE_OPACITY = 0.4F;

    /** How much of the plate's reach the arm keeps. */
    private static final float ARM_PLATE_REACH = 0.12F;

    /**
     * How much light on a face turned toward the camera the arm loses. Far less than the body's: from
     * behind your own eyes nearly every visible face of your arm is turned toward you, so the body's
     * dimming would take the arm's light away entirely.
     */
    private static final float ARM_FRONT_DIM = 0.35F;

    /**
     * A subtle flare on the first-person arm, standing on the arm's own rims.
     *
     * <p>Drawn straight to its buffer: the hand is drawn after the world, so there is nothing later for
     * it to wait for, and nothing drawn afterwards to paint over it.</p>
     *
     * @param toArmSpace the matrix the arm's clip and band measured in, so the flare stands where they did
     * @param key        whose arm this is, distinct per arm, for the profile's easing
     * @param bottom     where the arm starts along its length, in arm space
     * @param top        where it ends
     */
    public static void renderArm(VertexConsumerProvider consumers, Matrix4f toArmSpace, Object key,
                                 MorphTransition transition, float tickDelta, float[] rims,
                                 float intensity, float crossing, float bottom, float top) {
        MorphSwayConfig.Style config = MorphSwayConfig.style(transition.style());
        MorphTransitionRenderTypes.seamColour(config.lightRayRgb(transition.secondary()));
        boolean plate = config.seamPlate && config.plateOpacity > 0.0F && config.plateReach > 0.0F;
        boolean rays = config.lightRays && config.lightRayCount > 0
                && config.lightRayOpacity > 0.0F && config.lightRayLength > 0.0F;
        if (!plate && !rays) return;
        if (intensity <= 0.02F) return;

        Look look = new Look(
                rays ? Math.max(3, Math.min(MAX_RAYS, config.lightRayCount / 3)) : 0,
                config.lightRayLength * ARM_LENGTH_SHARE,
                ARM_SCALE,
                RAY_GAP * ARM_SCALE,
                config.plateReach * ARM_PLATE_REACH,
                ARM_SCALE,
                rays ? config.lightRayOpacity * ARM_RAY_OPACITY : 0.0F,
                plate ? config.plateOpacity * ARM_PLATE_OPACITY : 0.0F,
                ARM_FRONT_DIM,
                ARM_FRONT_DIM,
                0.05F);

        MorphRimProfile.Settled profile =
                MorphRimProfile.settle(key, transition, look.jump(), crossing, MorphRimProfile.ARM_FRAME);

        // Arm space back to the camera's, and the camera — the origin of that — in arm space.
        Matrix4f pose = new Matrix4f(toArmSpace).invert();
        org.joml.Vector3f camera = toArmSpace.transformPosition(0.0F, 0.0F, 0.0F, new org.joml.Vector3f());

        draw(consumers.getBuffer(MorphTransitionRenderTypes.seamLight()), pose, camera.x, camera.y, camera.z,
                transition, tickDelta, rims, profile, bottom, top, false, intensity, look, config);
    }

    /** Everything both kinds share, in whatever space {@code pose} leads out of. */
    private static void draw(VertexConsumer buffer, Matrix4f pose, float camX, float camY, float camZ,
                             MorphTransition transition, float tickDelta, float[] rims,
                             MorphRimProfile.Settled profile, float bottom, float top, boolean upright,
                             float intensity, Look look, MorphSwayConfig.Style config) {
        float time = transition.ticks() + tickDelta;

        // The rims open from one height and move apart, so their midpoint is where they started and
        // half their separation is how far each has gone.
        float start = (rims[0] + rims[1]) * 0.5F;
        float span = (rims[1] - rims[0]) * 0.5F;

        // Which way round the body faces the camera, flat, for dimming what faces it.
        float flat = MathHelper.sqrt(camX * camX + camZ * camZ);
        float towardX = flat > 1.0e-3F ? camX / flat : 0.0F;
        float towardZ = flat > 1.0e-3F ? camZ / flat : 0.0F;

        for (int index = 0; index < rims.length; index++) {
            // Nothing of this rim is lit anywhere, so there is nothing for its light to stand on.
            if (!profile.any(index)) continue;

            // Lower rim first, travelling down; upper second, travelling up.
            float direction = index == 0 ? -1.0F : 1.0F;

            // How far through its own stretch of body this rim is, 0 where it started to 1 at the end.
            float stretch = index == 0 ? start - bottom : top - start;
            float travel = MathHelper.clamp(span / Math.max(0.05F, stretch), 0.0F, 1.0F);

            Slant slant = new Slant(MorphSway.seedAt(transition), index, direction * config.plateSlant, travel, time);

            buildMap(MorphSway.seedAt(transition), index, look.count(), look.length(), look.width(), time, profile);

            // The light does not paint the floor the body stands on: an additive sheet at ground level
            // reads as a bright ring across the entity's shadow, and the rays beside it as streaks on the
            // same ground. The band is already kept off the shadow for exactly this reason; this is the
            // same rule for the half of the effect that is not the band.
            //
            // Measured by how far this rim's light actually hangs below it, not by the rim's own height —
            // which is what the first attempt got wrong. The plate leans outward along the surface, and
            // on a downward-facing one that tips it under the rim by most of its reach; the lower rim's
            // rays lean downward too, by their length. So the fade has to start while the rim is still
            // that far up, or the far edge of the plate is already through the floor when it begins.
            //
            // Only the rim travelling down, and only while the body is upright: the upper rim's light
            // leans away from the ground, and a body lying down has its own idea of which way is up.
            //
            // The clearance is capped, and on a big form that cap is the whole difference. Both of the
            // measurements it is taken from — the plate's reach and the rays' length — scale with the
            // body wearing them, so a ghast's or a giant's worked out to several blocks and the fade
            // began while the lower rim was still high up its legs. The light went out for most of the
            // descent and the body below simply vanished with nothing to explain it. Keeping the floor
            // clear is a last-half-block job; anything more than that is the fade eating the effect.
            float groundFade = 1.0F;
            if (upright && direction < 0.0F) {
                float plateDrop = look.reach() * (config.plateSlant + PLATE_NORMAL_TILT);
                float clearance = MathHelper.clamp(Math.max(plateDrop, look.length()),
                        0.2F, MAX_GROUND_CLEARANCE);
                groundFade = MathHelper.clamp((rims[index] - bottom) / clearance, 0.0F, 1.0F);
                if (groundFade <= 0.0F) continue;
            }

            if (look.plateOpacity() > 0.0F) {
                float elevation = elevation(rims[index], camX, camY, camZ);

                // The front of the plate is dimmed only as far as the view is from the side.
                float frontDim = look.plateFrontDim() * (1.0F - MathHelper.clamp(elevation * 2.5F, 0.0F, 1.0F));

                emitPlate(buffer, pose, index, profile, slant, look.count(), look.reach(), look.scale(),
                        intensity * look.plateOpacity() * grazing(elevation) * groundFade,
                        towardX, towardZ, frontDim);
            }
            if (look.count() > 0) {
                emitRays(buffer, pose, index, profile, slant, look.count(), direction, look.gap(), upright,
                        intensity * look.rayOpacity() * groundFade, look.rayFrontDim(),
                        camX, camY, camZ, towardX, towardZ);
            }
        }
    }

    /**
     * Lays out this rim's rays from the seed, and finds the lit point each one stands on.
     *
     * <p>Stratified rather than purely random: each ray keeps to its own slice of the circle and only
     * wanders a little within it. Pure randomness clumps, and two rays landing on top of each other read
     * as one ray drawn twice.</p>
     */
    private static void buildMap(int seed, int rim, int count, float length, float size, float time,
                                 MorphRimProfile.Settled profile) {
        float slice = count > 0 ? TWO_PI / count : 0.0F;

        for (int i = 0; i < count; i++) {
            RAY_ANGLE[i] = (i + 0.5F + (random(seed, rim, i, 0) - 0.5F) * 0.6F) * slice;
            RAY_LENGTH[i] = length * (0.45F + 0.55F * random(seed, rim, i, 2));

            // Narrow — wide soft rays standing close together merge into a curtain — but not so narrow
            // that a ray is under a pixel wide at a few blocks off, where it sparkles as it crawls
            // across the pixel grid.
            // A fifth wider than it was, because the bell-shaped profile puts less of its light at the
            // edges than the old ramp did, and the ray would otherwise read as thinner rather than softer.
            RAY_HALF_WIDTH[i] = (0.06F + 0.07F * random(seed, rim, i, 3)) * size;

            // Slow, and each on its own clock, so the rays drift in and out of one another rather
            // than pulsing together. Shallower than it was: breathing down to 30% on top of everything
            // else that moves read as twinkling.
            float speed = 0.04F + 0.08F * random(seed, rim, i, 4);
            float phase = random(seed, rim, i, 5) * TWO_PI;
            float breathe = 0.5F + 0.5F * MathHelper.sin(time * speed + phase);

            RAY_GLOW[i] = (0.35F + 0.65F * random(seed, rim, i, 6)) * (0.55F + 0.45F * breathe);

            // Where a ray finds no lit slice this frame it keeps standing where it last did, fading with
            // that slice, rather than vanishing on the spot and reappearing a frame later.
            int found = profile.litNear(rim, RAY_ANGLE[i]);
            if (found >= 0) profile.rayBucket[rim][i] = found;
            RAY_BUCKET[i] = profile.rayBucket[rim][i];
        }
    }

    private static final float[] NORMAL = new float[3];

    private static void emitPlate(VertexConsumer buffer, Matrix4f pose, int rim, MorphRimProfile.Settled profile,
                                  Slant slant, int count, float reach, float size, float brightness,
                                  float towardX, float towardZ, float frontDim) {
        if (brightness <= 0.003F) return;

        // Which neighbouring slices are the same stretch of rim. Two slices whose points are further
        // apart than their spacing could explain are on different parts of the body — an arm and the
        // torso — and a sheet between them would hang in the gap.
        for (int b = 0; b < BUCKETS; b++) {
            int c = (b + 1) % BUCKETS;
            SEG_JOINED[b] = false;

            if (profile.presence(rim, b) <= 0.02F || profile.presence(rim, c) <= 0.02F) continue;

            float dx = profile.x(rim, c) - profile.x(rim, b);
            float dy = profile.y(rim, c) - profile.y(rim, b);
            float dz = profile.z(rim, c) - profile.z(rim, b);
            float radius = MathHelper.sqrt(profile.x(rim, b) * profile.x(rim, b) + profile.z(rim, b) * profile.z(rim, b));
            float allowed = Math.max(0.15F * size, radius * TWO_PI / BUCKETS * 3.0F);

            SEG_JOINED[b] = dx * dx + dy * dy + dz * dz <= allowed * allowed;
        }

        // A joint that has just closed grows in rather than appearing whole. One that opens goes at
        // once, because a sheet still being drawn across a gap for a tenth of a second is the very thing
        // the joint test exists to prevent.
        float ease = 1.0F - (float) Math.exp(-profile.seconds() / profile.shownSeconds());
        for (int b = 0; b < BUCKETS; b++) {
            float shown = profile.jointShown[rim][b];
            profile.jointShown[rim][b] = SEG_JOINED[b] ? shown + (1.0F - shown) * ease : 0.0F;
        }

        for (int b = 0; b < BUCKETS; b++) {
            float angle = (b + 0.5F) / BUCKETS * TWO_PI;
            float px = profile.x(rim, b);
            float pz = profile.z(rim, b);
            profile.softNormal(rim, b, NORMAL);
            float nx = NORMAL[0];
            float ny = NORMAL[1];
            float nz = NORMAL[2];

            // Outward along the plate: the way the surface faces, flattened, leaned toward away-from-the-
            // axis so that a face pointing straight up still has somewhere to go.
            float radial = MathHelper.sqrt(px * px + pz * pz);
            float rx = radial > 1.0e-4F ? px / radial : MathHelper.cos(angle);
            float rz = radial > 1.0e-4F ? pz / radial : MathHelper.sin(angle);
            float ox = nx + rx * PLATE_RADIAL;
            float oz = nz + rz * PLATE_RADIAL;
            float out = MathHelper.sqrt(ox * ox + oz * oz);
            SEG_OUT_X[b] = out > 1.0e-4F ? ox / out : rx;
            SEG_OUT_Z[b] = out > 1.0e-4F ? oz / out : rz;

            SEG_TILT[b] = MathHelper.clamp(slant.at(angle) + ny * PLATE_NORMAL_TILT, -1.5F, 1.5F);
            SEG_STREAK[b] = streak(angle, count);

            // A slice at the end of a stretch keeps half its light and an isolated one none, so a sheet
            // ends softly where the rim does rather than at a lit edge.
            int previous = Math.floorMod(b - 1, BUCKETS);
            float joined = (profile.jointShown[rim][previous] + profile.jointShown[rim][b]) * 0.5F;

            float front = inFront(nx, nz, towardX, towardZ);
            SEG_FADE[b] = profile.presence(rim, b) * joined * brightness * (1.0F - frontDim * front);
        }

        int rings = RING_ALPHA.length;

        for (int b = 0; b < BUCKETS; b++) {
            if (!SEG_JOINED[b]) continue;

            int c = (b + 1) % BUCKETS;
            if (SEG_FADE[b] <= 0.003F && SEG_FADE[c] <= 0.003F) continue;

            for (int ring = 0; ring < rings - 1; ring++) {
                int next = ring + 1;

                float innerB = distance(ring, reach, size, SEG_STREAK[b]);
                float innerC = distance(ring, reach, size, SEG_STREAK[c]);
                float outerB = distance(next, reach, size, SEG_STREAK[b]);
                float outerC = distance(next, reach, size, SEG_STREAK[c]);

                quad(buffer, pose,
                        plateX(profile, rim, b, innerB), plateY(profile, rim, b, innerB), plateZ(profile, rim, b, innerB),
                        ringAlpha(ring, count, SEG_STREAK[b]) * SEG_FADE[b],
                        plateX(profile, rim, c, innerC), plateY(profile, rim, c, innerC), plateZ(profile, rim, c, innerC),
                        ringAlpha(ring, count, SEG_STREAK[c]) * SEG_FADE[c],
                        plateX(profile, rim, c, outerC), plateY(profile, rim, c, outerC), plateZ(profile, rim, c, outerC),
                        ringAlpha(next, count, SEG_STREAK[c]) * SEG_FADE[c],
                        plateX(profile, rim, b, outerB), plateY(profile, rim, b, outerB), plateZ(profile, rim, b, outerB),
                        ringAlpha(next, count, SEG_STREAK[b]) * SEG_FADE[b]);
            }
        }
    }

    private static float plateX(MorphRimProfile.Settled profile, int rim, int b, float d) {
        return profile.x(rim, b) + SEG_OUT_X[b] * d;
    }

    /** Lifted only outside the surface, so the seam itself stays on the rim. */
    private static float plateY(MorphRimProfile.Settled profile, int rim, int b, float d) {
        return profile.y(rim, b) + SEG_TILT[b] * Math.max(0.0F, d);
    }

    private static float plateZ(MorphRimProfile.Settled profile, int rim, int b, float d) {
        return profile.z(rim, b) + SEG_OUT_Z[b] * d;
    }

    /** How far out a ring sits. The outermost reaches a little further under a ray, so the edge is ragged. */
    private static float distance(int ring, float reach, float size, float streak) {
        float stretch = ring == RING_ALPHA.length - 1 ? 1.0F + 0.5F * streak : 1.0F;
        return reach * RING_REACH[ring] * stretch + RING_FIXED[ring] * size;
    }

    /** A ring's brightness, lifted in streaks where the map has rays and dimmed between them. */
    private static float ringAlpha(int ring, int count, float streak) {
        float alpha = RING_ALPHA[ring];
        if (count <= 0 || ring < 2) return alpha;
        return alpha * (0.6F + 0.8F * streak);
    }

    /**
     * The tilt of the plate at each angle, as rise per block outward, signed.
     *
     * <p>Sweeps from {@code -slope} to {@code +slope} as the rim crosses its stretch of body, eased at
     * both ends. Each angle is pushed ahead of or behind that by two seeded harmonics of whole counts,
     * so the lag closes on itself at the wrap the way the rim's own wave has to, and drifts slowly so
     * the same parts are not always the late ones.</p>
     */
    private record Slant(float slope, float phaseA, float phaseB, float travel, float time) {

        Slant(int seed, int rim, float slope, float travel, float time) {
            this(slope, random(seed, rim, MAX_RAYS, 0) * TWO_PI, random(seed, rim, MAX_RAYS, 1) * TWO_PI,
                    travel, time);
        }

        float at(float angle) {
            if (slope == 0.0F) return 0.0F;

            float lag = SWEEP_LAG * (0.6F * MathHelper.sin(2.0F * angle + phaseA + time * 0.015F)
                    + 0.4F * MathHelper.sin(3.0F * angle + phaseB - time * 0.011F));
            float t = MathHelper.clamp(travel + lag, 0.0F, 1.0F);
            float eased = t * t * (3.0F - 2.0F * t);

            return slope * (eased * 2.0F - 1.0F);
        }
    }

    private static void emitRays(VertexConsumer buffer, Matrix4f pose, int rim, MorphRimProfile.Settled profile,
                                 Slant slant, int count, float direction, float gap, boolean upright,
                                 float brightness, float frontDim,
                                 float camX, float camY, float camZ, float towardX, float towardZ) {
        if (brightness <= 0.003F) return;

        int rows = ROW_T.length;
        int cols = COL_X.length;
        float ease = 1.0F - (float) Math.exp(-profile.seconds() / profile.shownSeconds());
        float fall = 1.0F - (float) Math.exp(-profile.seconds() / Math.min(profile.shownSeconds(), RAY_FALL_SECONDS));

        for (int i = 0; i < count; i++) {
            int b = RAY_BUCKET[i];

            float nx = 0.0F, ny = 0.0F, nz = 0.0F;
            float target = 0.0F;

            if (b >= 0) {
                profile.softNormal(rim, b, NORMAL);
                nx = NORMAL[0];
                ny = NORMAL[1];
                nz = NORMAL[2];

                // Full strength on faces seen edge-on, fading on faces turned toward the camera.
                float front = inFront(nx, nz, towardX, towardZ);
                target = RAY_GLOW[i] * profile.presence(rim, b) * (1.0F - frontDim * front);
            }

            // Eased here as well as upstream, over a time that stretches while the rim is crawling:
            // this last layer catches what the others cannot see, a ray changing slice.
            // Soft on the way in, quick on the way out. A ray fading in slowly reads as light gathering;
            // one fading out slowly reads as light left behind after its source has gone.
            float previous = profile.rayShown[rim][i];
            float shown = previous + (target - previous) * (target < previous ? fall : ease);
            profile.rayShown[rim][i] = shown;

            float glow = shown * brightness;
            if (b < 0 || glow <= 0.003F) continue;

            // The rim's travel, laid onto the surface: straight up an upright face, up the slant of a
            // tilted one, and nothing at all on a face turned to meet it.
            float along = direction * ny;
            float sx = -nx * along;
            float sy = direction - ny * along;
            float sz = -nz * along;

            // Tipped out of the surface, further or less as the sweep says. Where nothing is left along
            // the surface this is all there is, and the ray points straight out of it.
            float slope = slant.at((b + 0.5F) / BUCKETS * TWO_PI);
            float outward = Math.max(RAY_MIN_OUTWARD, RAY_OUTWARD + slope * direction * RAY_LEAN);

            float dx = sx + nx * outward;
            float dy = sy + ny * outward;
            float dz = sz + nz * outward;
            float dirLength = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
            if (dirLength < 1.0e-4F) continue;
            dx /= dirLength;
            dy /= dirLength;
            dz /= dirLength;

            float baseX = profile.x(rim, b) + nx * gap;
            float baseY = profile.y(rim, b) + ny * gap;
            float baseZ = profile.z(rim, b) + nz * gap;

            // A ray heading down stops at the feet rather than running into the floor. Shortened rather
            // than cut, so its fade still finishes: the rows are fractions of its length.
            float reach = RAY_LENGTH[i];
            // Only while the body is upright, because only then is its "down" the floor's. Lying in
            // water, a ray heading toward the feet is heading along the ground, not into it.
            if (upright && dy < -1.0e-3F) {
                reach = Math.min(reach, Math.max(0.0F, baseY) / -dy);
                if (reach < RAY_SHORTEST) continue;
            }

            // Turned about its own length to face the viewer: across the ray is perpendicular to both
            // the ray and the direction it is seen from.
            float viewX = camX - baseX;
            float viewY = camY - baseY;
            float viewZ = camZ - baseZ;
            float ax = dy * viewZ - dz * viewY;
            float ay = dz * viewX - dx * viewZ;
            float az = dx * viewY - dy * viewX;
            float acrossLength = MathHelper.sqrt(ax * ax + ay * ay + az * az);

            // Looking straight down a ray: it is edge-on and has no width to draw.
            if (acrossLength < 1.0e-4F) continue;
            ax /= acrossLength;
            ay /= acrossLength;
            az /= acrossLength;

            for (int row = 0; row < rows; row++) {
                float t = reach * ROW_T[row];
                float centreX = baseX + dx * t;
                float centreY = baseY + dy * t;
                float centreZ = baseZ + dz * t;
                float width = RAY_HALF_WIDTH[i] * ROW_WIDTH[row];
                float alpha = glow * ROW_ALPHA[row];

                for (int col = 0; col < cols; col++) {
                    int cell = row * cols + col;
                    float offset = width * COL_X[col];
                    GRID_X[cell] = centreX + ax * offset;
                    GRID_Y[cell] = centreY + ay * offset;
                    GRID_Z[cell] = centreZ + az * offset;
                    GRID_A[cell] = alpha * COL_ALPHA[col];
                }
            }

            for (int row = 0; row < rows - 1; row++) {
                for (int col = 0; col < cols - 1; col++) {
                    int a = row * cols + col;
                    int bb = a + 1;
                    int c = a + cols + 1;
                    int d = a + cols;

                    quad(buffer, pose,
                            GRID_X[a], GRID_Y[a], GRID_Z[a], GRID_A[a],
                            GRID_X[bb], GRID_Y[bb], GRID_Z[bb], GRID_A[bb],
                            GRID_X[c], GRID_Y[c], GRID_Z[c], GRID_A[c],
                            GRID_X[d], GRID_Y[d], GRID_Z[d], GRID_A[d]);
                }
            }
        }
    }

    /** How strongly the map lights the plate at an angle: the brightest lit ray near it, feathered. */
    private static float streak(float angle, int count) {
        float best = 0.0F;
        float spread = TWO_PI / BUCKETS * 1.5F;

        for (int i = 0; i < count; i++) {
            if (RAY_BUCKET[i] < 0) continue;

            float apart = Math.abs(wrap(angle - RAY_ANGLE[i]));
            if (apart >= spread) continue;

            float t = 1.0F - apart / spread;
            best = Math.max(best, RAY_GLOW[i] * t * t * (3.0F - 2.0F * t));
        }

        return Math.min(1.0F, best);
    }

    /**
     * How much of the plate to show from where the camera is. A zero-thickness sheet seen exactly
     * edge-on collapses to a flickering line of pixels, so it dims toward that angle — not to nothing,
     * since the wave keeps parts of it turned toward the viewer even then.
     */
    private static float grazing(float elevation) {
        return MathHelper.clamp(0.2F + elevation * 4.0F, 0.2F, 1.0F);
    }

    /** How steeply the camera looks at a rim's height: 0 level with it, 1 straight above or below. */
    private static float elevation(float rim, float camX, float camY, float camZ) {
        float up = camY - rim;
        float distance = MathHelper.sqrt(camX * camX + up * up + camZ * camZ);
        return distance < 1.0e-3F ? 1.0F : Math.abs(up) / distance;
    }

    /**
     * How squarely a surface faces the camera, from its normal's flat part: 0 edge-on, away, or facing
     * straight up or down, easing to 1 for a face turned straight toward the viewer.
     */
    private static float inFront(float normalX, float normalZ, float towardX, float towardZ) {
        float t = MathHelper.clamp((normalX * towardX + normalZ * towardZ - 0.2F) / 0.65F, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** An angle difference brought into a half turn either side of zero. */
    private static float wrap(float angle) {
        return angle - TWO_PI * MathHelper.floor((angle + (float) Math.PI) / TWO_PI);
    }

    /**
     * A repeatable number in [0, 1) for one field of one ray of one rim of one change. Hashed rather
     * than drawn from a {@code Random}, so the map is the same every frame without keeping one around.
     */
    private static float random(int seed, int rim, int ray, int field) {
        long h = seed * 0x9E3779B97F4A7C15L
                + rim * 0xC2B2AE3D27D4EB4FL
                + ray * 0x165667B19E3779F9L
                + field * 0xD6E8FEB86659FD93L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (float) (1L << 24);
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose,
                             float x0, float y0, float z0, float a0,
                             float x1, float y1, float z1, float a1,
                             float x2, float y2, float z2, float a2,
                             float x3, float y3, float z3, float a3) {
        vertex(buffer, pose, x0, y0, z0, a0);
        vertex(buffer, pose, x1, y1, z1, a1);
        vertex(buffer, pose, x2, y2, z2, a2);

        vertex(buffer, pose, x0, y0, z0, a0);
        vertex(buffer, pose, x2, y2, z2, a2);
        vertex(buffer, pose, x3, y3, z3, a3);
    }

    /**
     * Into the buffer, or — with no buffer, while deferring — into the late queue, transformed here by
     * hand into the camera space the buffer would have received. By hand rather than through
     * {@code Matrix4f.transform}, which wants a vector object per call, and this runs a few thousand
     * times a frame.
     */
    private static void vertex(VertexConsumer buffer, Matrix4f pose, float x, float y, float z, float alpha) {
        float cx = pose.m00() * x + pose.m10() * y + pose.m20() * z + pose.m30();
        float cy = pose.m01() * x + pose.m11() * y + pose.m21() * z + pose.m31();
        float cz = pose.m02() * x + pose.m12() * y + pose.m22() * z + pose.m32();

        if (buffer != null) {
            // Whichever seam layer the buffer is for; see MorphTransitionRenderTypes#seamVertex.
            MorphTransitionRenderTypes.seamVertex(buffer, cx, cy, cz, alpha);
            return;
        }

        MorphLateGlow.seam(cx, cy, cz, alpha);
    }
}
