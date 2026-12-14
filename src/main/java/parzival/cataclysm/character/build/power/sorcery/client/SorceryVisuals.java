package parzival.cataclysm.character.build.power.sorcery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.style.PowerStyle;
import parzival.cataclysm.character.build.style.client.ClientPowerStyles;
import parzival.cataclysm.character.build.power.sorcery.EnergyBoltEntity;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorceryPower;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.ClashSeen;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.Seen;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;
import parzival.cataclysm.client.render.LateWorldDraw;
import net.minecraft.particle.ParticleTypes;
import parzival.cataclysm.compat.IrisCompat;

/**
 * Sorcery in the world, built out of pixels so it sits in Minecraft rather than on top of it.
 *
 * <p>Every piece is made the same way. A bright core: a cube, or for the beam a tube two pixels square.
 * Round it, a pixel or two out, a translucent second layer, like a skin's. On that layer single pixels
 * flash softly on and off, each in its own time, so it never stands still. Round all of it, a soft glow.
 * And bits of plasma come off it, fall, sway as they go, and cool from white to its colour.</p>
 *
 * <ul>
 *   <li><b>The bolt</b> is held in the hand as a small spinning cube while X is down, grown by middle
 *       mouse; thrown, it goes with a bang, a ring of light and a spray of bits, and a trail behind it as
 *       a hurled weapon has, longer and brighter the harder it was thrown.</li>
 *   <li><b>The beam</b> comes out hard, reaches out from the hand rather than being there at once, and
 *       is lightning with give in it: its tip follows the aim a moment late, so swinging it bends it; it
 *       zig-zags between kinks thrown anew every two ticks. On someone it stays on them and crawls over
 *       their body; on a block it holds where it touched and steps when the aim moves on; branches near
 *       its tip keep grabbing at what is round it. With nothing in range it will not form and sputters
 *       in the hand; let go, or with nothing left to be on, it breaks up and goes out.</li>
 *   <li><b>The bubble</b> is a ball of two-pixel cubes, lit by the faces Minecraft lights a block by,
 *       brighter at its rim. It forms and goes as a sweep from front to back for mischief (Parzival),
 *       pixel by pixel at random for chaos (Kjenta), each pixel fading and drifting as it comes and goes.
 *       A hit ripples over it from where it struck; what it has taken shows as holes and flickering
 *       cracks; broken, it flies apart.</li>
 *   <li><b>The parry</b> is a ring of pixels in front of the hand as it is pressed; whatever it stops, it
 *       jumps to where that struck, facing it, and dissolves there. Held on into the bubble, it goes.</li>
 *   <li><b>The arm</b> that casts crackles with the colour while it holds a bolt or a beam
 *       ({@link SorceryArmGlow} draws the glow on the arm itself; the arcs along it are here), and the
 *       power is seen running down it: bits flow from the shoulder into the hand, a few while a bolt is
 *       held, more while it grows, and a torrent while a beam is out, carrying on along the beam.</li>
 *   <li><b>The stun blast</b> is not another ball: a spinning broken ring of pixels, a blade of light,
 *       with lightning across it and a jagged trail; what it paralyses crackles with it, a broken ring
 *       turning round them. Someone a parry holds has rings of the parrier's colour tightened round
 *       them.</li>
 *   <li><b>The clash</b>: where the locked beams meet (two, or up to five), a great light in all their
 *       colours, arcs thrown off it every tick, rings rolling out of it, a lens flare across the view, and
 *       the view shaking for everyone near, harder the harder it is fought. It starts with a blinding flash
 *       and a wave rolling out over the ground; a strike flashes there, a perfect one with lightning from
 *       the striker's hand; the loser has lightning break into them, and if it kills, a pillar of light
 *       where they stood and their body going up in pixels. With five in it, it swells and shakes and
 *       throws lightning at the ground, and goes off: a white-out, waves rolling out twenty blocks, a
 *       pillar to the sky, a storm of every colour in it.</li>
 *   <li><b>Blasts meeting</b> in the air, or a blast and an arrow, burst like fireworks in every colour
 *       of the two; some of the stars crackle into sparks as they go out.</li>
 *   <li><b>Deaths</b>: killed by a bolt, the body's pixels are blown apart along it, white-hot; killed by
 *       a stun blast, it is frozen in its accent with lightning crawling over it, and shatters.</li>
 *   <li><b>The parry's answer</b>: a tether of lightning from the parrier to whoever is owed it, and a
 *       ring closing round them as the time runs out; the answer a cone of light blasted through them,
 *       no answer a pop that throws them apart.</li>
 *   <li><b>Mending</b>: a beam from each raised hand into the bubble above, splashing light over it.</li>
 * </ul>
 *
 * <p><b>Lightning is a style's</b> (2026-12-12: "try to remove as much of the lighting or electricity effects on the
 * default sorcery effects, i feel as if they dont entirely fit"). Everything above that crackles (the beam's zig-zag
 * and its thread thrown anew, the arcs on the arm and off a clash's light, the forks crawling over the paralysed and
 * across the stun blast, the jagged bolts of strikes and the stun blast's crackling trail) is drawn so only for someone
 * whose style has {@link PowerStyle#lightning} ({@link #electric}). Plainly, nobody's, it is drawn calm: the beam
 * waving smoothly with a thread winding slowly round it, a tether and the beam's branches as soft wisps
 * ({@link #wisp}), the paralysed with motes hanging still round them, the stun blast trailing a thin ribbon, and the
 * rest not at all. What other powers make with these strokes ({@link SorceryStrokes}) is drawn as it was.</p>
 *
 * <p>A beam (only ever in a clash now) shakes its caster's view the whole time, and wind blows off it in
 * bits. Each character has two colours: the main one, and the accent the flashing pixels, sparks and arcs
 * take. An accent too dark to add as light (Mackenzie's black) is drawn on a second layer that darkens
 * instead ({@link #pick}). With LambDynamicLights installed, all of it gives off light
 * ({@link #lights}).</p>
 *
 * <h2>Drawn last, writing no depth</h2>
 * <p>All of it is drawn at {@code WorldRenderEvents.LAST}, after everything else in the world, adding
 * light and writing colour only: depth-tested, so a wall or a body really in front still hides it, but
 * never hiding anything itself. It used to be drawn with the entities on vanilla's lightning layer,
 * which writes depth: a player's skin layer, water and clouds, all drawn after it, found its depth and
 * were not drawn where they were behind it. See {@link LateWorldDraw} for Fabulous and shader packs.</p>
 *
 * <p>That layer culls, so everything solid is wound to face out; the flat things face the camera or are
 * drawn both ways round.</p>
 */
public final class SorceryVisuals {

    /** One pixel of a block. */
    private static final float PX = 1.0F / 16.0F;
    /** The bubble is built of cubes two pixels a side, three for a big one, four for the biggest. */
    private static float voxelFor(float radius) {
        return PX * (radius <= 2.05F ? 2.0F : radius <= 3.05F ? 3.0F : 4.0F);
    }
    /** How long the bubble takes to form, to go when let go of, and to fly apart when broken. */
    private static final float BUBBLE_FORM_TICKS = 6.0F;
    private static final float BUBBLE_FADE_TICKS = 8.0F;
    private static final float SHATTER_TICKS = 14.0F;
    /** How long a parry's ring lasts, dissolving at the end. */
    private static final float PARRY_TICKS = 12.0F;
    /** How long a beam takes to go out. */
    private static final float BEAM_FADE_TICKS = 8.0F;
    /** How long the ring thrown off a cast lasts. */
    private static final float SHOCK_TICKS = 6.0F;
    /** How long a ripple runs over the bubble, and how fast, in radians a tick. */
    private static final float RIPPLE_TICKS = 12.0F;
    private static final float RIPPLE_SPEED = 0.3F;
    /** How far behind its aim the beam's tip is, in seconds: the give that makes it jelly. */
    private static final float TIP_LAG_SECONDS = 0.05F;
    /** The bright pulses running down the beam, in blocks a tick and blocks apart. */
    private static final float PULSE_SPEED = 0.8F;
    private static final float PULSE_LENGTH = 3.0F;
    /** The slower current carrying the pixels of the beam's second layer, in blocks a tick. */
    private static final float CURRENT_SPEED = 0.3F;
    private static final int MAX_BITS = 2000;

    private static final float[] WHITE = {1.0F, 1.0F, 1.0F};
    private static final Vec3d UP = new Vec3d(0.0D, 1.0D, 0.0D);
    /** How Minecraft shades a block's faces: east and west, top and bottom, south and north. */
    private static final float[] SHADE = {0.6F, 0.6F, 1.0F, 0.5F, 0.8F, 0.8F};
    private static final int[][] DIRECTIONS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private static final Random RANDOM = Random.createLocal();
    private static final Vector3f SCRATCH = new Vector3f();

    // -------------------------------------------------------------------------
    // The layer
    // -------------------------------------------------------------------------

    /**
     * Position and colour, adding light by its alpha ({@code SRC_ALPHA, ONE}, lightning's blending), writing
     * colour only. Culled, so the solid shapes show their outsides; nothing is sorted, since adding light
     * comes out the same in any order.
     */
    private static final RenderLayer LAYER = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            1 << 16,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.LIGHTNING_PROGRAM)
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private static final Identifier WHITE_TEXTURE = new Identifier("minecraft", "textures/misc/white.png");

    /**
     * The same under a shader pack, on the eyes program with a white texture, for the reasons the
     * transformation's seam light gives ({@code MorphTransitionRenderTypes}): a pack keeps that program to
     * colour alone, and runs nothing it does not replace.
     */
    private static final RenderLayer LAYER_SHADER_PACK = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery_shader_pack",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,
            1 << 16,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(WHITE_TEXTURE, false, false))
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private static RenderLayer layer() {
        return IrisCompat.shaderPackInUse() ? LAYER_SHADER_PACK : LAYER;
    }

    /**
     * What is held at your own hand in first person, the bolt and the parry's ring (2026-10-21): the same
     * light, never hidden by what it is in. Held up against a wall or the ground, the hand is closer to you
     * than anything in the world it is pushed into, but what it held was drawn in the world, so the wall
     * cut it in half. Depth-tested against nothing, it is drawn whole, as the arm holding it is.
     */
    private static final RenderLayer LAYER_NEAR = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery_near",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            1 << 14,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.LIGHTNING_PROGRAM)
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .depthTest(RenderPhase.ALWAYS_DEPTH_TEST)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private static final RenderLayer LAYER_NEAR_SHADER_PACK = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery_near_shader_pack",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,
            1 << 14,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(WHITE_TEXTURE, false, false))
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .depthTest(RenderPhase.ALWAYS_DEPTH_TEST)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private static RenderLayer nearLayer() {
        return IrisCompat.shaderPackInUse() ? LAYER_NEAR_SHADER_PACK : LAYER_NEAR;
    }

    /**
     * For an accent too dark to add as light: ordinary blending, so it darkens what is behind it. Colour
     * only, like the rest.
     */
    private static final RenderLayer DARK = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery_dark",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            1 << 14,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.COLOR_PROGRAM)
                    .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /** {@link #DARK}, for what is held at your own hand ({@link #LAYER_NEAR}). */
    private static final RenderLayer DARK_NEAR = RenderLayer.of(
            Cataclysm.MOD_ID + ":sorcery_dark_near",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            1 << 12,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.COLOR_PROGRAM)
                    .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                    .depthTest(RenderPhase.ALWAYS_DEPTH_TEST)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /**
     * Our own buffers, one for each layer, so the light and the dark can be filled side by side and drawn
     * when asked (as {@link LateWorldDraw}'s is, and for the same reason under a shader pack).
     */
    private static VertexConsumerProvider.Immediate consumers;
    /** This frame's buffer for dark accents; null outside a frame. */
    @Nullable
    private static VertexConsumer dark;
    /** This frame's buffers for what is held at your own hand, light and dark; null outside a frame. */
    @Nullable
    private static VertexConsumer heldLight;
    @Nullable
    private static VertexConsumer heldDark;
    /** The accent of whatever is being drawn: the flashing pixels on its layer take it. */
    private static float[] accent = WHITE;

    private static VertexConsumerProvider.Immediate consumers() {
        if (consumers == null) {
            Map<RenderLayer, BufferBuilder> buffers = new HashMap<>();
            buffers.put(LAYER, new BufferBuilder(1 << 18));
            buffers.put(LAYER_SHADER_PACK, new BufferBuilder(1 << 18));
            buffers.put(DARK, new BufferBuilder(1 << 14));
            buffers.put(LAYER_NEAR, new BufferBuilder(1 << 14));
            buffers.put(LAYER_NEAR_SHADER_PACK, new BufferBuilder(1 << 14));
            buffers.put(DARK_NEAR, new BufferBuilder(1 << 12));
            consumers = VertexConsumerProvider.immediate(buffers, new BufferBuilder(256));
        }
        return consumers;
    }

    /** The buffer for {@code colour}: the light one, or the dark one for a colour too dark to add. */
    static VertexConsumer pick(VertexConsumer light, float[] colour) {
        return dark != null && Math.max(colour[0], Math.max(colour[1], colour[2])) < 0.25F ? dark : light;
    }

    // -------------------------------------------------------------------------
    // What is in the air
    // -------------------------------------------------------------------------

    /** A bit of plasma come off something. It falls and sways as it goes, cools and fades. */
    private static final class Bit {
        double x, y, z;
        double vx, vy, vz;
        /** Where it was one and two ticks ago, for the streak it leaves. */
        double x1, y1, z1, x2, y2, z2;
        int age;
        int life;
        float[] colour;
        float size;
        float gravity;
        float heat;
        float phase;
        boolean landed;
        /** How much of its speed it keeps a tick, as a firework's star does; -1 for the usual. */
        float drag = -1.0F;
        /** The tick of its life it crackles into white sparks at, -1 for never. */
        int crackleAt = -1;
    }

    private static final ArrayDeque<Bit> BITS = new ArrayDeque<>();

    /** A blast's trail: where it was the last few ticks, oldest first. Outlives the blast while it draws in. */
    private static final class Trail {
        final ArrayDeque<Vec3d> points = new ArrayDeque<>();
        float[] colour = WHITE;
        float[] colour2 = WHITE;
        int kind;
        float charge;
        float momentum;
        /** What is left of it, 1 to 0: a bolt's trail thins as the bolt shrinks. */
        float left = 1.0F;
        int keep = 3;
        int gone;
        /** Whether it is drawn crackling ({@link #electric}): its thrower's style, as it was thrown. */
        boolean electric;
    }

    private static final Map<Integer, Trail> TRAILS = new HashMap<>();

    /** Short-lived flashes: an impact, a parry. */
    private record Flash(Vec3d at, int colour, int start, int length, float size) {
    }

    /** A ring of light thrown off a cast, facing the way it went. */
    private record Shock(Vec3d at, Vec3d normal, int colour, int start, float size) {
    }

    /** A beam going out: where it last was, breaking up and falling away. */
    private record Fade(Vec3d[] path, Vec3d side, Vec3d up, float[] colour, int seed, int start) {
    }

    /** A bubble flying apart, where it broke. */
    private record Shatter(Vec3d centre, float radius, int colour, int start) {
    }

    /** Lightning breaking from a lost clash's meeting point into the loser. */
    private record Strike(Vec3d from, Vec3d to, int colour, int start) {
    }

    /** A pillar of light where someone a clash killed stood. */
    private record Pillar(Vec3d at, int colour, int start) {
    }

    /** Someone paralysed or held, by entity id: by whose colours, until when, and whether it crackles ({@link #electricNow}). */
    private record Mark(int colour, int colour2, int start, int until, boolean electric) {
    }

    private static final Map<Integer, Mark> STUNNED = new HashMap<>();
    private static final Map<Integer, Mark> HELD = new HashMap<>();

    /** A body a stun blast killed: frozen in its accent where it stood, lightning crawling over it, until it shatters. */
    private record Statue(Vec3d base, float width, float height, int colour, int colour2, int start, int seed, boolean electric) {
    }

    /** A wave of light rolling out from something going off: too big for the small rings. */
    private record Wave(Vec3d at, Vec3d normal, int colour, int start, float length, float reach) {
    }

    /** What a hit on a sparring dummy did, in pixel digits rising over it; or, with no text, a dummy healed. */
    private record Number(Vec3d at, String text, int colour, int start, float size) {
    }

    private static final List<Number> NUMBERS = new ArrayList<>();
    private static final float NUMBER_TICKS = 26.0F;

    /** A step on the air: a square of light where the foot pushed off it, turned the way they faced. */
    private record Pad(Vec3d at, float yaw, int colour, int colour2, int start, int seed) {
    }

    private static final List<Pad> PADS = new ArrayList<>();
    private static final float PAD_TICKS = 16.0F;
    /** A pad's size in pixels a side. */
    private static final int PAD_PIXELS = 7;

    /**
     * A clash's beam surging in at whoever let go of it or lost it: whose (its hand is where it starts, if
     * this client has them), where it came from, at whom, from when and for how long.
     */
    private record Lash(int winner, Vec3d from, int target, int start, int length, int colour, int colour2) {
    }

    private static final List<Lash> LASHES = new ArrayList<>();

    private static final List<Statue> STATUES = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    /** How long a body a stun blast killed stays frozen before it shatters. */
    static final int STATUE_TICKS = 16;

    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final List<Shock> SHOCKS = new ArrayList<>();
    private static final List<Fade> FADES = new ArrayList<>();
    private static final List<Shatter> SHATTERS = new ArrayList<>();
    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final List<Pillar> PILLARS = new ArrayList<>();
    private static final float STRIKE_TICKS = 10.0F;
    private static final float PILLAR_TICKS = 30.0F;

    /**
     * The light Sorcery gives off this tick, nearest first: x, y, z and how bright (0 to 15). Read by
     * {@code SorceryDynamicLights} when LambDynamicLights is installed; nothing reads it otherwise.
     */
    private static final List<float[]> LIGHTS = new ArrayList<>();
    private static final int MAX_LIGHTS = 24;

    /** The way the camera faces, this frame. */
    private static Vec3d forward = new Vec3d(0.0D, 0.0D, 1.0D);

    /** The faces of a ball of cubes, worked out once for each size there is. */
    private static final class Shell {
        int count;
        /** The size of its cubes. */
        float voxel;
        /** Each face's middle, from the ball's. */
        float[] x, y, z;
        /** Which way the ball itself faces there. */
        float[] nx, ny, nz;
        byte[] axis, sign;
        int[] id;
        /** When it appears as a chaotic bubble forms, 0 to 1. */
        float[] order;
    }

    private static final Map<Integer, Shell> SHELLS = new HashMap<>();

    private SorceryVisuals() {
    }

    static void clear() {
        BITS.clear();
        TRAILS.clear();
        FLASHES.clear();
        SHOCKS.clear();
        FADES.clear();
        SHATTERS.clear();
        SIGILS.clear();
        STRIKES.clear();
        PILLARS.clear();
        LIGHTS.clear();
        STUNNED.clear();
        HELD.clear();
        STATUES.clear();
        WAVES.clear();
        NUMBERS.clear();
        PADS.clear();
        LASHES.clear();
        SorceryCrystal.clear();
    }

    /** Whether the entity {@code id} is paralysed, as this client was told: its limbs are locked while it is. */
    static boolean stunnedNow(int id) {
        Mark mark = STUNNED.get(id);
        return mark != null && SorceryClient.ticks <= mark.until();
    }

    /**
     * Whether {@code player} is seen from their own eyes: your own player, in first person, with the view
     * really at them. Not in freecam, nor anything else that moves the camera off you: there your hand is
     * where your body is, not where the view is.
     */
    static boolean firstPerson(MinecraftClient client, Entity player) {
        return player == client.player && client.options.getPerspective().isFirstPerson() && client.getCameraEntity() == player;
    }

    /** The light Sorcery gives off this tick; see {@link #LIGHTS}. */
    public static List<float[]> lights() {
        return LIGHTS;
    }

    static void light(List<float[]> into, Vec3d at, float luminance) {
        if (luminance >= 1.0F) into.add(new float[] {(float) at.x, (float) at.y, (float) at.z, Math.min(15.0F, luminance)});
    }

    // -------------------------------------------------------------------------
    // Every tick: bits come off things, bolts lay their trails
    // -------------------------------------------------------------------------

    static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        int ticks = SorceryClient.ticks;
        FLASHES.removeIf(flash -> ticks - flash.start() > flash.length());
        SHOCKS.removeIf(shock -> ticks - shock.start() > SHOCK_TICKS);
        SIGILS.removeIf(sigil -> ticks - sigil.start() > SIGIL_TICKS);
        FADES.removeIf(fade -> ticks - fade.start() > BEAM_FADE_TICKS);
        SHATTERS.removeIf(shatter -> ticks - shatter.start() > SHATTER_TICKS);
        STRIKES.removeIf(strike -> ticks - strike.start() > STRIKE_TICKS);
        PILLARS.removeIf(pillar -> ticks - pillar.start() > PILLAR_TICKS);
        STUNNED.entrySet().removeIf(entry -> ticks > entry.getValue().until() || world.getEntityById(entry.getKey()) == null);
        HELD.entrySet().removeIf(entry -> ticks > entry.getValue().until() || world.getEntityById(entry.getKey()) == null);
        WAVES.removeIf(wave -> ticks - wave.start() > wave.length());
        NUMBERS.removeIf(number -> ticks - number.start() > NUMBER_TICKS);
        PADS.removeIf(pad -> ticks - pad.start() > PAD_TICKS);
        LASHES.removeIf(lash -> ticks - lash.start() > lash.length() + 2);
        STATUES.removeIf(statue -> {
            if (ticks - statue.start() < STATUE_TICKS) return false;
            shatterStatue(statue);
            return true;
        });
        List<float[]> lights = new ArrayList<>();

        for (Map.Entry<Integer, Seen> entry : SorceryClient.SEEN.entrySet()) {
            Seen seen = entry.getValue();
            if (seen.flags == 0 && SorceryClient.flareOf(seen, true) <= 0.0F) continue;
            if (!(world.getEntityById(entry.getKey()) instanceof LivingEntity player)) continue;
            float[] colour = floats(seen.colour);
            float[] colour2 = floats(seen.colour2);
            Vec3d hand = handOf(client, player, 1.0F);
            Vec3d[] arm = armOf(client, player, 1.0F);
            boolean own = player == client.player;
            // Your own arm in first person is right by your eyes: what runs down it is drawn to its size.
            float fed = firstPerson(client, player)
                    ? 0.83F * SorceryHand.scale(client, player.getMainArm(), 1.0F) : 1.0F;

            float flare = SorceryClient.flareOf(seen, true);
            if (flare > 0.05F) {
                for (int i = 0, count = 1 + Math.round(flare * 3.0F); i < count; i++) feed(arm, i % 2 == 0 ? colour : colour2, 1.0F, fed);
                light(lights, hand, 8.0F * flare);
            }

            if ((seen.flags & Sorcery.SMASHING) != 0) {
                // Diving: a comet's tail of bits streaming up off the body, and the air torn behind it.
                Box box = player.getBoundingBox();
                for (int i = 0; i < 6; i++) {
                    Vec3d at = new Vec3d(box.minX + RANDOM.nextDouble() * box.getXLength(), box.minY + RANDOM.nextDouble() * box.getYLength(),
                            box.minZ + RANDOM.nextDouble() * box.getZLength());
                    bit(at, new Vec3d(RANDOM.nextGaussian() * 0.03D, 0.3D + RANDOM.nextDouble() * 0.4D, RANDOM.nextGaussian() * 0.03D),
                            i % 3 == 0 ? colour2 : i % 3 == 1 ? colour : WHITE, 0.0F, 4 + RANDOM.nextInt(4), 1.0F + RANDOM.nextInt(2), 1.0F);
                }
                light(lights, player.getPos(), 12.0F);
            }

            if ((seen.flags & Sorcery.LOADED) != 0) {
                // The power comes down the arm into the hand: a trickle while it is held, a stream while it
                // grows. Full, it drips.
                float charge = chargeOf(seen);
                if ((seen.flags & Sorcery.CHARGING) != 0) {
                    for (int i = 0, count = 2 + Math.round(charge * 3.0F); i < count; i++) {
                        feed(arm, i % 3 == 0 ? colour2 : colour, 0.85F, fed);
                    }
                } else if (RANDOM.nextInt(3) == 0) {
                    feed(arm, colour, 0.6F, fed);
                }
                if (charge >= 0.99F && RANDOM.nextInt(3) == 0) bit(hand, spread(0.04D), colour, 0.02F, 14, 1.0F, 0.9F);
                light(lights, hand, 6.0F + 6.0F * charge);
            }

            if ((seen.flags & Sorcery.BUBBLE) != 0) {
                Vec3d centre = player.getBoundingBox().getCenter();
                light(lights, centre, 8.0F);
                // Changing size: sparks thrown off its surface as it grows, sucked into it as it shrinks.
                if ((seen.flags & Sorcery.RESIZING) != 0) {
                    boolean grows = seen.resizeDirection >= 0;
                    for (int i = 0; i < 4; i++) {
                        Vec3d out = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
                        if (out.lengthSquared() < 1.0E-4D) continue;
                        out = out.normalize();
                        Vec3d from = centre.add(out.multiply(seen.bubbleRadius + (grows ? 0.0D : 0.6D)));
                        bit(from, out.multiply(grows ? 0.06D : -0.075D), colour2, 0.0F, grows ? 6 : 8, 1.0F, 1.0F);
                    }
                }
                // Everything poured into it: power streaming up both beams, splashing out over its inside where
                // they touch and running round it, and none of it ever going out through it.
                if ((seen.flags & Sorcery.MENDING) != 0) {
                    light(lights, centre, 15.0F);
                    double inner = Math.max(0.2D, seen.bubbleRadius - MEND_SHORT);
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3d from = mendHand(client, player, side, 1.0F);
                        Vec3d out = mendDirection(player, side, 1.0F);
                        Vec3d touch = centre.add(out.multiply(inner));
                        Vec3d up = touch.subtract(from);
                        if (up.lengthSquared() < 1.0E-4D) continue;
                        double length = up.length();
                        for (int i = 0; i < 4; i++) {
                            float along = RANDOM.nextFloat() * 0.7F;
                            double speed = Math.min(0.3D, length * (1.0F - along) / 4.0D);
                            bit(from.lerp(touch, along), up.normalize().multiply(speed), i % 2 == 0 ? colour : colour2, 0.0F, 3, 1.0F, 1.0F);
                        }
                        for (int i = 0; i < 5; i++) {
                            // Round the inside of the shell from where the beam touches: short-lived, never out of it.
                            Vec3d across = spread(1.0D).crossProduct(out);
                            if (across.lengthSquared() < 1.0E-4D) continue;
                            bit(touch, across.normalize().multiply(0.05D + RANDOM.nextDouble() * 0.04D), i % 2 == 0 ? colour2 : WHITE,
                                    0.0F, 4 + RANDOM.nextInt(3), 1.0F, 1.0F);
                        }
                        light(lights, touch, 13.0F);
                    }
                }
            }

            Vec3d[] path = seen.path;
            if ((seen.flags & Sorcery.BEAM) != 0 && path != null && path.length > 1) {
                // Fed without a break: power pours down the arm into the hand, and runs on along the beam.
                for (int i = 0; i < 4; i++) feed(arm, i % 2 == 0 ? colour : colour2, 1.0F, fed);
                for (int i = 0; i < 4; i++) {
                    int at = RANDOM.nextInt(Math.max(1, path.length * 7 / 10));
                    Vec3d along = path[Math.min(path.length - 1, at + 2)].subtract(path[at]);
                    if (along.lengthSquared() < 1.0E-6D) continue;
                    bit(path[at].add(spread(0.08D)), along.normalize().multiply(0.6D + RANDOM.nextDouble() * 0.4D),
                            i % 2 == 0 ? colour : colour2, 0.0F, 2 + RANDOM.nextInt(3), 1.0F, 1.0F);
                }
                for (int i = 0; i < path.length; i += 20) light(lights, path[i], 10.0F);
                light(lights, path[path.length - 1], seen.beamHit ? 13.0F : 9.0F);

                // Wind off the beam: bits blown out sideways from it, the way the wind pushes everything.
                for (int i = 0; i < 3; i++) {
                    Vec3d at = path[RANDOM.nextInt(path.length)];
                    Vec3d out = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian() * 0.5D, RANDOM.nextGaussian());
                    if (out.lengthSquared() < 1.0E-4D) continue;
                    bit(at, out.normalize().multiply(0.35D + RANDOM.nextDouble() * 0.25D), mix(colour, 0.6F), 0.0F,
                            3 + RANDOM.nextInt(3), 1.0F, 0.5F);
                }

                // Plasma slithering off along it, and pouring out of the meeting point.
                for (int i = 0, count = 1 + path.length / 30; i < count; i++) {
                    Vec3d at = path[1 + RANDOM.nextInt(path.length - 1)];
                    bit(at, new Vec3d(RANDOM.nextGaussian() * 0.015D, RANDOM.nextDouble() * 0.02D, RANDOM.nextGaussian() * 0.015D),
                            i % 2 == 0 ? colour : colour2, 0.018F, 10 + RANDOM.nextInt(12), 1.0F, 0.8F);
                }
                Vec3d tip = path[path.length - 1];
                for (int i = 0; i < 4; i++) {
                    bit(tip, new Vec3d(RANDOM.nextGaussian() * 0.1D, 0.04D + RANDOM.nextDouble() * 0.12D, RANDOM.nextGaussian() * 0.1D),
                            i % 2 == 0 ? colour : colour2, 0.03F, 14 + RANDOM.nextInt(14), 1.0F + RANDOM.nextInt(2), 1.0F);
                }
            }
        }

        // Each clash: rings rolling out of where its beams meet, bits pouring out, and everyone near (not in it:
        // those feel it on their own client) feels it, harder the harder it is fought; swelling to go off, all
        // of it more, and lightning thrown down at the ground round it.
        for (ClashSeen clash : SorceryClient.CLASHES.values()) {
            if(clash.wardBeam)continue; // The ward renderer supplies ripples at this hand beam's endpoint.
            Vec3d point = clash.point;
            float swelling = clash.overloaded(0.0F);
            light(lights, point, 15.0F);
            float breath = clash.breath(0.0F);
            if (client.player != null && !clash.has(client.player.getId())) {
                CataclysmScreenShakeClient.addShake(point, (0.3F + 0.5F * clash.struggle + 2.0F * swelling) * (1.0F - 0.8F * breath),
                        16.0F + 24.0F * swelling, 3);
            }
            if (breath > 0.0F) {
                // The breath: light drawn in from all round into its heart.
                int[] drawn = membersColours(clash);
                for (int i = 0; i < 14; i++) {
                    Vec3d from = point.add(randomDirection().multiply(5.0D + RANDOM.nextDouble() * 4.0D));
                    int life = 5 + RANDOM.nextInt(3);
                    Bit bit = bit(from, point.subtract(from).multiply(1.0D / life), floats(drawn.length > 0 ? drawn[i % drawn.length] : 0xFFFFFF),
                            0.0F, life, 1.0F + RANDOM.nextInt(2), 1.0F);
                    bit.drag = 1.0F;
                }
            }
            int[] colours = membersColours(clash);
            int every = swelling > 0.0F ? 3 : 8;
            if (ticks % every == 0 && colours.length > 0) {
                Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
                SHOCKS.add(new Shock(point, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP,
                        colours[(ticks / every) % colours.length], ticks, 1.4F + 2.5F * swelling));
            }
            for (int i = 0, count = 1 + Math.round(clash.struggle * 3.0F + swelling * 8.0F); i < count && colours.length > 0; i++) {
                bit(point, spread(0.3D + 0.5D * swelling), floats(colours[i % colours.length]), 0.0F, 5 + RANDOM.nextInt(6),
                        1.0F + RANDOM.nextInt(2), 1.0F);
            }
        }

        // The paralysed crackle; the held glow faintly.
        for (Map.Entry<Integer, Mark> entry : STUNNED.entrySet()) {
            if (!(world.getEntityById(entry.getKey()) instanceof LivingEntity living)) continue;
            Box box = living.getBoundingBox();
            Vec3d at = new Vec3d(box.minX + RANDOM.nextDouble() * box.getXLength(), box.minY + RANDOM.nextDouble() * box.getYLength(),
                    box.minZ + RANDOM.nextDouble() * box.getZLength());
            bit(at, spread(0.08D), floats(entry.getValue().colour2()), 0.0F, 3 + RANDOM.nextInt(3), 1.0F, 1.0F);
            light(lights, box.getCenter(), 6.0F);
        }
        for (Map.Entry<Integer, Mark> entry : HELD.entrySet()) {
            if (world.getEntityById(entry.getKey()) instanceof LivingEntity living) light(lights, living.getBoundingBox().getCenter(), 5.0F);
        }

        // Blasts: where each has been, a bang when it is new, and now and then a bit shed.
        Set<Integer> flying = new HashSet<>();
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof EnergyBoltEntity bolt)) continue;
            flying.add(bolt.getId());
            Trail trail = TRAILS.get(bolt.getId());
            if (trail == null) {
                trail = new Trail();
                trail.electric = electric(bolt.getOwner() != null ? bolt.getOwner().getId() : -1);
                TRAILS.put(bolt.getId(), trail);
                if (bolt.age < 4) thrown(client, bolt);
            }
            trail.kind = bolt.kind();
            trail.colour = floats(bolt.colour());
            trail.colour2 = floats(bolt.colour2());
            trail.charge = bolt.charge();
            trail.momentum = bolt.momentum();
            trail.left = 1.0F - MathHelper.clamp(bolt.age / (float) bolt.lifeTicks(), 0.0F, 1.0F);
            boolean stun = bolt.kind() == EnergyBoltEntity.KIND_STUN;
            // Longer for a bigger bolt; a fast one covers more ground a tick, so fewer ticks of it.
            trail.keep = stun ? 3 : Math.max(2, 3 + Math.round(bolt.charge() * 2.0F) - Math.round(bolt.momentum()));
            trail.points.addLast(bolt.getPos());
            while (trail.points.size() > trail.keep) trail.points.pollFirst();
            light(lights, bolt.getPos(), stun ? 9.0F : (10.0F + 4.0F * bolt.charge()) * Math.max(0.3F, trail.left));
            if (stun) {
                // Sparks snapping off it.
                if (RANDOM.nextInt(2) == 0) bit(bolt.getPos(), spread(0.2D), trail.colour2, 0.0F, 3, 1.0F, 1.0F);
            } else if (RANDOM.nextFloat() < (0.3F + 0.4F * bolt.charge()) * trail.left) {
                bit(bolt.getPos(), bolt.getVelocity().multiply(0.04D).add(spread(0.05D)),
                        RANDOM.nextInt(3) == 0 ? trail.colour2 : trail.colour, 0.02F, 10 + RANDOM.nextInt(8), 1.0F, 0.9F);
            }
        }
        // A blast that has gone: its trail draws in to where it ended.
        TRAILS.entrySet().removeIf(entry -> {
            if (flying.contains(entry.getKey())) return false;
            Trail trail = entry.getValue();
            if (trail.points.isEmpty() || ++trail.gone > trail.keep) return true;
            trail.points.addLast(trail.points.peekLast());
            trail.points.pollFirst();
            return false;
        });

        List<Bit> sparks = new ArrayList<>();
        Iterator<Bit> bits = BITS.iterator();
        while (bits.hasNext()) {
            Bit bit = bits.next();
            if (++bit.age >= bit.life) {
                bits.remove();
                continue;
            }
            move(world, bit);
            if (bit.age == bit.crackleAt) {
                // A firework star crackling: a few white sparks snapping off it.
                for (int i = 0; i < 3; i++) {
                    Bit spark = new Bit();
                    spark.x = spark.x1 = spark.x2 = bit.x;
                    spark.y = spark.y1 = spark.y2 = bit.y;
                    spark.z = spark.z1 = spark.z2 = bit.z;
                    Vec3d out = spread(0.25D);
                    spark.vx = out.x;
                    spark.vy = out.y;
                    spark.vz = out.z;
                    spark.life = 4 + RANDOM.nextInt(3);
                    spark.colour = WHITE;
                    spark.size = 1.0F;
                    spark.heat = 1.0F;
                    spark.drag = 0.8F;
                    sparks.add(spark);
                }
            }
        }
        for (Bit spark : sparks) {
            if (BITS.size() >= MAX_BITS) BITS.pollFirst();
            BITS.addLast(spark);
        }

        // Flashes light up for as long as they last; a pillar, brightest of all.
        for (Flash flash : FLASHES) {
            float left = 1.0F - (ticks - flash.start()) / (float) Math.max(1, flash.length());
            if (flash.size() >= 1.0F) light(lights, flash.at(), 14.0F * left);
        }
        for (Pillar pillar : PILLARS) light(lights, pillar.at().add(0.0D, 1.0D, 0.0D), 15.0F * (1.0F - (ticks - pillar.start()) / PILLAR_TICKS));
        for (Wave wave : WAVES) light(lights, wave.at(), 12.0F * (1.0F - (ticks - wave.start()) / Math.max(1.0F, wave.length())));

        SorceryCrystal.tick(client, lights);

        // The nearest few, for the dynamic lights.
        if (client.player != null && lights.size() > MAX_LIGHTS) {
            Vec3d eye = client.player.getEyePos();
            lights.sort((a, b) -> Double.compare(eye.squaredDistanceTo(a[0], a[1], a[2]), eye.squaredDistanceTo(b[0], b[1], b[2])));
        }
        LIGHTS.clear();
        LIGHTS.addAll(lights.subList(0, Math.min(MAX_LIGHTS, lights.size())));
    }

    /**
     * A bit of power running down the arm into the hand, arriving as it goes out. They start anywhere
     * round the arm, not on one line, and draw together at the hand.
     */
    private static void feed(Vec3d[] arm, float[] colour, float heat, float size) {
        Vec3d from = arm[0].lerp(arm[1], RANDOM.nextFloat() * 0.8F).add(spread(0.55D * size));
        int life = 3 + RANDOM.nextInt(4);
        Vec3d to = arm[1].add(spread(0.08D * size));
        bit(from, to.subtract(from).multiply(1.0D / life), colour, 0.0F, life, size, heat);
    }

    /**
     * A blast just thrown. A bolt: a ring of light where it left, a flash, bits sprayed after it, and for
     * whoever threw a big or hard one, a jolt of the view. A stun blast: a small sharp ring in the accent
     * and a crackle. The bangs are the server's.
     */
    private static void thrown(MinecraftClient client, EnergyBoltEntity bolt) {
        if (bolt.getOwner() != null) SorceryClient.flare(bolt.getOwner().getId(), 1.0F, false);
        Vec3d velocity = bolt.getVelocity();
        Vec3d direction = velocity.lengthSquared() > 1.0E-6D ? velocity.normalize() : UP;
        Vec3d at = bolt.getPos();
        float[] colour = floats(bolt.colour());
        float[] colour2 = floats(bolt.colour2());
        if (bolt.kind() == EnergyBoltEntity.KIND_STUN) {
            SHOCKS.add(new Shock(at, direction, bolt.colour2(), SorceryClient.ticks, 0.3F));
            flash(at, bolt.colour2(), 3, 0.5F);
            for (int i = 0; i < 8; i++) {
                bit(at, direction.multiply(0.1D).add(spread(0.35D)), i % 2 == 0 ? colour2 : WHITE, 0.0F, 3 + RANDOM.nextInt(3), 1.0F, 1.0F);
            }
            return;
        }
        float power = Math.min(1.0F, bolt.charge() + bolt.momentum() * 0.6F);
        SHOCKS.add(new Shock(at, direction, bolt.colour(), SorceryClient.ticks, 0.35F + 0.65F * power));
        flash(at, bolt.colour(), 3 + Math.round(power * 3.0F), 0.5F + 0.9F * power);
        for (int i = 0, count = 6 + Math.round(power * 14.0F); i < count; i++) {
            bit(at, direction.multiply(0.08D + RANDOM.nextDouble() * 0.2D).add(spread(0.1D + 0.25D * power)),
                    i % 3 == 0 ? colour2 : colour, 0.025F, 8 + RANDOM.nextInt(12), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
        }
        if (bolt.getOwner() == client.player && client.player != null && power > 0.35F) {
            CataclysmScreenShakeClient.addShake(client.player.getEyePos(), 0.15F + 0.55F * power, 8.0F, 4 + Math.round(power * 4.0F));
        }
    }

    private static void move(ClientWorld world, Bit bit) {
        bit.x2 = bit.x1;
        bit.y2 = bit.y1;
        bit.z2 = bit.z1;
        bit.x1 = bit.x;
        bit.y1 = bit.y;
        bit.z1 = bit.z;
        if (bit.landed) return;

        bit.vy -= bit.gravity;
        if (bit.drag >= 0.0F) {
            bit.vx *= bit.drag;
            bit.vy *= bit.drag;
            bit.vz *= bit.drag;
        } else if (bit.gravity > 0.0F) {
            // Falling: slowed by the air, and swaying from side to side as it goes.
            bit.vx *= 0.94D;
            bit.vy *= 0.96D;
            bit.vz *= 0.94D;
            double sway = 0.012D * MathHelper.sin(bit.age * 0.9F + bit.phase);
            bit.vx += sway * MathHelper.cos(bit.phase);
            bit.vz += sway * MathHelper.sin(bit.phase);
        }
        bit.x += bit.vx;
        bit.y += bit.vy;
        bit.z += bit.vz;

        if (bit.gravity > 0.0F) {
            BlockPos pos = BlockPos.ofFloored(bit.x, bit.y, bit.z);
            if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
                // Landed: it stays where it was and goes out.
                bit.landed = true;
                bit.x = bit.x1;
                bit.y = bit.y1;
                bit.z = bit.z1;
                bit.life = Math.min(bit.life, bit.age + 6);
            }
        }
    }

    private static Bit bit(Vec3d at, Vec3d velocity, float[] colour, float gravity, int life, float size, float heat) {
        if (BITS.size() >= MAX_BITS) BITS.pollFirst();
        Bit bit = new Bit();
        bit.x = bit.x1 = bit.x2 = at.x;
        bit.y = bit.y1 = bit.y2 = at.y;
        bit.z = bit.z1 = bit.z2 = at.z;
        bit.vx = velocity.x;
        bit.vy = velocity.y;
        bit.vz = velocity.z;
        bit.life = life;
        bit.colour = colour;
        bit.size = size;
        bit.gravity = gravity;
        bit.heat = heat;
        bit.phase = RANDOM.nextFloat() * MathHelper.TAU;
        BITS.addLast(bit);
        return bit;
    }

    private static Vec3d spread(double size) {
        return new Vec3d((RANDOM.nextDouble() - 0.5D) * size, (RANDOM.nextDouble() - 0.5D) * size,
                (RANDOM.nextDouble() - 0.5D) * size);
    }

    // -------------------------------------------------------------------------
    // Moments, as the server tells them
    // -------------------------------------------------------------------------

    static void flash(Vec3d at, int colour, int length, float size) {
        FLASHES.add(new Flash(at, colour, SorceryClient.ticks, length, size));
    }

    /** A ring of light thrown off, facing {@code normal}; for {@link SorceryCrystal}. */
    static void shock(Vec3d at, Vec3d normal, int colour, int start, float size) {
        SHOCKS.add(new Shock(at, normal, colour, start, size));
    }

    /** A wave of light rolling out; for {@link SorceryCrystal}. */
    static void wave(Vec3d at, Vec3d normal, int colour, int start, float length, float reach) {
        WAVES.add(new Wave(at, normal, colour, start, length, reach));
    }

    /** Three jagged bolts of lightning from {@code from} to {@code to}, a moment long; for {@link SorceryCrystal}. */
    static void strike(Vec3d from, Vec3d to, int colour, int start) {
        addStrike(new Strike(from, to, colour, start));
    }

    /** A strike, unless what is being made now is calm ({@link #electricNow}). */
    private static void addStrike(Strike strike) {
        if (electricNow) STRIKES.add(strike);
    }

    /** A column of light shooting up from {@code at}, as the overload's; for {@link SorceryStrokes}. */
    static void pillar(Vec3d at, int colour, int start) {
        PILLARS.add(new Pillar(at, colour, start));
    }

    /** A bit, as {@link #bit}, with its drag (-1 for the usual) and the tick of its life it crackles at (-1 never). */
    static void bit(Vec3d at, Vec3d velocity, float[] colour, float gravity, int life, float size, float heat, float drag, int crackleAt) {
        Bit bit = bit(at, velocity, colour, gravity, life, size, heat);
        bit.drag = drag;
        bit.crackleAt = crackleAt;
    }

    /** Bits thrown out from a point, arcing and falling. */
    static void burst(Vec3d at, int colour, int count, double speed) {
        float[] rgb = floats(colour);
        for (int i = 0; i < count; i++) {
            Vec3d direction = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
            if (direction.lengthSquared() < 1.0E-4D) continue;
            Vec3d velocity = direction.normalize().multiply(speed * (0.4D + 0.6D * RANDOM.nextDouble()))
                    .add(0.0D, speed * 0.3D, 0.0D);
            bit(at, velocity, rgb, 0.025F, 10 + RANDOM.nextInt(14), i % 4 == 0 ? 2.0F : 1.0F, 0.9F);
        }
    }

    /**
     * {@code Sorcery.EVENT_FLAIR}: a sorcerer's flourish on a weapon's own ability. A flash in the hand, a
     * ring thrown off ahead, and a fan of light swept across in front, side to side, in both their
     * colours, its bits drifting on the way it was cast and crackling as they go.
     */
    static void flair(Vec3d hand, Vec3d look, int colour, int colour2) {
        Vec3d ahead = look.lengthSquared() < 1.0E-6D ? new Vec3d(0.0D, 0.0D, 1.0D) : look.normalize();
        Vec3d side = ahead.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
        side = side.lengthSquared() < 1.0E-6D ? new Vec3d(1.0D, 0.0D, 0.0D) : side.normalize();
        Vec3d up = side.crossProduct(ahead).normalize();
        float[] main = floats(colour);
        float[] accent = floats(colour2);
        flash(hand, colour, 4, 0.8F);
        shock(hand.add(ahead.multiply(0.4D)), ahead, colour, SorceryClient.ticks, 0.9F);
        int count = 22;
        double tilt = (RANDOM.nextDouble() - 0.5D) * 0.8D;
        for (int i = 0; i < count; i++) {
            double t = i / (double) (count - 1);
            double angle = (t - 0.5D) * Math.PI * 0.85D;
            Vec3d across = side.multiply(Math.sin(angle)).add(up.multiply(Math.sin(angle) * tilt));
            Vec3d out = ahead.multiply(Math.cos(angle)).add(across).normalize();
            Vec3d from = hand.add(out.multiply(0.7D + RANDOM.nextDouble() * 0.15D));
            Vec3d velocity = out.multiply(0.05D + RANDOM.nextDouble() * 0.04D).add(ahead.multiply(0.04D));
            bit(from, velocity, i % 3 == 0 ? accent : main, 0.0F, 7 + RANDOM.nextInt(6), i % 5 == 0 ? 2.0F : 1.2F, 1.0F,
                    0.86F, 3 + RANDOM.nextInt(4));
        }
        for (int i = 0; i < 6; i++) {
            Vec3d velocity = ahead.multiply(0.12D + RANDOM.nextDouble() * 0.1D)
                    .add(RANDOM.nextGaussian() * 0.03D, RANDOM.nextGaussian() * 0.03D, RANDOM.nextGaussian() * 0.03D);
            bit(hand, velocity, accent, 0.01F, 6 + RANDOM.nextInt(5), 1.0F, 1.0F);
        }
    }

    /** A hit on the bubble: a ripple from where it struck, and a spray of bits there. */
    static void ripple(Seen seen, LivingEntity player, Vec3d at) {
        Vec3d centre = player.getBoundingBox().getCenter();
        Vec3d from = at.subtract(centre);
        if (from.lengthSquared() < 1.0E-4D) from = player.getRotationVector();
        from = from.normalize();
        int slot = seen.nextRipple++ & 3;
        seen.rippleFrom[slot] = from;
        seen.rippleAt[slot] = SorceryClient.ticks;
        burst(centre.add(from.multiply(seen.bubbleRadius)), seen.colour, 6, 0.15D);
    }

    /** The bubble broken: it flies apart where it was, and some of its pixels fall as bits. */
    static void shatter(Seen seen, Vec3d centre) {
        SHATTERS.add(new Shatter(centre, seen.bubbleRadius, seen.colour, SorceryClient.ticks));
        Shell shell = shell(seen.bubbleRadius);
        float[] colour = floats(seen.colour);
        for (int f = 0; f < shell.count; f++) {
            if (noise(shell.id[f], 0x5A77E) > 0.03F) continue;
            double speed = 0.05D + RANDOM.nextDouble() * 0.12D;
            Vec3d out = new Vec3d(shell.nx[f] * speed, shell.ny[f] * speed + 0.05D, shell.nz[f] * speed);
            bit(centre.add(shell.x[f], shell.y[f], shell.z[f]), out, colour, 0.03F, 14 + RANDOM.nextInt(16), 2.0F, 0.8F);
        }
    }

    /** The beam has come out: a ring of light thrown off the hand along the look, and a spray of bits. */
    static void beamOut(Seen seen, LivingEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d hand = handOf(client, player, 1.0F);
        Vec3d look = player.getRotationVec(1.0F);
        SHOCKS.add(new Shock(hand, look, seen.colour, SorceryClient.ticks, 0.6F));
        flash(hand, seen.colour, 4, 0.9F);
        float[] colour = floats(seen.colour);
        for (int i = 0; i < 12; i++) {
            bit(hand, look.multiply(0.1D + RANDOM.nextDouble() * 0.15D).add(spread(0.2D)), colour, 0.025F,
                    8 + RANDOM.nextInt(10), 1.0F, 1.0F);
        }
    }

    /**
     * Beams locked: a blinding flash where they met (the first meeting brighter still, a wave rolling out
     * over the ground from it), rings in their colours, a spray, and the ground shakes.
     */
    static void clashed(Vec3d point, int[] colours, boolean opening) {
        float size = opening ? 1.6F : 1.0F;
        int first = colours.length > 0 ? colours[0] : 0xFFFFFF;
        int second = colours.length > 2 ? colours[2] : first;
        flash(point, 0xFFFFFF, opening ? 16 : 10, 5.0F * size);
        flash(point, first, 12, 3.5F * size);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        SHOCKS.add(new Shock(point, facing, 0xFFFFFF, SorceryClient.ticks, 2.0F * size));
        SHOCKS.add(new Shock(point, facing, second, SorceryClient.ticks + 2, 3.0F * size));
        if (opening) {
            WAVES.add(new Wave(point, UP, first, SorceryClient.ticks, 14.0F, 9.0F));
            WAVES.add(new Wave(point, UP, second, SorceryClient.ticks + 3, 16.0F, 6.0F));
        }
        burst(point, 0xFFFFFF, 50, 0.5D);
        for (int i = 0; i < colours.length; i += 2) burst(point, colours[i], 16, 0.45D);
        CataclysmScreenShakeClient.addShake(point, opening ? 1.6F : 0.8F, 28.0F, opening ? 18 : 10);
    }

    /** Someone threw themselves into a clash: lightning from their hand into the meeting point, a flash, a ring. */
    static void joined(Vec3d point, Vec3d hand, int[] colours) {
        int theirs = colours.length >= 2 ? colours[colours.length - 2] : 0xFFFFFF;
        addStrike(new Strike(hand, point, theirs, SorceryClient.ticks));
        flash(point, 0xFFFFFF, 10, 4.0F);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
        SHOCKS.add(new Shock(point, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP, theirs, SorceryClient.ticks, 2.6F));
        burst(point, theirs, 40, 0.45D);
        CataclysmScreenShakeClient.addShake(point, 1.0F, 24.0F, 10);
    }

    /**
     * A strike in a clash, at the meeting point, by whoever's hand is at {@code hand}: 0 perfect, a blast
     * with lightning from the hand; 1 good or just in time, a jolt as strong as {@code power}; 2 missed, a
     * fizzle.
     */
    static void struck(Vec3d point, Vec3d hand, int zone, int colour, float power) {
        if (zone == 0) {
            addStrike(new Strike(hand, point, colour, SorceryClient.ticks - 4));
            flash(point, colour, 6, 2.4F);
            MinecraftClient client = MinecraftClient.getInstance();
            Vec3d facing = client.player != null ? client.player.getEyePos().subtract(point) : UP;
            SHOCKS.add(new Shock(point, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP, colour, SorceryClient.ticks, 1.6F));
            burst(point, colour, 24, 0.35D);
            CataclysmScreenShakeClient.addShake(point, 0.6F, 16.0F, 6);
        } else if (zone == 1) {
            flash(point, colour, 4, 0.8F + power);
            burst(point, colour, 6 + Math.round(power * 8.0F), 0.12D + 0.15D * power);
            CataclysmScreenShakeClient.addShake(point, 0.1F + 0.3F * power, 12.0F, 4);
        } else {
            flash(point, 0x806060, 4, 0.8F);
            burst(point, 0x707070, 8, 0.12D);
        }
    }

    /**
     * A clash lost: lightning breaks from where the beams met into the loser, a blinding flash and a ring
     * on them, a great spray of bits, and the view shakes for everyone near.
     */
    static void lost(Vec3d at, Vec3d from, int colour) {
        // The beam itself has gone on into them (2026-10-21: no lightning of its own any more).
        flash(at, 0xFFFFFF, 12, 3.5F);
        Vec3d through = at.subtract(from);
        SHOCKS.add(new Shock(at, through.lengthSquared() > 1.0E-4D ? through.normalize() : UP, colour, SorceryClient.ticks, 2.5F));
        burst(at, colour, 60, 0.5D);
        burst(from, 0xFFFFFF, 30, 0.4D);
        CataclysmScreenShakeClient.addShake(at, 1.2F, 24.0F, 14);
    }

    /** Killed by a clash: a pillar of light where they stood, and their body going up in pixels. */
    static void obliterated(Entity body, int colour) {
        PILLARS.add(new Pillar(body.getPos(), colour, SorceryClient.ticks));
        float[] rgb = floats(colour);
        Vec3d centre = body.getBoundingBox().getCenter();
        double width = Math.max(0.6D, body.getWidth());
        double height = Math.max(1.0D, body.getHeight());
        for (int i = 0; i < 160; i++) {
            Vec3d at = body.getPos().add((RANDOM.nextDouble() - 0.5D) * width, RANDOM.nextDouble() * height,
                    (RANDOM.nextDouble() - 0.5D) * width);
            Vec3d out = at.subtract(centre);
            out = out.lengthSquared() > 1.0E-4D ? out.normalize() : UP;
            Vec3d velocity = out.multiply(0.08D + RANDOM.nextDouble() * 0.2D).add(0.0D, 0.08D + RANDOM.nextDouble() * 0.2D, 0.0D);
            bit(at, velocity, i % 3 == 0 ? WHITE : rgb, 0.012F, 20 + RANDOM.nextInt(24), 2.0F, 1.0F);
        }
        flash(centre, 0xFFFFFF, 20, 5.0F);
        CataclysmScreenShakeClient.addShake(centre, 1.5F, 32.0F, 20);
    }

    /**
     * Paralysed by a stun blast for {@code ticks}: a burst over them, and the mark stays while it lasts (crackling, or
     * calm: motes hanging still round them).
     */
    static void stunned(Entity entity, int colour, int colour2, int ticks) {
        STUNNED.put(entity.getId(), new Mark(colour, colour2, SorceryClient.ticks, SorceryClient.ticks + Math.max(1, ticks), electricNow));
        Vec3d centre = entity.getBoundingBox().getCenter();
        flash(centre, colour2, 4, 1.2F);
        float[] rgb = floats(colour2);
        for (int i = 0; i < 16; i++) {
            bit(centre.add(spread(entity.getWidth())), spread(0.3D), i % 2 == 0 ? rgb : WHITE, 0.0F, 4 + RANDOM.nextInt(4), 1.0F, 1.0F);
        }
    }

    /** Held by a parry: the rings close round them, for as long as it holds. */
    static void held(Entity entity, int colour, int colour2, int ticks) {
        HELD.put(entity.getId(), new Mark(colour, colour2, SorceryClient.ticks, SorceryClient.ticks + ticks, electricNow));
        flash(entity.getBoundingBox().getCenter(), colour, 4, 1.4F);
    }

    /** Jumped free of a hold: the rings burst. */
    static void released(Entity entity) {
        Mark mark = HELD.remove(entity.getId());
        if (mark == null) return;
        Vec3d centre = entity.getBoundingBox().getCenter();
        flash(centre, mark.colour(), 4, 1.2F);
        burst(centre, mark.colour(), 20, 0.3D);
    }

    /** A cast that came to nothing: a few sparks at the hand, going grey, and a wisp of smoke. */
    static void fizzled(MinecraftClient client, Vec3d at, int colour) {
        float[] rgb = mix(floats(colour), 0.3F);
        float[] grey = {0.55F, 0.55F, 0.55F};
        for (int i = 0; i < 10; i++) {
            bit(at, spread(0.2D).add(0.0D, 0.04D, 0.0D), i % 3 == 0 ? grey : rgb, 0.03F, 5 + RANDOM.nextInt(6), 1.0F, 0.6F);
        }
        if (client.world != null) {
            for (int i = 0; i < 3; i++) {
                client.world.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, (RANDOM.nextDouble() - 0.5D) * 0.02D,
                        0.03D, (RANDOM.nextDouble() - 0.5D) * 0.02D);
            }
        }
    }

    /**
     * Blasts meeting in the air, or a blast and some other projectile: a firework. A white flash and a ring;
     * stars thrown out in a ball in every colour there is (each caster's main colour and accent, an arrow's
     * pale wood), slowing as a firework's do, falling, trailing, some crackling into white sparks as they go
     * out; a slower core in the first colour. Two bolts make the biggest; a bolt and a stun blast a sharp one
     * shot through with lightning; two stun blasts a crackling ring as well.
     */
    static void firework(Vec3d at, byte kind, float power, int[] colours) {
        boolean bolts = kind == Sorcery.EVENT_COLLIDE_BOLTS;
        boolean stuns = kind == Sorcery.EVENT_COLLIDE_STUNS;
        float size = (bolts ? 1.0F : stuns ? 0.7F : 0.85F) * MathHelper.clamp(power, 0.4F, 1.2F);
        float[][] palette = new float[Math.max(1, colours.length)][];
        for (int i = 0; i < palette.length; i++) palette[i] = floats(i < colours.length ? colours[i] : 0xFFFFFF);
        flash(at, 0xFFFFFF, bolts ? 8 : 5, 2.4F * size);
        flash(at, colours.length > 0 ? colours[0] : 0xFFFFFF, 10, 3.2F * size);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(at) : UP;
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        SHOCKS.add(new Shock(at, facing, colours.length > 0 ? colours[0] : 0xFFFFFF, SorceryClient.ticks, 1.6F * size));
        if (colours.length > 2) SHOCKS.add(new Shock(at, facing, colours[2], SorceryClient.ticks + 2, 2.2F * size));

        int stars = Math.round(80.0F * size);
        for (int i = 0; i < stars; i++) {
            Vec3d direction = randomDirection();
            double speed = (0.3D + RANDOM.nextDouble() * 0.14D) * size;
            Bit star = bit(at, direction.multiply(speed), palette[i % palette.length], 0.006F, 22 + RANDOM.nextInt(14),
                    i % 5 == 0 ? 2.0F : 1.0F, 1.0F);
            star.drag = 0.9F;
            if (RANDOM.nextFloat() < 0.35F) star.crackleAt = Math.round(star.life * (0.55F + RANDOM.nextFloat() * 0.3F));
        }
        for (int i = 0; i < stars / 3; i++) {
            Bit core = bit(at, randomDirection().multiply(0.12D * size), palette[0], 0.004F, 14 + RANDOM.nextInt(8), 1.0F, 1.0F);
            core.drag = 0.88F;
        }
        if (stuns) {
            // A ring of crackling stars, flat to the view.
            Vec3d side = facing.crossProduct(UP);
            if (side.lengthSquared() < 1.0E-4D) side = new Vec3d(1.0D, 0.0D, 0.0D);
            side = side.normalize();
            Vec3d up = side.crossProduct(facing).normalize();
            for (int i = 0; i < 28; i++) {
                double angle = i * MathHelper.TAU / 28.0D;
                Vec3d out = side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
                Bit star = bit(at, out.multiply(0.34D * size), palette[(i + 1) % palette.length], 0.0F, 16 + RANDOM.nextInt(6), 1.0F, 1.0F);
                star.drag = 0.88F;
                star.crackleAt = 10 + RANDOM.nextInt(5);
            }
        }
        if (!bolts) {
            for (int i = 0; i < 5; i++) {
                addStrike(new Strike(at, at.add(randomDirection().multiply(1.4D + RANDOM.nextDouble() * 1.2D)),
                        colours.length > 0 ? colours[(i * 2) % colours.length] : 0xFFFFFF, SorceryClient.ticks - 4));
            }
        }
        CataclysmScreenShakeClient.addShake(at, bolts ? 0.7F : 0.45F, 18.0F, 6);
    }

    /**
     * {@code Sorcery.EVENT_FIREWORK}: a bolt and a stun blast thrown together, gone off (2026-10-21), bigger
     * for a bigger bolt ({@code size}). A white flash and rings; a great ball of stars in the bolt's colours
     * slowing and falling, some crackling; a ring of the stun blast's accent round it; a willow of embers
     * drooping after; the stun blast's lightning snapping out of the middle; the ground shaking near it.
     */
    static void fireworkShow(Vec3d at, float size, int[] colours) {
        float big = 1.0F + 1.2F * MathHelper.clamp(size, 0.0F, 1.0F);
        int boltColour = colours.length > 0 ? colours[0] : 0xFFFFFF;
        int boltAccent = colours.length > 1 ? colours[1] : boltColour;
        int stunAccent = colours.length > 3 ? colours[3] : boltAccent;
        float[] a = floats(boltColour);
        float[] b = floats(boltAccent);
        float[] c = floats(stunAccent);
        int ticks = SorceryClient.ticks;
        flash(at, 0xFFFFFF, 6, 2.6F * big);
        flash(at, boltColour, 12, 3.6F * big);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(at) : UP;
        facing = facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP;
        SHOCKS.add(new Shock(at, facing, boltColour, ticks, 1.8F * big));
        SHOCKS.add(new Shock(at, facing, stunAccent, ticks + 2, 2.6F * big));
        WAVES.add(new Wave(at, facing, boltAccent, ticks, 10.0F, 2.5F * big));
        for (int i = 0, stars = Math.round(110.0F * big); i < stars; i++) {
            Bit star = bit(at, randomDirection().multiply((0.32D + RANDOM.nextDouble() * 0.12D) * (0.8D + 0.5D * big)), i % 2 == 0 ? a : b,
                    0.008F, 26 + RANDOM.nextInt(16), i % 5 == 0 ? 2.0F : 1.0F, 1.0F);
            star.drag = 0.91F;
            if (RANDOM.nextFloat() < 0.35F) star.crackleAt = Math.round(star.life * (0.55F + RANDOM.nextFloat() * 0.3F));
        }
        // A ring round it, on a plane of its own.
        Vec3d normal = randomDirection();
        Vec3d side = normal.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = new Vec3d(1.0D, 0.0D, 0.0D);
        side = side.normalize();
        Vec3d up = side.crossProduct(normal).normalize();
        for (int i = 0; i < 36; i++) {
            double angle = i * MathHelper.TAU / 36.0D;
            Vec3d out = side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
            Bit star = bit(at, out.multiply(0.42D * (0.8D + 0.5D * big)), c, 0.004F, 18 + RANDOM.nextInt(6), 1.0F, 1.0F);
            star.drag = 0.9F;
            star.crackleAt = 12 + RANDOM.nextInt(6);
        }
        // A willow: embers drooping slowly after.
        for (int i = 0, embers = Math.round(40.0F * big); i < embers; i++) {
            Bit ember = bit(at, randomDirection().multiply(0.18D).add(0.0D, 0.05D, 0.0D), mix(a, 0.4F), 0.012F, 50 + RANDOM.nextInt(20), 1.0F, 0.8F);
            ember.drag = 0.96F;
        }
        for (int i = 0, bolts = 3 + Math.round(2.0F * size); i < bolts; i++) {
            addStrike(new Strike(at, at.add(randomDirection().multiply(1.5D + RANDOM.nextDouble() * 1.5D * big)),
                    colours.length > 2 ? colours[2 + i % 2] : boltColour, ticks - 4));
        }
        CataclysmScreenShakeClient.addShake(at, 0.6F + 0.5F * size, 24.0F, 8);
    }

    /** A way of length one, any way at all. */
    private static Vec3d randomDirection() {
        for (int i = 0; i < 8; i++) {
            Vec3d direction = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
            if (direction.lengthSquared() > 1.0E-4D) return direction.normalize();
        }
        return UP;
    }

    /** Each member of a clash's main colour, in order, white for one this client knows nothing of. */
    private static int[] membersColours(ClashSeen clash) {
        int[] colours = new int[clash.members.length];
        for (int i = 0; i < colours.length; i++) {
            Seen seen = SorceryClient.SEEN.get(clash.members[i]);
            colours[i] = seen != null ? seen.colour : 0xFFFFFF;
        }
        return colours;
    }

    /** A parry that stopped something: its ring jumps to where the hit struck, facing the way it came. */
    static void parried(Seen seen, Entity entity, Vec3d at, Vec3d from) {
        seen.parryAt = at.subtract(entity.getPos());
        seen.parryNormal = from.lengthSquared() > 1.0E-6D ? from.normalize() : UP;
        seen.parryHit = SorceryClient.ticks;
        SHOCKS.add(new Shock(at, seen.parryNormal, seen.colour2, SorceryClient.ticks, 0.8F));
    }

    /**
     * Killed by a bolt, or a parry's answer: the body's shape, in pixels, blown apart along the blast,
     * white-hot and cooling to the caster's colours, a flash and a ring through it, lightning thrown on.
     */
    static void blownApart(LivingEntity body, Vec3d direction, int colour, int colour2) {
        float[] main = floats(colour);
        float[] second = floats(colour2);
        Vec3d push = direction.lengthSquared() > 1.0E-6D ? direction.normalize() : UP;
        Box box = body.getBoundingBox();
        Vec3d centre = box.getCenter();
        List<Vec3d> cells = surface(box, 0.125D);
        double keep = Math.min(1.0D, 360.0D / Math.max(1, cells.size()));
        for (Vec3d cell : cells) {
            if (RANDOM.nextDouble() > keep) continue;
            Vec3d out = cell.subtract(centre);
            out = out.lengthSquared() > 1.0E-4D ? out.normalize() : UP;
            Vec3d velocity = push.multiply(0.16D + RANDOM.nextDouble() * 0.32D).add(out.multiply(0.04D + RANDOM.nextDouble() * 0.12D))
                    .add(0.0D, RANDOM.nextDouble() * 0.06D, 0.0D);
            Bit bit = bit(cell, velocity, RANDOM.nextInt(3) == 0 ? second : main, 0.01F, 14 + RANDOM.nextInt(18), 2.0F, 1.0F);
            bit.drag = 0.92F;
        }
        flash(centre, 0xFFFFFF, 10, 2.6F);
        flash(centre, colour, 14, 3.6F);
        SHOCKS.add(new Shock(centre, push, colour, SorceryClient.ticks, 1.8F));
        SHOCKS.add(new Shock(centre.add(push.multiply(0.8D)), push, colour2, SorceryClient.ticks + 2, 1.2F));
        for (int i = 0; i < 3; i++) {
            addStrike(new Strike(centre, centre.add(push.multiply(1.8D + RANDOM.nextDouble() * 1.5D)).add(spread(1.6D)),
                    i % 2 == 0 ? colour : colour2, SorceryClient.ticks - 3));
        }
        CataclysmScreenShakeClient.addShake(centre, 1.2F, 24.0F, 12);
    }

    /** Killed by a stun blast: frozen where it stood in its accent, lightning crawling over it, then shattered. */
    static void frozenAndShattered(LivingEntity body, int colour, int colour2) {
        STATUES.add(new Statue(body.getPos(), (float) Math.max(0.4D, body.getWidth()), (float) Math.max(0.5D, body.getHeight()),
                colour, colour2, SorceryClient.ticks, body.getId(), electricNow));
        Vec3d centre = body.getBoundingBox().getCenter();
        flash(centre, colour2, 6, 1.8F);
        float[] accentColour = floats(colour2);
        for (int i = 0; i < 24; i++) {
            bit(centre.add(spread(body.getWidth())), spread(0.3D), i % 2 == 0 ? accentColour : WHITE, 0.0F, 4 + RANDOM.nextInt(4), 1.0F, 1.0F);
        }
        CataclysmScreenShakeClient.addShake(centre, 0.5F, 16.0F, 6);
    }

    /** A frozen body's time is up: every pixel of it flies apart and falls, white at first, with a flash. */
    private static void shatterStatue(Statue statue) {
        float[] ice = mix(floats(statue.colour2()), 0.55F);
        float[] main = floats(statue.colour());
        Box box = boxOf(statue);
        Vec3d centre = box.getCenter();
        List<Vec3d> cells = surface(box, 0.125D);
        double keep = Math.min(1.0D, 320.0D / Math.max(1, cells.size()));
        for (Vec3d cell : cells) {
            if (RANDOM.nextDouble() > keep) continue;
            Vec3d out = cell.subtract(centre).multiply(1.0D, 0.3D, 1.0D);
            out = out.lengthSquared() > 1.0E-4D ? out.normalize() : UP;
            Vec3d velocity = out.multiply(0.05D + RANDOM.nextDouble() * 0.12D).add(0.0D, 0.04D + RANDOM.nextDouble() * 0.1D, 0.0D);
            bit(cell, velocity, RANDOM.nextInt(4) == 0 ? main : ice, 0.035F, 18 + RANDOM.nextInt(20), 2.0F, 0.8F);
        }
        flash(centre, 0xFFFFFF, 8, 2.4F);
        flash(centre, statue.colour2(), 10, 3.0F);
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(centre) : UP;
        SHOCKS.add(new Shock(centre, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP, statue.colour2(), SorceryClient.ticks, 1.6F));
        CataclysmScreenShakeClient.addShake(centre, 0.9F, 20.0F, 10);
    }

    private static Box boxOf(Statue statue) {
        double half = statue.width() * 0.5D;
        return new Box(statue.base().x - half, statue.base().y, statue.base().z - half,
                statue.base().x + half, statue.base().y + statue.height(), statue.base().z + half);
    }

    /** Points over the surface of {@code box}, {@code step} apart: a body's shape, in pixels. */
    private static List<Vec3d> surface(Box box, double step) {
        List<Vec3d> cells = new ArrayList<>();
        int nx = Math.max(1, (int) Math.round(box.getXLength() / step));
        int ny = Math.max(1, (int) Math.round(box.getYLength() / step));
        int nz = Math.max(1, (int) Math.round(box.getZLength() / step));
        for (int i = 0; i <= nx; i++) {
            for (int j = 0; j <= ny; j++) {
                for (int k = 0; k <= nz; k++) {
                    if (i != 0 && i != nx && j != 0 && j != ny && k != 0 && k != nz) continue;
                    cells.add(new Vec3d(box.minX + box.getXLength() * i / nx, box.minY + box.getYLength() * j / ny,
                            box.minZ + box.getZLength() * k / nz));
                }
            }
        }
        return cells;
    }

    /**
     * A parry answered on whoever is at {@code at}, from the parrier's hand at {@code from}: a cone of light
     * blasted through them, bigger the more the bolt had grown ({@code power}); lightning from the hand.
     */
    static void riposte(Vec3d at, Vec3d from, float power, int colour, int colour2) {
        Vec3d through = at.subtract(from);
        Vec3d direction = through.lengthSquared() > 1.0E-4D ? through.normalize() : UP;
        float size = 0.6F + power;
        float[] main = floats(colour);
        float[] second = floats(colour2);
        flash(at, 0xFFFFFF, 6 + Math.round(power * 6.0F), 1.6F * size);
        flash(at, colour, 10, 2.4F * size);
        SHOCKS.add(new Shock(at, direction, colour, SorceryClient.ticks, 1.2F * size));
        SHOCKS.add(new Shock(from.lerp(at, 0.5D), direction, colour2, SorceryClient.ticks, 0.6F * size));
        for (int i = 0, count = 20 + Math.round(power * 50.0F); i < count; i++) {
            Vec3d velocity = direction.multiply((0.25D + RANDOM.nextDouble() * 0.35D) * size).add(spread(0.25D * size));
            Bit bit = bit(at, velocity, i % 3 == 0 ? second : main, 0.01F, 10 + RANDOM.nextInt(10), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
            bit.drag = 0.9F;
        }
        addStrike(new Strike(from, at, colour, SorceryClient.ticks - 3));
        CataclysmScreenShakeClient.addShake(at, 0.6F + 1.2F * power, 16.0F, 8);
    }

    /**
     * A parry answered with a stun blast: a ring of the accent blasted through them, lightning across them,
     * a crackling burst, and they slide away paralysed (the stun's own crackle follows).
     */
    static void riposteStun(Vec3d at, Vec3d from, int colour, int colour2) {
        Vec3d through = at.subtract(from);
        Vec3d direction = through.lengthSquared() > 1.0E-4D ? through.normalize() : UP;
        float[] second = floats(colour2);
        flash(at, 0xFFFFFF, 6, 2.0F);
        flash(at, colour2, 10, 2.6F);
        SHOCKS.add(new Shock(at, direction, colour2, SorceryClient.ticks, 1.4F));
        SHOCKS.add(new Shock(from.lerp(at, 0.5D), direction, colour, SorceryClient.ticks + 1, 0.8F));
        for (int i = 0; i < 4; i++) {
            addStrike(new Strike(from, at.add(spread(0.8D)), i % 2 == 0 ? colour2 : colour, SorceryClient.ticks - 4));
        }
        for (int i = 0; i < 36; i++) {
            Bit bit = bit(at, direction.multiply(0.15D + RANDOM.nextDouble() * 0.25D).add(spread(0.35D)), i % 2 == 0 ? second : WHITE,
                    0.0F, 5 + RANDOM.nextInt(5), 1.0F, 1.0F);
            bit.drag = 0.85F;
        }
        CataclysmScreenShakeClient.addShake(at, 0.9F, 16.0F, 8);
    }

    /**
     * A step on the air (2026-10-21: "like square footsteps, like you literally stepped on air"): a square
     * of light under the foot that pushed off, {@code side} 1 the right and -1 the left, turned the way they
     * faced; it flashes as it is trodden, is pressed down a little, and comes apart pixel by pixel, the
     * pieces falling.
     */
    static void airStep(Vec3d feet, float yaw, int side, int colour, int colour2) {
        float radians = yaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(radians), 0.0D, -MathHelper.sin(radians));
        Vec3d at = feet.add(right.multiply(0.14D * side)).add(0.0D, 0.01D, 0.0D);
        PADS.add(new Pad(at, yaw, colour, colour2, SorceryClient.ticks, RANDOM.nextInt(1 << 20)));
        flash(at, colour, 3, 0.45F);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        double half = PAD_PIXELS * PX * 0.5D;
        for (int i = 0; i < 8; i++) {
            Vec3d from = at.add((RANDOM.nextDouble() - 0.5D) * half * 2.0D, 0.0D, (RANDOM.nextDouble() - 0.5D) * half * 2.0D);
            bit(from, new Vec3d(RANDOM.nextGaussian() * 0.02D, -0.03D - RANDOM.nextDouble() * 0.03D, RANDOM.nextGaussian() * 0.02D),
                    i % 2 == 0 ? main : second, 0.02F, 8 + RANDOM.nextInt(6), 1.0F, 1.0F);
        }
    }

    /** The steps on the air: squares of pixels flat under the feet, flashing, sinking and coming apart. */
    private static void pads(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        for (Pad pad : PADS) {
            float age = (time - pad.start()) / PAD_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float radians = pad.yaw() * MathHelper.RADIANS_PER_DEGREE;
            Vector3f across = new Vector3f(-MathHelper.cos(radians), 0.0F, -MathHelper.sin(radians));
            Vector3f ahead = new Vector3f(-MathHelper.sin(radians), 0.0F, MathHelper.cos(radians));
            float trodden = (float) Math.exp(-age * 9.0F);
            float size = PX * (1.0F + 0.25F * trodden);
            Vec3d centre = pad.at().subtract(eye).add(0.0D, -age * 0.12D, 0.0D);
            float[] main = floats(pad.colour());
            float[] rim = mix(floats(pad.colour2()), 0.35F);
            Vector3f side = new Vector3f(across).mul(size * 0.48F);
            Vector3f up = new Vector3f(ahead).mul(size * 0.48F);
            float offset = (PAD_PIXELS - 1) * 0.5F;
            for (int i = 0; i < PAD_PIXELS; i++) {
                for (int j = 0; j < PAD_PIXELS; j++) {
                    // Coming apart from the middle out, a pixel at a time.
                    float gone = noise(pad.seed() + i * 13 + j, 7) * 0.6F + 0.4F * (Math.abs(i - offset) + Math.abs(j - offset)) / (2.0F * offset);
                    if (gone < (age - 0.3F) * 1.6F) continue;
                    boolean edge = i == 0 || j == 0 || i == PAD_PIXELS - 1 || j == PAD_PIXELS - 1;
                    float[] colour = trodden > 0.4F ? WHITE : edge ? rim : main;
                    float alpha = (edge ? 0.95F : 0.6F + 0.3F * sparkle(pad.seed() + i * 7 + j, time, 0.25F, 0.3F)) * (1.0F - age * 0.5F);
                    float x = (i - offset) * size;
                    float z = (j - offset) * size;
                    square(buffer, matrix, (float) centre.x + across.x * x + ahead.x * z, (float) centre.y,
                            (float) centre.z + across.z * x + ahead.z * z, side, up, colour, alpha);
                }
            }
            glow(buffer, matrix, centre, rotation, 0.35F, main, 0.35F * (1.0F - age));
        }
    }

    // -------------------------------------------------------------------------
    // A clash's beam coming in (2026-10-21)
    // -------------------------------------------------------------------------

    /**
     * {@code Sorcery.EVENT_LASH}: a clash's beam surging in at {@code target}, from the winner's hand (or
     * where the beams met), its head reaching them in {@code ticks}, slowly at first and then all at once;
     * round them a ring tightening as it comes.
     */
    static void lash(int winner, Vec3d from, int target, int ticks, int colour, int colour2) {
        LASHES.add(new Lash(winner, from, target, SorceryClient.ticks, ticks, colour, colour2));
        flash(from, colour, 6, 2.0F);
        burst(from, colour2, 20, 0.3D);
    }

    private static void lashes(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye,
                               float time, float tickDelta) {
        for (Lash lash : LASHES) {
            float into = MathHelper.clamp((time - lash.start()) / lash.length(), 0.0F, 1.0F);
            if (time - lash.start() > lash.length() + 1) continue;
            Entity target = client.world.getEntityById(lash.target());
            if (!(target instanceof LivingEntity living)) continue;
            Vec3d to = living.getLerpedPos(tickDelta).add(0.0D, living.getHeight() * 0.55D, 0.0D);
            Vec3d start = lash.from();
            if (client.world.getEntityById(lash.winner()) instanceof LivingEntity winner && winner != living) {
                start = handOf(client, winner, tickDelta);
            }
            // From the hand to where the beams met, as it was, and on from there: slowly, then all at once.
            float eased = into * into * into;
            Vec3d middle = lash.from();
            Vec3d head = middle.lerp(to, eased);
            float[] main = floats(lash.colour());
            float[] second = floats(lash.colour2());
            int roll = SorceryClient.ticks;
            float flicker = 0.75F + 0.25F * noise(lash.start(), roll);
            for (int part = 0; part < 2; part++) {
                Vec3d a = part == 0 ? start : middle;
                Vec3d b = part == 0 ? middle : head;
                if (a.squaredDistanceTo(b) < 1.0E-4D) continue;
                softTaper(buffer, matrix, a, b, eye, 0.3F * flicker, 0.45F * flicker, main, 0.35F, 0.5F);
                strip(buffer, matrix, a, b, eye, 0.06F, WHITE, 0.9F * flicker);
                if (electric(lash.winner())) {
                    fork(buffer, matrix, a, b, eye, main, lash.start() * 7 + part, roll, 1.0F);
                    fork(buffer, matrix, a, b, eye, second, lash.start() * 11 + part, roll + 3, 0.7F);
                }
            }
            glow(buffer, matrix, head.subtract(eye), rotation, 0.6F + 0.4F * into, main, 0.7F);
            glow(buffer, matrix, head.subtract(eye), rotation, 0.25F, WHITE, 0.9F);
        }
    }

    /** A parry left unanswered: a pop between them that throws them apart. */
    static void riposteFailed(Vec3d at, Vec3d away, int colour) {
        flash(at, 0xFFFFFF, 6, 1.8F);
        float[] main = floats(colour);
        Vec3d side = away.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = new Vec3d(1.0D, 0.0D, 0.0D);
        SHOCKS.add(new Shock(at, side.normalize(), colour, SorceryClient.ticks, 1.4F));
        for (int i = 0; i < 24; i++) {
            double angle = i * MathHelper.TAU / 24.0D;
            Vec3d out = new Vec3d(Math.cos(angle), 0.15D, Math.sin(angle));
            Bit bit = bit(at, out.multiply(0.25D), i % 2 == 0 ? main : WHITE, 0.01F, 10 + RANDOM.nextInt(6), 1.0F, 1.0F);
            bit.drag = 0.88F;
        }
        CataclysmScreenShakeClient.addShake(at, 0.6F, 14.0F, 6);
    }

    /** Five in one clash: it is going to go off. A crack of lightning, a flash, a wave. */
    static void overload(Vec3d at, int[] colours) {
        flash(at, 0xFFFFFF, 12, 6.0F);
        for (int i = 0; i < colours.length; i += 2) {
            addStrike(new Strike(at, at.add(randomDirection().multiply(3.0D + RANDOM.nextDouble() * 3.0D)), colours[i], SorceryClient.ticks));
        }
        WAVES.add(new Wave(at, UP, colours.length > 0 ? colours[0] : 0xFFFFFF, SorceryClient.ticks, 12.0F, 7.0F));
        CataclysmScreenShakeClient.addShake(at, 1.5F, 40.0F, 14);
    }

    /**
     * Gone off: a white-out (the HUD's), a light twenty blocks across in every colour that was in it, waves
     * rolling out over the ground and round it, a pillar to the sky, a storm of stars thrown out and embers
     * falling after, lightning breaking into the ground all round, and the ground shaking for everyone in
     * sight.
     */
    static void overloadBlast(Vec3d at, int[] colours) {
        int count = Math.max(1, colours.length);
        float[][] palette = new float[count][];
        for (int i = 0; i < count; i++) palette[i] = floats(i < colours.length ? colours[i] : 0xFFFFFF);
        int first = colours.length > 0 ? colours[0] : 0xFFFFFF;
        flash(at, 0xFFFFFF, 18, 12.0F);
        flash(at, first, 26, 18.0F);
        WAVES.add(new Wave(at, UP, first, SorceryClient.ticks, 26.0F, 26.0F));
        for (int i = 1; i < Math.min(5, count / 2 + 1); i++) {
            Vec3d normal = new Vec3d(Math.cos(i * 1.3D), 0.8D, Math.sin(i * 1.3D)).normalize();
            WAVES.add(new Wave(at, normal, colours[(i * 2) % colours.length], SorceryClient.ticks + i * 2, 22.0F, 18.0F));
        }
        PILLARS.add(new Pillar(at.add(0.0D, -2.0D, 0.0D), first, SorceryClient.ticks));
        PILLARS.add(new Pillar(at.add(0.0D, -2.0D, 0.0D), colours.length > 2 ? colours[2] : first, SorceryClient.ticks + 4));
        for (int i = 0; i < 600; i++) {
            Bit star = bit(at, randomDirection().multiply(0.6D + RANDOM.nextDouble() * 0.9D), palette[i % count], 0.01F,
                    30 + RANDOM.nextInt(24), 2.0F + RANDOM.nextInt(2), 1.0F);
            star.drag = 0.93F;
            if (RANDOM.nextFloat() < 0.3F) star.crackleAt = 18 + RANDOM.nextInt(12);
        }
        for (int i = 0; i < 200; i++) {
            bit(at.add(spread(6.0D)), new Vec3d(RANDOM.nextGaussian() * 0.05D, 0.1D + RANDOM.nextDouble() * 0.2D, RANDOM.nextGaussian() * 0.05D),
                    palette[i % count], 0.012F, 40 + RANDOM.nextInt(30), 1.0F, 0.9F);
        }
        for (int i = 0; i < 14; i++) {
            double angle = i * MathHelper.TAU / 14.0D + RANDOM.nextDouble() * 0.3D;
            double reach = 6.0D + RANDOM.nextDouble() * 12.0D;
            Vec3d ground = at.add(Math.cos(angle) * reach, -3.0D - RANDOM.nextDouble() * 2.0D, Math.sin(angle) * reach);
            addStrike(new Strike(at, ground, colours.length > 0 ? colours[i % colours.length] : 0xFFFFFF, SorceryClient.ticks + RANDOM.nextInt(6)));
        }
        CataclysmScreenShakeClient.addShake(at, 3.0F, 80.0F, 50);
    }

    // -------------------------------------------------------------------------
    // The chain's moves (2026-10-21)
    // -------------------------------------------------------------------------

    /**
     * A move of the chain landing on {@code victim}, whose middle is {@code at}, thrown along {@code way}:
     *
     * <ul>
     *   <li>a hit on the Sorcery slot: a spark of the caster's colour;</li>
     *   <li>the kickback: a blast of light through them along the throw, rings, and lightning after it;</li>
     *   <li>the launcher: a column of light up through them from the ground, and a ring at their feet;</li>
     *   <li>the double-jump kick: a crescent of light swept up round them; the triple-jump kick: a great
     *       ring rolling out along the kick, lightning and a white flash;</li>
     *   <li>a shatter: ice in the caster's accent bursting off them, falling, glinting;</li>
     *   <li>a spike: a streak driven down through them; the smash's shockwave and the bubble's burst: a
     *       jolt of light on each they catch;</li>
     *   <li>the bolt punch: the bolt bursting on them along the punch, as big as it was ({@code size});</li>
     *   <li>the blowout: the stun bursting off them in ice and a blast of light blowing them away, waves
     *       rolling after;</li>
     *   <li>caught in a firework: a flash and a spray on each.</li>
     * </ul>
     *
     * <p>And the longer the chain (its {@code multiplier}), the more of the accent sprays off every hit.</p>
     */
    static void move(int move, Vec3d at, Vec3d way, @Nullable Entity victim, int colour, int colour2, float multiplier, float size,
                     boolean withSigil) {
        float[] main = floats(colour);
        float[] second = floats(colour2);
        Vec3d along = way.lengthSquared() > 1.0E-6D ? way.normalize() : UP;
        double width = victim != null ? Math.max(0.5D, victim.getWidth()) : 0.6D;
        int ticks = SorceryClient.ticks;
        switch (move) {
            case Sorcery.MOVE_JAB -> {
                flash(at, colour, 3, 0.6F);
                SHOCKS.add(new Shock(at, along, colour2, ticks, 0.4F));
                for (int i = 0; i < 8; i++) {
                    bit(at, along.multiply(0.15D + RANDOM.nextDouble() * 0.2D).add(spread(0.25D)), i % 2 == 0 ? main : second, 0.01F,
                            4 + RANDOM.nextInt(4), 1.0F, 1.0F);
                }
            }
            case Sorcery.MOVE_KICKBACK -> {
                flash(at, 0xFFFFFF, 6, 1.6F);
                flash(at, colour, 10, 2.2F);
                SHOCKS.add(new Shock(at, along, colour, ticks, 1.6F));
                SHOCKS.add(new Shock(at.add(along.multiply(0.7D)), along, colour2, ticks + 2, 1.0F));
                for (int i = 0; i < 36; i++) {
                    Bit bit = bit(at.add(spread(width)), along.multiply(0.45D + RANDOM.nextDouble() * 0.45D).add(spread(0.2D)),
                            i % 3 == 0 ? second : main, 0.005F, 8 + RANDOM.nextInt(8), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
                    bit.drag = 0.86F;
                }
                for (int i = 0; i < 2; i++) {
                    addStrike(new Strike(at, at.add(along.multiply(2.2D + RANDOM.nextDouble())).add(spread(0.8D)),
                            i == 0 ? colour : colour2, ticks - 3));
                }
            }
            case Sorcery.MOVE_LAUNCHER -> {
                Vec3d feet = victim != null ? victim.getPos() : at.add(0.0D, -0.9D, 0.0D);
                SHOCKS.add(new Shock(feet.add(0.0D, 0.05D, 0.0D), UP, colour, ticks, 1.4F));
                WAVES.add(new Wave(feet.add(0.0D, 0.05D, 0.0D), UP, colour2, ticks, 8.0F, 1.6F));
                flash(at, 0xFFFFFF, 6, 1.4F);
                for (int i = 0; i < 30; i++) {
                    Vec3d from = feet.add((RANDOM.nextDouble() - 0.5D) * width, RANDOM.nextDouble() * 0.4D, (RANDOM.nextDouble() - 0.5D) * width);
                    Bit bit = bit(from, new Vec3d(RANDOM.nextGaussian() * 0.03D, 0.55D + RANDOM.nextDouble() * 0.5D, RANDOM.nextGaussian() * 0.03D),
                            i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.0F, 6 + RANDOM.nextInt(6), 1.0F + RANDOM.nextInt(2), 1.0F);
                    bit.drag = 0.88F;
                }
                addStrike(new Strike(feet, feet.add(0.0D, 3.5D, 0.0D), colour, ticks - 2));
            }
            case Sorcery.MOVE_RISING_KICK -> {
                flash(at, colour, 8, 1.6F);
                SHOCKS.add(new Shock(at, along, colour2, ticks, 1.2F));
                // A crescent: a half circle of light swept up through them, across the kick.
                Vec3d across = along.crossProduct(UP);
                if (across.lengthSquared() < 1.0E-4D) across = new Vec3d(1.0D, 0.0D, 0.0D);
                across = across.normalize();
                for (int i = 0; i <= 20; i++) {
                    double angle = Math.PI * i / 20.0D;
                    Vec3d round = along.multiply(-Math.cos(angle)).add(UP.multiply(Math.sin(angle) - 0.3D)).multiply(width * 1.1D);
                    Vec3d from = at.add(round);
                    Bit bit = bit(from, round.normalize().multiply(0.08D).add(UP.multiply(0.05D)), i % 2 == 0 ? main : second, 0.0F,
                            5 + RANDOM.nextInt(3), 1.0F + (i % 4 == 0 ? 1.0F : 0.0F), 1.0F);
                    bit.drag = 0.85F;
                }
                for (int i = 0; i < 12; i++) {
                    bit(at, along.multiply(0.3D).add(UP.multiply(0.2D)).add(spread(0.3D)), main, 0.01F, 6 + RANDOM.nextInt(6), 1.0F, 1.0F);
                }
            }
            case Sorcery.MOVE_SKY_KICK -> {
                flash(at, 0xFFFFFF, 8, 2.6F);
                flash(at, colour, 12, 3.2F);
                WAVES.add(new Wave(at, along, colour, ticks, 10.0F, 3.0F));
                WAVES.add(new Wave(at, along, colour2, ticks + 2, 8.0F, 2.0F));
                SHOCKS.add(new Shock(at, along, 0xFFFFFF, ticks, 1.8F));
                for (int i = 0; i < 48; i++) {
                    Bit bit = bit(at.add(spread(width)), along.multiply(0.4D + RANDOM.nextDouble() * 0.6D).add(spread(0.4D)),
                            i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.008F, 10 + RANDOM.nextInt(10), i % 3 == 0 ? 2.0F : 1.0F, 1.0F);
                    bit.drag = 0.88F;
                }
                for (int i = 0; i < 3; i++) {
                    addStrike(new Strike(at, at.add(along.multiply(2.5D + RANDOM.nextDouble() * 1.5D)).add(spread(1.4D)),
                            i % 2 == 0 ? colour : colour2, ticks - 3));
                }
            }
            case Sorcery.MOVE_SHATTER -> {
                float[] ice = mix(second, 0.55F);
                flash(at, 0xFFFFFF, 6, 2.0F);
                flash(at, colour2, 10, 2.6F);
                MinecraftClient client = MinecraftClient.getInstance();
                Vec3d facing = client.player != null ? client.player.getEyePos().subtract(at) : UP;
                SHOCKS.add(new Shock(at, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP, colour2, ticks, 1.6F));
                for (int i = 0; i < 56; i++) {
                    Vec3d out = randomDirection();
                    bit(at.add(out.multiply(width * 0.4D)), out.multiply(0.12D + RANDOM.nextDouble() * 0.22D).add(along.multiply(0.1D)),
                            i % 5 == 0 ? WHITE : i % 4 == 0 ? main : ice, 0.035F, 14 + RANDOM.nextInt(14), i % 3 == 0 ? 2.0F : 1.0F, 0.9F);
                }
            }
            case Sorcery.MOVE_SPIKE -> {
                flash(at, colour, 6, 1.4F);
                addStrike(new Strike(at.add(0.0D, 1.5D, 0.0D), at.add(0.0D, -1.5D, 0.0D), colour, ticks - 2));
                for (int i = 0; i < 16; i++) {
                    bit(at.add(spread(width)), new Vec3d(RANDOM.nextGaussian() * 0.05D, -0.4D - RANDOM.nextDouble() * 0.4D,
                            RANDOM.nextGaussian() * 0.05D), i % 2 == 0 ? main : second, 0.0F, 5 + RANDOM.nextInt(4), 1.0F, 1.0F);
                }
            }
            case Sorcery.MOVE_SMASH, Sorcery.MOVE_BURST, Sorcery.MOVE_COUNTER -> {
                flash(at, colour, 6, 1.2F);
                burst(at, colour2, 12, 0.25D);
            }
            case Sorcery.MOVE_BOLT_PUNCH -> {
                float big = 0.6F + size;
                flash(at, 0xFFFFFF, 5, 1.2F + 1.4F * size);
                flash(at, colour, 9, 1.8F + 2.0F * size);
                SHOCKS.add(new Shock(at, along, colour, ticks, 0.8F + 1.2F * size));
                SHOCKS.add(new Shock(at.add(along.multiply(0.5D)), along, colour2, ticks + 1, 0.6F + 0.9F * size));
                if (size >= 0.4F) WAVES.add(new Wave(at, along, colour, ticks, 8.0F, 1.5F + 2.0F * size));
                for (int i = 0, count = 20 + Math.round(50.0F * size); i < count; i++) {
                    Bit bit = bit(at.add(spread(width * 0.6D)), along.multiply((0.3D + RANDOM.nextDouble() * 0.5D) * big).add(spread(0.35D)),
                            i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.01F, 8 + RANDOM.nextInt(10), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
                    bit.drag = 0.87F;
                }
                for (int i = 0, count = 1 + Math.round(2.0F * size); i < count; i++) {
                    addStrike(new Strike(at, at.add(along.multiply(1.6D + 1.6D * size)).add(spread(1.0D)), i % 2 == 0 ? colour : colour2,
                            ticks - 3));
                }
            }
            case Sorcery.MOVE_BLOWOUT -> {
                float[] ice = mix(second, 0.55F);
                flash(at, 0xFFFFFF, 8, 2.8F);
                flash(at, colour, 14, 3.6F);
                flash(at, colour2, 10, 2.4F);
                WAVES.add(new Wave(at, along, colour, ticks, 12.0F, 3.4F));
                WAVES.add(new Wave(at, along, colour2, ticks + 2, 10.0F, 2.4F));
                SHOCKS.add(new Shock(at, along, 0xFFFFFF, ticks, 2.0F));
                for (int i = 0; i < 40; i++) {
                    Vec3d out = randomDirection();
                    bit(at.add(out.multiply(width * 0.4D)), out.multiply(0.15D + RANDOM.nextDouble() * 0.2D), i % 4 == 0 ? WHITE : ice, 0.035F,
                            12 + RANDOM.nextInt(12), i % 3 == 0 ? 2.0F : 1.0F, 0.9F);
                }
                for (int i = 0; i < 50; i++) {
                    Bit bit = bit(at.add(spread(width)), along.multiply(0.6D + RANDOM.nextDouble() * 0.7D).add(spread(0.3D)),
                            i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.006F, 10 + RANDOM.nextInt(10), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
                    bit.drag = 0.88F;
                }
                for (int i = 0; i < 4; i++) {
                    addStrike(new Strike(at, at.add(along.multiply(2.5D + RANDOM.nextDouble() * 2.0D)).add(spread(1.4D)),
                            i % 2 == 0 ? colour : colour2, ticks - 3));
                }
            }
            case Sorcery.MOVE_FIREWORK -> {
                flash(at, colour, 4, 1.0F);
                burst(at, colour2, 10, 0.25D);
            }
            case Sorcery.MOVE_BACKSTAB -> {
                // From behind: a flash at their back, a ring driven through them along the blow, sparks off the far side.
                flash(at, colour, 4, 0.9F);
                SHOCKS.add(new Shock(at, along, colour2, ticks, 0.7F));
                SHOCKS.add(new Shock(at.add(along.multiply(0.45D)), along, colour, ticks + 1, 0.5F));
                for (int i = 0; i < 16; i++) {
                    Bit bit = bit(at.add(along.multiply(0.3D)), along.multiply(0.25D + RANDOM.nextDouble() * 0.3D).add(spread(0.3D)),
                            i % 2 == 0 ? second : main, 0.01F, 5 + RANDOM.nextInt(5), 1.0F, 1.0F);
                    bit.drag = 0.86F;
                }
            }
            case Sorcery.MOVE_SPIN, Sorcery.MOVE_SPIN_180, Sorcery.MOVE_SPIN_270, Sorcery.MOVE_SPIN_360 -> {
                // A whirl of their light round them, swept the way the spin went, wider and fuller each quarter turn.
                int level = move - Sorcery.MOVE_SPIN;
                flash(at, colour, 4 + level, 1.0F + 0.4F * level);
                SHOCKS.add(new Shock(at, UP, colour2, ticks, 0.9F + 0.45F * level));
                int count = 16 + 10 * level;
                double reach = width * (0.9D + 0.25D * level);
                for (int i = 0; i < count; i++) {
                    double angle = MathHelper.TAU * i / count;
                    Vec3d round = new Vec3d(Math.cos(angle), 0.0D, Math.sin(angle));
                    Vec3d from = at.add(round.multiply(reach)).add(0.0D, (RANDOM.nextDouble() - 0.5D) * 0.6D, 0.0D);
                    Vec3d sweep = new Vec3d(-round.z, 0.0D, round.x).multiply(0.18D + 0.06D * level).add(round.multiply(0.06D));
                    Bit bit = bit(from, sweep, i % 3 == 0 ? second : main, 0.0F, 5 + RANDOM.nextInt(4), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
                    bit.drag = 0.85F;
                }
                if (level == 3) WAVES.add(new Wave(at.add(0.0D, -0.6D, 0.0D), UP, colour, ticks, 10.0F, 3.0F));
            }
            case Sorcery.MOVE_LUNGE -> {
                // A streak of light along the run, through them and on.
                flash(at, colour, 5, 1.3F);
                SHOCKS.add(new Shock(at, along, colour2, ticks, 1.0F));
                addStrike(new Strike(at.subtract(along.multiply(1.5D)), at.add(along.multiply(2.0D)), colour, ticks - 2));
                for (int i = 0; i < 24; i++) {
                    Bit bit = bit(at.add(spread(width * 0.5D)), along.multiply(0.4D + RANDOM.nextDouble() * 0.4D).add(spread(0.15D)),
                            i % 2 == 0 ? second : main, 0.01F, 6 + RANDOM.nextInt(6), 1.0F, 1.0F);
                    bit.drag = 0.88F;
                }
            }
            case Sorcery.MOVE_PLUNGE -> {
                // Struck down from above: a bolt of light down through them, a ring where it meets the ground.
                flash(at, colour, 6, 1.4F);
                addStrike(new Strike(at.add(0.0D, 2.5D, 0.0D), at.add(0.0D, -1.2D, 0.0D), colour, ticks - 2));
                Vec3d feet = victim != null ? victim.getPos() : at.add(0.0D, -0.9D, 0.0D);
                WAVES.add(new Wave(feet.add(0.0D, 0.05D, 0.0D), UP, colour2, ticks, 8.0F, 1.8F));
                for (int i = 0; i < 20; i++) {
                    Bit bit = bit(at.add(spread(width)), new Vec3d(RANDOM.nextGaussian() * 0.06D, -0.35D - RANDOM.nextDouble() * 0.3D,
                            RANDOM.nextGaussian() * 0.06D), i % 2 == 0 ? second : main, 0.0F, 5 + RANDOM.nextInt(4), 1.0F, 1.0F);
                    bit.drag = 0.88F;
                }
            }
            case Sorcery.MOVE_JUGGLE -> {
                // Popped up again: a small ring under them and sparks thrown up.
                SHOCKS.add(new Shock(at.add(0.0D, -0.4D, 0.0D), UP, colour2, ticks, 0.5F));
                for (int i = 0; i < 10; i++) {
                    bit(at, new Vec3d(RANDOM.nextGaussian() * 0.05D, 0.2D + RANDOM.nextDouble() * 0.2D, RANDOM.nextGaussian() * 0.05D),
                            i % 2 == 0 ? second : main, 0.02F, 5 + RANDOM.nextInt(4), 1.0F, 1.0F);
                }
            }
            default -> { }
        }
        // A sorcerer's hit is magic: a sigil of their colours where it lands (2026-10-21: "look way more
        // magical"), bigger for the bigger moves; on every third link and every hard hit, as the server says
        // (2026-10-22: "don't make it as frequent, not on every hit"); and only for a hitter whose add-on gives
        // sigils, which the plain one does not (2026-12-07). The caller has asked it (withSigil).
        float sigilSize = !withSigil ? 0.0F : switch (move) {
            case Sorcery.MOVE_JAB, Sorcery.MOVE_JUGGLE -> 0.45F;
            case Sorcery.MOVE_BACKSTAB, Sorcery.MOVE_SPIN -> 0.6F;
            case Sorcery.MOVE_SPIN_180, Sorcery.MOVE_LUNGE -> 0.8F;
            case Sorcery.MOVE_KICKBACK, Sorcery.MOVE_COUNTER, Sorcery.MOVE_SHATTER, Sorcery.MOVE_SPIN_270, Sorcery.MOVE_PLUNGE -> 1.0F;
            case Sorcery.MOVE_LAUNCHER, Sorcery.MOVE_RISING_KICK -> 0.85F;
            case Sorcery.MOVE_SKY_KICK, Sorcery.MOVE_BLOWOUT, Sorcery.MOVE_SPIN_360 -> 1.3F;
            case Sorcery.MOVE_BOLT_PUNCH -> 0.6F + 0.7F * size;
            default -> 0.0F;
        };
        boolean flat = move == Sorcery.MOVE_LAUNCHER || (move >= Sorcery.MOVE_SPIN && move <= Sorcery.MOVE_SPIN_360);
        if (sigilSize > 0.0F) sigil(move == Sorcery.MOVE_LAUNCHER ? at.add(0.0D, -0.5D, 0.0D) : at, flat ? UP : along,
                colour, colour2, sigilSize);
        // The longer the chain, the more of the accent sprays off every hit.
        int extra = Math.round((multiplier - 1.0F) * 24.0F);
        for (int i = 0; i < extra; i++) {
            Bit bit = bit(at, randomDirection().multiply(0.15D + RANDOM.nextDouble() * 0.2D).add(along.multiply(0.1D)),
                    i % 2 == 0 ? second : WHITE, 0.01F, 6 + RANDOM.nextInt(8), 1.0F, 1.0F);
            bit.drag = 0.9F;
        }
    }

    /** A sorcerer's hit, landing: a sigil, where, facing which way, in what colours, since when, how big. */
    private record Sigil(Vec3d at, Vec3d normal, int colour, int colour2, int start, float size, int seed) {
    }

    private static final List<Sigil> SIGILS = new ArrayList<>();
    private static final float SIGIL_TICKS = 14.0F;

    /**
     * A sigil where a sorcerer's hit lands: two rings of pixels in their colours facing along the blow, a
     * six-pointed star turning between them, a glow, spreading as it fades; and motes of it spiralling off.
     * Only for those whose style has sigils ({@code PowerStyle#sigils}): not plainly, since 2026-12-07.
     */
    static void sigil(Vec3d at, Vec3d normal, int colour, int colour2, float size) {
        Vec3d n = normal.lengthSquared() > 1.0E-6D ? normal.normalize() : UP;
        SIGILS.add(new Sigil(at, n, colour, colour2, SorceryClient.ticks, size, RANDOM.nextInt(1 << 20)));
        Vec3d[] basis = planeOf(n);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 10; i++) {
            double angle = MathHelper.TAU * i / 10.0D + RANDOM.nextDouble() * 0.3D;
            Vec3d round = basis[0].multiply(Math.cos(angle)).add(basis[1].multiply(Math.sin(angle)));
            Vec3d from = at.add(round.multiply(size * 0.7D));
            Vec3d velocity = round.crossProduct(n).multiply(0.07D).add(n.multiply(0.04D)).add(round.multiply(0.02D));
            Bit bit = bit(from, velocity, i % 2 == 0 ? second : main, -0.004F, 10 + RANDOM.nextInt(6), 1.0F, 1.0F);
            bit.drag = 0.9F;
        }
    }

    /** Two directions across {@code normal}, at right angles to it and each other. */
    private static Vec3d[] planeOf(Vec3d normal) {
        Vec3d side = normal.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = normal.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        return new Vec3d[] {side, side.crossProduct(normal).normalize()};
    }

    private static void sigils(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        for (Sigil sigil : SIGILS) {
            float age = (time - sigil.start()) / SIGIL_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float grow = 0.55F + 0.45F * (1.0F - (1.0F - age) * (1.0F - age));
            float alpha = (float) Math.pow(1.0F - age, 1.4D);
            float radius = sigil.size() * grow;
            float[] main = floats(sigil.colour());
            float[] second = floats(sigil.colour2());
            Vec3d centre = sigil.at().subtract(eye);
            ring(buffer, matrix, centre, sigil.normal(), radius, main, alpha, time, sigil.seed(), false, age * 0.7F);
            ring(buffer, matrix, centre, sigil.normal(), radius * 0.66F, second, alpha * 0.9F, time, sigil.seed() + 5, false, age * 0.9F);
            Vec3d[] basis = planeOf(sigil.normal());
            double turn = (sigil.seed() % 360) * MathHelper.RADIANS_PER_DEGREE + age * 1.6D * ((sigil.seed() & 1) == 0 ? 1.0D : -1.0D);
            Vec3d[] points = new Vec3d[6];
            for (int k = 0; k < 6; k++) {
                double angle = turn + k * Math.PI / 3.0D;
                points[k] = sigil.at().add(basis[0].multiply(Math.cos(angle) * radius * 0.66D)).add(basis[1].multiply(Math.sin(angle) * radius * 0.66D));
            }
            float width = 0.012F + 0.02F * sigil.size();
            for (int k = 0; k < 6; k++) strip(buffer, matrix, points[k], points[(k + 2) % 6], eye, width, mixed(main, 0.3F), alpha * 0.8F);
            glow(buffer, matrix, centre, rotation, radius * 0.9F, main, 0.22F * alpha);
        }
    }

    /** Shattered: whatever this client was showing of {@code id}'s stun is over. */
    static void unstun(int id) {
        STUNNED.remove(id);
    }

    /** A smash down beginning: a ring at their feet, a flash, a burst of bits flung up as they drop. */
    static void smashDive(Vec3d feet, int colour, int colour2) {
        SHOCKS.add(new Shock(feet.add(0.0D, 1.0D, 0.0D), UP, colour, SorceryClient.ticks, 1.0F));
        flash(feet.add(0.0D, 1.0D, 0.0D), colour2, 5, 1.2F);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 18; i++) {
            Bit bit = bit(feet.add(0.0D, 1.0D, 0.0D), new Vec3d(RANDOM.nextGaussian() * 0.15D, 0.2D + RANDOM.nextDouble() * 0.3D,
                    RANDOM.nextGaussian() * 0.15D), i % 2 == 0 ? main : second, 0.01F, 8 + RANDOM.nextInt(6), 1.0F, 1.0F);
            bit.drag = 0.9F;
        }
    }

    /**
     * A smash down landing, at {@code feet}, its shockwave {@code reach} across after a fall of {@code fallen}
     * blocks: rings rolling out over the ground in both colours and white, a flash, the ground itself thrown
     * up in a ring of dust and debris, lightning running out over it, and for a long fall an explosion's puff.
     */
    static void smashLand(MinecraftClient client, Vec3d feet, float reach, int fallen, int colour, int colour2) {
        Vec3d at = feet.add(0.0D, 0.06D, 0.0D);
        int ticks = SorceryClient.ticks;
        float heavy = Math.min(1.0F, fallen / 12.0F);
        WAVES.add(new Wave(at, UP, colour, ticks, 12.0F, reach));
        WAVES.add(new Wave(at, UP, 0xFFFFFF, ticks + 1, 7.0F, reach * 0.45F));
        WAVES.add(new Wave(at, UP, colour2, ticks + 2, 10.0F, reach * 0.75F));
        flash(at.add(0.0D, 0.5D, 0.0D), 0xFFFFFF, 10, 2.5F + 0.25F * reach);
        flash(at.add(0.0D, 0.5D, 0.0D), colour, 14, 3.0F + 0.3F * reach);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 70; i++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU;
            Vec3d out = new Vec3d(Math.cos(angle), 0.0D, Math.sin(angle));
            double speed = (0.15D + RANDOM.nextDouble() * 0.25D) * (0.6D + reach / 6.0D);
            Bit bit = bit(at.add(out.multiply(0.4D)), out.multiply(speed).add(0.0D, 0.15D + RANDOM.nextDouble() * 0.3D, 0.0D),
                    i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.04F, 12 + RANDOM.nextInt(12), i % 4 == 0 ? 2.0F : 1.0F, 0.9F);
            bit.drag = 0.92F;
        }
        for (int i = 0; i < 6; i++) {
            double angle = i * MathHelper.TAU / 6.0D + RANDOM.nextDouble() * 0.5D;
            Vec3d to = at.add(Math.cos(angle) * reach * (0.7D + RANDOM.nextDouble() * 0.3D), 0.1D, Math.sin(angle) * reach * (0.7D + RANDOM.nextDouble() * 0.3D));
            addStrike(new Strike(at.add(0.0D, 0.2D, 0.0D), to, i % 2 == 0 ? colour : colour2, ticks - 2));
        }
        if (client.world != null) {
            // The ground itself, thrown up in a ring.
            BlockPos under = BlockPos.ofFloored(feet.x, feet.y - 0.2D, feet.z);
            net.minecraft.block.BlockState ground = client.world.getBlockState(under);
            if (!ground.isAir()) {
                net.minecraft.particle.BlockStateParticleEffect dust =
                        new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, ground);
                int count = 30 + Math.round(30.0F * heavy);
                for (int i = 0; i < count; i++) {
                    double angle = RANDOM.nextDouble() * MathHelper.TAU;
                    double r = RANDOM.nextDouble() * reach * 0.8D;
                    client.world.addParticle(dust, feet.x + Math.cos(angle) * r, feet.y + 0.1D, feet.z + Math.sin(angle) * r,
                            Math.cos(angle) * 0.3D, 0.2D + RANDOM.nextDouble() * 0.35D, Math.sin(angle) * 0.3D);
                }
            }
            if (heavy > 0.4F) client.world.addParticle(ParticleTypes.EXPLOSION_EMITTER, feet.x, feet.y + 0.5D, feet.z, 0.0D, 0.0D, 0.0D);
            else client.world.addParticle(ParticleTypes.EXPLOSION, feet.x, feet.y + 0.5D, feet.z, 0.0D, 0.0D, 0.0D);
        }
    }

    /**
     * A flier knocked out of the air, crashing into a face looking along {@code normal} at {@code at}, at {@code speed}
     * blocks a tick ({@code SorceryFall}). Into the ground, a smash landing's ring of the ground thrown up, rings, flashes
     * and bits, as big as the fall was fast, and a column of dust thrown up after; into a wall, the same across the
     * wall's face, its stone thrown off it.
     */
    static void crash(MinecraftClient client, Vec3d at, Vec3d normal, float speed, int colour, int colour2) {
        float heavy = MathHelper.clamp(speed / 2.0F, 0.3F, 1.0F);
        if (normal.y > 0.5D) {
            smashLand(client, at, 3.0F + 4.0F * heavy, Math.round(6.0F + 10.0F * heavy), colour, colour2);
            if (client.world != null) {
                for (int i = 0; i < 12 + Math.round(16.0F * heavy); i++) {
                    Vec3d out = spread(1.2D);
                    client.world.addParticle(ParticleTypes.CLOUD, at.x + out.x, at.y + 0.2D, at.z + out.z,
                            out.x * 0.15D, 0.15D + RANDOM.nextDouble() * 0.35D * heavy, out.z * 0.15D);
                }
            }
            return;
        }
        int ticks = SorceryClient.ticks;
        float reach = 2.5F + 3.0F * heavy;
        WAVES.add(new Wave(at, normal, colour, ticks, 10.0F, reach));
        WAVES.add(new Wave(at, normal, 0xFFFFFF, ticks + 1, 7.0F, reach * 0.5F));
        WAVES.add(new Wave(at, normal, colour2, ticks + 2, 9.0F, reach * 0.8F));
        flash(at, 0xFFFFFF, 8, 2.2F + 0.4F * reach);
        flash(at, colour, 12, 2.6F + 0.4F * reach);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 50; i++) {
            Bit bit = bit(at, normal.multiply(0.1D + RANDOM.nextDouble() * 0.25D).add(spread(0.5D)),
                    i % 3 == 0 ? second : i % 3 == 1 ? main : WHITE, 0.04F, 10 + RANDOM.nextInt(12), i % 4 == 0 ? 2.0F : 1.0F, 0.9F);
            bit.drag = 0.9F;
        }
        if (client.world != null) {
            net.minecraft.block.BlockState wall = client.world.getBlockState(BlockPos.ofFloored(at.subtract(normal.multiply(0.4D))));
            if (!wall.isAir()) {
                net.minecraft.particle.BlockStateParticleEffect dust =
                        new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, wall);
                for (int i = 0; i < 24 + Math.round(24.0F * heavy); i++) {
                    Vec3d off = normal.multiply(0.2D + RANDOM.nextDouble() * 0.4D).add(spread(0.6D));
                    client.world.addParticle(dust, at.x, at.y, at.z, off.x, off.y + 0.1D, off.z);
                }
            }
            client.world.addParticle(heavy > 0.6F ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, at.x, at.y, at.z,
                    0.0D, 0.0D, 0.0D);
        }
    }

    /**
     * Behind something plummeting, each tick ({@code SorceryFall}): its stunner's colours streaming off it, more the
     * faster it falls, and torn cloud (not round your own eyes: it would hang in front of them).
     */
    static void plummetTrail(Entity entity, int colour, int colour2, float speed) {
        Vec3d centre = entity.getBoundingBox().getCenter();
        float[] main = floats(colour);
        float[] second = floats(colour2);
        double width = Math.max(0.4D, entity.getWidth());
        int count = 2 + Math.round(3.0F * Math.min(1.0F, speed / 2.0F));
        for (int i = 0; i < count; i++) {
            Bit bit = bit(centre.add(spread(width)), spread(0.05D).add(0.0D, 0.04D, 0.0D), i % 2 == 0 ? main : second,
                    -0.002F, 8 + RANDOM.nextInt(8), i % 3 == 0 ? 1.6F : 1.0F, 0.7F);
            bit.drag = 0.85F;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null && speed > 0.6F && !firstPerson(client, entity)) {
            Vec3d at = centre.add(spread(width));
            client.world.addParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, 0.0D, 0.05D, 0.0D);
        }
    }

    /**
     * The bubble let go of crouching, bursting outward (it flies apart as it does when broken, told
     * separately): a ring rolling out over the ground and another facing the view, as far as it throws, a
     * flash, and its light flung out in a ball.
     */
    static void burstOut(Vec3d centre, float reach, int colour, int colour2) {
        int ticks = SorceryClient.ticks;
        WAVES.add(new Wave(centre, UP, colour, ticks, 10.0F, reach));
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d facing = client.player != null ? client.player.getEyePos().subtract(centre) : UP;
        WAVES.add(new Wave(centre, facing.lengthSquared() > 1.0E-4D ? facing.normalize() : UP, colour2, ticks + 1, 8.0F, reach * 0.8F));
        flash(centre, 0xFFFFFF, 8, 2.4F);
        flash(centre, colour, 12, 3.0F);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 80; i++) {
            Bit bit = bit(centre, randomDirection().multiply(reach / 9.0D * (0.7D + RANDOM.nextDouble() * 0.6D)),
                    i % 3 == 0 ? second : main, 0.01F, 10 + RANDOM.nextInt(8), i % 4 == 0 ? 2.0F : 1.0F, 1.0F);
            bit.drag = 0.88F;
        }
        CataclysmScreenShakeClient.addShake(centre, 0.9F, 16.0F, 8);
    }

    /**
     * A sparring dummy hit: what it did, in pixel digits rising over its head, bigger and brighter the
     * harder it was, in the caster's colour for a move of the chain; a heal (with no number) a ring.
     */
    static void dummyHit(Vec3d at, float amount, int move, int colour) {
        if (amount < 0.0F) {
            SHOCKS.add(new Shock(at, UP, 0xFFFFFF, SorceryClient.ticks, 1.0F));
            flash(at, 0xFFFFFF, 6, 1.0F);
            return;
        }
        String text = amount >= 10.0F ? Integer.toString(Math.round(amount)) : String.format(java.util.Locale.ROOT, "%.1f", amount);
        boolean plain = move == Sorcery.MOVE_JAB || move == Sorcery.MOVE_BOLT || move == Sorcery.MOVE_STUN;
        int shown = amount >= 12.0F ? mix(0xFFD24A, 0.2F) : plain ? 0xF0F0F0 : colour;
        Vec3d jitter = new Vec3d((RANDOM.nextDouble() - 0.5D) * 0.6D, RANDOM.nextDouble() * 0.2D, (RANDOM.nextDouble() - 0.5D) * 0.6D);
        NUMBERS.add(new Number(at.add(jitter), text, shown, SorceryClient.ticks, PX * (1.0F + Math.min(1.5F, amount / 10.0F))));
    }

    private static int mix(int rgb, float amount) {
        float[] mixed = mix(floats(rgb), amount);
        return Math.round(mixed[0] * 255.0F) << 16 | Math.round(mixed[1] * 255.0F) << 8 | Math.round(mixed[2] * 255.0F);
    }

    /** The dummies' numbers: pixel digits facing the view, popping up, rising and fading. */
    private static void numbers(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        Vector3f left = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation);
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation);
        for (Number number : NUMBERS) {
            float age = (time - number.start()) / NUMBER_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float pop = 1.0F + 0.6F * (float) Math.exp(-age * 14.0F);
            float size = number.size() * pop;
            float alpha = age < 0.6F ? 1.0F : 1.0F - (age - 0.6F) / 0.4F;
            Vec3d at = number.at().add(0.0D, age * 0.9D, 0.0D).subtract(eye);
            float[] colour = floats(number.colour());
            String text = number.text();
            float width = text.length() * 4.0F - 1.0F;
            for (int c = 0; c < text.length(); c++) {
                char ch = text.charAt(c);
                String glyph = ch == '.' ? "............" + ".#." : ch >= '0' && ch <= '9' ? SorceryCombo.DIGITS[ch - '0'] : null;
                if (glyph == null) continue;
                for (int cell = 0; cell < 15; cell++) {
                    if (glyph.charAt(cell) != '#') continue;
                    // Left to right as the viewer reads: the camera's +x is the viewer's left.
                    float across = (c * 4.0F + cell % 3 - width / 2.0F) * size;
                    float down = (cell / 3 - 2.0F) * size;
                    Vec3d pixel = at.add(-left.x() * across - up.x() * down, -left.y() * across - up.y() * down,
                            -left.z() * across - up.z() * down);
                    billboard(buffer, matrix, pixel, rotation, size * 0.55F, colour, alpha);
                }
            }
        }
    }

    /** A clash broken off: the light at the meeting point bursts and is gone. */
    static void broken(Vec3d at) {
        flash(at, 0xFFFFFF, 8, 2.0F);
        burst(at, 0xFFFFFF, 30, 0.35D);
        CataclysmScreenShakeClient.addShake(at, 0.5F, 16.0F, 6);
    }

    /** The beam gone out: where it last was breaks up and falls away, and bits drop off it. */
    static void collapse(Seen seen) {
        Vec3d[] path = seen.path;
        seen.path = null;
        seen.tip = null;
        if (path == null || seen.pathSide == null || seen.pathUp == null) return;
        float[] colour = floats(seen.colour);
        FADES.add(new Fade(path, seen.pathSide, seen.pathUp, colour, RANDOM.nextInt(), SorceryClient.ticks));
        for (int i = 1; i < path.length; i += 3) {
            bit(path[i], new Vec3d(RANDOM.nextGaussian() * 0.015D, RANDOM.nextDouble() * 0.01D, RANDOM.nextGaussian() * 0.015D),
                    colour, 0.02F, 8 + RANDOM.nextInt(14), 1.0F, 0.9F);
        }
    }

    // -------------------------------------------------------------------------
    // Every frame, at the end of the world
    // -------------------------------------------------------------------------

    static void render(WorldRenderContext context) {
        SorceryHand.frame();
        if ((SorceryClient.ticks & 63) == 0) SorceryHand.forget();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || context.matrixStack() == null || !busy(context.tickDelta())) return;

        // Our own buffers, drawn now, and the scene's depth put back first under Fabulous. See LateWorldDraw.
        VertexConsumerProvider.Immediate immediate = consumers();
        LateWorldDraw.prepareDepth();
        RenderLayer layer = layer();
        float[] previous = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            SorceryHand.drawing = true;
            VertexConsumer buffer = immediate.getBuffer(layer);
            dark = immediate.getBuffer(DARK);
            RenderLayer nearLayer = nearLayer();
            heldLight = immediate.getBuffer(nearLayer);
            heldDark = immediate.getBuffer(DARK_NEAR);
            draw(client, context, buffer);
            immediate.draw(DARK);
            immediate.draw(layer);
            immediate.draw(DARK_NEAR);
            immediate.draw(nearLayer);
        } finally {
            SorceryHand.drawing = false;
            dark = null;
            heldLight = null;
            heldDark = null;
            RenderSystem.setShaderColor(previous[0], previous[1], previous[2], previous[3]);
        }
    }

    /** Whether there is anything to draw at all this frame. */
    private static boolean busy(float tickDelta) {
        if (!BITS.isEmpty() || !TRAILS.isEmpty() || !FLASHES.isEmpty() || !SHOCKS.isEmpty() || !SIGILS.isEmpty() || !FADES.isEmpty()
                || !SHATTERS.isEmpty() || !STRIKES.isEmpty() || !PILLARS.isEmpty() || !STUNNED.isEmpty() || !HELD.isEmpty()
                || !STATUES.isEmpty() || !WAVES.isEmpty() || !NUMBERS.isEmpty() || !PADS.isEmpty() || !LASHES.isEmpty()
                || !SorceryClient.CLASHES.isEmpty() || SorceryCrystal.busy() || TelekinesisVisuals.busy()) {
            return true;
        }
        float time = SorceryClient.ticks + tickDelta;
        for (Seen seen : SorceryClient.SEEN.values()) {
            if (seen.flags != 0 || fading(seen, time) || time - seen.parryStart < PARRY_TICKS
                    || time - seen.parryHit < PARRY_TICKS) {
                return true;
            }
        }
        return false;
    }

    private static boolean fading(Seen seen, float time) {
        return (seen.flags & Sorcery.BUBBLE) == 0 && seen.bubbleEnd >= 0 && time - seen.bubbleEnd < BUBBLE_FADE_TICKS;
    }

    private static void draw(MinecraftClient client, WorldRenderContext context, VertexConsumer buffer) {
        float tickDelta = context.tickDelta();
        Camera camera = context.camera();
        Vec3d eye = camera.getPos();
        Quaternionf rotation = camera.getRotation();
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        float time = SorceryClient.ticks + tickDelta;
        Vector3f facing = camera.getHorizontalPlane();
        forward = new Vec3d(facing.x(), facing.y(), facing.z());

        for (Map.Entry<Integer, Seen> entry : SorceryClient.SEEN.entrySet()) {
            if (client.world.getEntityById(entry.getKey()) instanceof LivingEntity player) {
                caster(client, buffer, matrix, rotation, eye, player, entry.getValue(), entry.getKey(), time, tickDelta);
            }
        }

        for (ClashSeen clash : SorceryClient.CLASHES.values()) {
            if(clash.wardBeam)continue;
            clashLight(client, buffer, matrix, rotation, eye, clash, time, tickDelta);
        }
        SorceryCrystal.draw(client, buffer, matrix, rotation, eye, time, tickDelta);
        bolts(client, buffer, matrix, rotation, eye, tickDelta);
        trails(client, buffer, matrix, eye, tickDelta);
        marks(client, buffer, matrix, rotation, eye, time, tickDelta);
        statues(buffer, matrix, rotation, eye, time);
        waves(buffer, matrix, rotation, eye, time);
        fades(buffer, matrix, eye, time);
        shatters(buffer, matrix, eye, time);
        strikes(buffer, matrix, rotation, eye, time);
        pillars(buffer, matrix, rotation, eye, time);
        numbers(buffer, matrix, rotation, eye, time);
        pads(buffer, matrix, rotation, eye, time);
        lashes(client, buffer, matrix, rotation, eye, time, tickDelta);
        for (Shock shock : SHOCKS) {
            float age = (time - shock.start()) / SHOCK_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float[] colour = floats(shock.colour());
            Vec3d at = shock.at().subtract(eye);
            glow(buffer, matrix, at, rotation, shock.size() * (0.5F + 0.6F * age), mix(colour, 0.5F), 0.8F * (1.0F - age));
            ring(buffer, matrix, at, shock.normal(), shock.size() * (0.25F + 0.75F * age), colour,
                    (1.0F - age) * (1.0F - age), time, shock.start(), false, age * 0.8F);
        }
        sigils(buffer, matrix, rotation, eye, time);
        TelekinesisVisuals.draw(client, buffer, matrix, rotation, eye, time, tickDelta);
        bits(buffer, matrix, eye, rotation, tickDelta);
        for (Flash flash : FLASHES) {
            float age = (SorceryClient.ticks - flash.start() + tickDelta) / flash.length();
            if (age < 0.0F || age > 1.0F) continue;
            float size = flash.size() * (0.5F + age);
            float floor = size >= 1.0F ? floorUnder(client, flash.at(), size + 0.5F, eye) : Float.NEGATIVE_INFINITY;
            glow(buffer, matrix, flash.at().subtract(eye), rotation, size, floats(flash.colour()), 0.9F * (1.0F - age), floor);
        }
    }

    /**
     * Everything one caster has going: the bolt in the hand, the beam, the arm, the bubble, the parry; in their style,
     * where it has a say ({@link #style}).
     */
    private static void caster(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                               Vec3d eye, LivingEntity player, Seen seen, int seed, float time, float tickDelta) {
        int flags = seen.flags;
        boolean bubble = (flags & Sorcery.BUBBLE) != 0 ? !seen.shattered : fading(seen, time);
        boolean struck = seen.parryAt != null && seen.parryNormal != null && time - seen.parryHit < PARRY_TICKS;
        boolean parry = time - seen.parryStart < PARRY_TICKS || struck;
        if (flags == 0 && !bubble && !parry) return;

        boolean near = firstPerson(client, player);
        float scale = near ? SorceryHand.scale(client, player.getMainArm(), tickDelta) : 1.0F;
        Vec3d hand = handOf(client, player, tickDelta);
        float[] colour = floats(seen.colour);
        accent = floats(seen.colour2);

        // What is held at your own hand, drawn whole whatever it is pushed into; the dark accents with it.
        VertexConsumer held = near && heldLight != null ? heldLight : buffer;
        VertexConsumer worldDark = dark;
        PowerStyle style = style(seed);
        if (held != buffer) dark = heldDark;

        if ((flags & Sorcery.LOADED) != 0) {
            float charge = chargeOf(seen);
            // Fuller is brighter and steadier; full, it throbs.
            float throb = charge >= 0.99F ? 0.75F + 0.25F * MathHelper.sin(time * 1.4F) : 0.85F + 0.15F * MathHelper.sin(time * 0.6F);
            float size = (0.07F + 0.18F * charge) * scale;
            Vec3d at = hand.subtract(eye);
            glow(held, matrix, at, rotation, size * 2.4F, colour, 0.35F * throb);
            glow(held, matrix, at, rotation, size, mix(colour, 0.4F), 0.7F * throb);
            float core = (0.75F + 1.25F * charge) * PX * scale;
            orb(held, matrix, at, core, core + (1.0F + 0.5F * charge) * PX * scale, colour, time, seed, throb);
            if ((flags & Sorcery.CHARGING) != 0 || charge > 0.2F) spikes(held, matrix, at, eye, seen, charge, colour, time, scale);
        }
        dark = worldDark;

        if ((flags & Sorcery.BEAM) != 0) {
            // Into where the clash's beams meet; the great light there is the clash's, drawn once.
            ClashSeen clash = seen.clash >= 0 ? SorceryClient.CLASHES.get(seen.clash) : null;
            seen.clashPoint = clash != null ? clash.shown() : null;
            if (seen.clashPoint != null) beam(client, buffer, matrix, rotation, player, seen, hand, eye, colour, seed, time, tickDelta, scale);
        }

        if ((flags & Sorcery.MENDING) != 0 && bubble) mend(client, buffer, matrix, rotation, eye, player, seen, colour, seed, time, tickDelta);

        if ((flags & Sorcery.SMASHING) != 0) {
            // Diving: a comet, a white-hot head at their feet and a tail of light streaming up behind them.
            Vec3d feet = player.getLerpedPos(tickDelta);
            Vec3d tail = feet.add(0.0D, player.getHeight() + 1.6D, 0.0D);
            float throb = 0.85F + 0.15F * MathHelper.sin(time * 2.3F);
            glow(buffer, matrix, feet.subtract(eye), rotation, 0.9F * throb, colour, 0.55F);
            glow(buffer, matrix, feet.subtract(eye), rotation, 0.35F * throb, WHITE, 0.8F);
            if (!near) {
                softTaper(buffer, matrix, feet, tail, eye, 0.55F * throb, 0.05F, colour, 0.45F, 0.0F);
                strip(buffer, matrix, feet, feet.lerp(tail, 0.6D), eye, 0.06F, WHITE, 0.7F);
            }
        }

        if ((flags & Sorcery.RIPOSTE) != 0 && seen.riposte >= 0
                && client.world.getEntityById(seen.riposte) instanceof LivingEntity target) {
            // The answer owed: a tether to them (of lightning, or a wisp), and a ring round them closing as time runs out.
            Vec3d to = target.getLerpedPos(tickDelta).add(0.0D, target.getHeight() * 0.55D, 0.0D);
            float left = MathHelper.clamp((seen.riposteUntil - time) / 30.0F, 0.0F, 1.0F);
            int roll = SorceryClient.ticks;
            if (style.lightning()) {
                fork(buffer, matrix, hand, to, eye, colour, seed * 3 + 1, roll, 0.7F);
                fork(buffer, matrix, hand, to, eye, accent, seed * 5 + 2, roll + 7, 0.45F);
            } else {
                wisp(buffer, matrix, hand, to, eye, colour, seed * 3 + 1, time, 1.0F);
                wisp(buffer, matrix, hand, to, eye, accent, seed * 5 + 2, time + 40.0F, 0.6F);
            }
            ring(buffer, matrix, to.subtract(eye), UP, (0.4F + 0.7F * left) * (float) Math.max(0.6D, target.getWidth()), colour,
                    0.5F + 0.4F * (1.0F - left), time, seed + 17, false, 0.0F);
        }

        if (!near && (flags & (Sorcery.LOADED | Sorcery.BEAM)) != 0) {
            float power = (flags & Sorcery.BEAM) != 0 ? 1.0F : 0.5F + 0.5F * chargeOf(seen);
            armArcs(buffer, matrix, player, hand, eye, colour, seed, power, tickDelta, style.lightning());
        }

        if (bubble) {
            Vec3d centre = player.getLerpedPos(tickDelta).add(0.0D, player.getHeight() * 0.5D, 0.0D);
            bubble(buffer, matrix, player, centre, eye, seen, colour, time, tickDelta, style.formation());
        }

        if (parry) {
            if (struck) {
                // Where what it stopped struck, facing it: bigger and brighter, a glow of its accent, dissolving.
                float hitAge = (time - seen.parryHit) / PARRY_TICKS;
                Vec3d centre = player.getLerpedPos(tickDelta).add(seen.parryAt).subtract(eye);
                float radius = 0.45F + 0.25F * Math.min(1.0F, hitAge * 4.0F);
                ring(buffer, matrix, centre, seen.parryNormal, radius, colour, 1.0F, time, seed + seen.parryHit, true,
                        MathHelper.clamp((hitAge - 0.35F) / 0.65F, 0.0F, 1.0F));
                glow(buffer, matrix, centre, rotation, 0.6F * (1.0F - hitAge), accent, 0.5F * (1.0F - hitAge));
            } else {
                float since = time - seen.parryStart;
                Vec3d look = player.getRotationVec(tickDelta);
                // Grows as it comes up; then, at the end, its pixels go one by one, drifting outward. Held on
                // into the bubble, it goes at once.
                float radius = (0.35F + 0.3F * Math.min(1.0F, since / 8.0F)) * scale;
                float dissolve = MathHelper.clamp((since / PARRY_TICKS - 0.4F) / 0.6F, 0.0F, 1.0F);
                if ((flags & Sorcery.BUBBLE) != 0) dissolve = Math.max(dissolve, MathHelper.clamp((time - seen.bubbleStart) / 4.0F, 0.0F, 1.0F));
                if (held != buffer) dark = heldDark;
                ring(held, matrix, hand.add(look.multiply(0.25D * scale)).subtract(eye), look, radius, colour, 0.9F,
                        time, seed + seen.parryStart, true, dissolve);
                dark = worldDark;
            }
        }
    }

    /**
     * The style the entity {@code id}'s Sorcery is drawn in: their domains' and their character's, as the server told
     * this client ({@link ClientPowerStyles}). Plain for anybody it was not told about.
     */
    static PowerStyle style(int id) {
        return ClientPowerStyles.of(SorceryPower.INSTANCE, id);
    }

    /**
     * Whether the entity {@code id}'s Sorcery crackles with lightning: their style's {@link PowerStyle#lightning}, plainly
     * not (2026-12-12). What was lightning is drawn calm for everyone else. -1, nobody's: plain.
     */
    static boolean electric(int id) {
        return id >= 0 && style(id).lightning();
    }

    /** Whether anyone of {@code ids} crackles: a clash's arcs are there if anyone in it has lightning. */
    static boolean electric(int[] ids) {
        for (int id : ids) {
            if (electric(id)) return true;
        }
        return false;
    }

    /**
     * Whether what is being made now crackles. While a Sorcery moment the server tells of is made
     * ({@code SorceryClient.event}), whether whoever it is of, or the other in it, has lightning ({@link #forMoment});
     * otherwise yes, so that what other powers make with these strokes ({@link SorceryStrokes}: the Illagers') stays as
     * it was drawn.
     */
    private static boolean electricNow = true;

    /** A Sorcery moment of {@code id}'s, with {@code otherId} (-1 for none), about to be made: see {@link #electricNow}. */
    static void forMoment(int id, int otherId) {
        electricNow = electric(id) || electric(otherId);
    }

    /** That moment made: back to as it was. */
    static void momentDone() {
        electricNow = true;
    }

    /** {@code sound} as this moment plays it: as it is with lightning, otherwise as the calm play it ({@code PowerStyle.calm}). */
    static net.minecraft.sound.SoundEvent voiced(net.minecraft.sound.SoundEvent sound) {
        return electricNow ? sound : PowerStyle.calm(sound);
    }

    /** {@link #electricNow}, for {@link SorceryCrystal}'s formations. */
    static boolean electricNow() {
        return electricNow;
    }

    /** How big the bolt in the hand is, 0 to 1, as drawn. */
    private static float chargeOf(Seen seen) {
        return MathHelper.clamp(seen.shownCharge, 0.0F, 1.0F);
    }

    /**
     * Where the casting hand is. In your own first-person view, at the fingertips of the arm as it is drawn,
     * on the same pixel whatever your field of view ({@link SorceryHand}); otherwise out in front of the
     * shoulder, along the look.
     */
    static Vec3d handOf(MinecraftClient client, LivingEntity player, float tickDelta) {
        if (firstPerson(client, player)) {
            return SorceryHand.tip(client, player.getMainArm(), tickDelta);
        }
        Vec3d look = player.getRotationVec(tickDelta);

        float bodyYaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d bodyRight = new Vec3d(-MathHelper.cos(bodyYaw), 0.0D, -MathHelper.sin(bodyYaw));
        if (player.getMainArm() == Arm.LEFT) bodyRight = bodyRight.multiply(-1.0D);
        double shoulder = player.getHeight() * 0.76D;
        return player.getLerpedPos(tickDelta).add(0.0D, shoulder, 0.0D).add(bodyRight.multiply(0.35D)).add(look.multiply(0.7D));
    }

    /**
     * The casting arm, shoulder to hand. In your own first-person view, the arm as it is drawn; otherwise
     * from the shoulder out along the look.
     */
    static Vec3d[] armOf(MinecraftClient client, LivingEntity player, float tickDelta) {
        if (firstPerson(client, player)) {
            return new Vec3d[] {SorceryHand.shoulder(client, player.getMainArm(), tickDelta),
                    SorceryHand.tip(client, player.getMainArm(), tickDelta)};
        }
        Vec3d hand = handOf(client, player, tickDelta);
        Vec3d look = player.getRotationVec(tickDelta);
        return new Vec3d[] {hand.subtract(look.multiply(0.7D)), hand};
    }

    /**
     * Where a hand mending the bubble is, {@code side} 1 the right and -1 the left: up and out from the
     * shoulder, as the arm is posed; in your own first-person view, in the hand as it is drawn (or where an
     * empty one would be), through the hand's own lens ({@link SorceryHand}). It was a point low at each
     * side of the view, where no hand was, so the beams came out of nothing (2026-10-21).
     */
    private static Vec3d mendHand(MinecraftClient client, LivingEntity player, int side, float tickDelta) {
        Arm arm = side > 0 ? Arm.RIGHT : Arm.LEFT;
        // In first person both arms are drawn raised while mending ({@code SorceryMendingArms}); on a body,
        // the hand as the posed model drew it.
        if (firstPerson(client, player)) return SorceryHand.hand(client, arm, tickDelta);
        Vec3d drawn = SorceryHand.bodyHand(player.getId(), arm);
        if (drawn != null) return drawn;
        float bodyYaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(bodyYaw), 0.0D, -MathHelper.sin(bodyYaw));
        double height = player.getHeight() * 0.76D;
        Vec3d shoulder = player.getLerpedPos(tickDelta).add(0.0D, height, 0.0D).add(right.multiply(side * 0.37D));
        return shoulder.add(mendDirection(player, side, tickDelta).multiply(0.62D));
    }

    /** Which way a mending arm points: mostly up, out to its side, a little forward. */
    private static Vec3d mendDirection(LivingEntity player, int side, float tickDelta) {
        float bodyYaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(bodyYaw), 0.0D, -MathHelper.sin(bodyYaw));
        Vec3d forward = new Vec3d(-MathHelper.sin(bodyYaw), 0.0D, MathHelper.cos(bodyYaw));
        return UP.multiply(0.86D).add(right.multiply(side * 0.45D)).add(forward.multiply(0.2D)).normalize();
    }

    /**
     * Mending the bubble: a beam from each raised hand into its inside above them, reaching up as the
     * arms go up, jagged, bright, lightning round it; where each touches, a splash of light on the bubble.
     */
    private static void mend(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye,
                             LivingEntity player, Seen seen, float[] colour, int seed, float time, float tickDelta) {
        Vec3d centre = player.getLerpedPos(tickDelta).add(0.0D, player.getHeight() * 0.5D, 0.0D);
        float grown = MathHelper.clamp((time - seen.mendStart) / 7.0F, 0.0F, 1.0F);
        float over = MathHelper.clamp(seen.integrity - 1.0F, 0.0F, 1.0F);
        int roll = SorceryClient.ticks;
        // Right up to the shell, however big it is (2026-10-21: on a big one they stopped well inside it),
        // the splash where each lands on it.
        double inner = Math.max(0.2D, seen.bubbleRadius - MEND_SHORT);
        float splash = 0.34F;
        for (int side = -1; side <= 1; side += 2) {
            Vec3d hand = mendHand(client, player, side, tickDelta);
            Vec3d touch = centre.add(mendDirection(player, side, tickDelta).multiply(inner));
            Vec3d tip = hand.lerp(touch, grown);
            float flicker = 0.75F + 0.25F * noise(seed + side * 13, roll);
            float strain = 1.0F + 0.5F * over;
            softTaper(buffer, matrix, hand, tip, eye, 0.2F * flicker * strain, 0.26F * flicker * strain, colour, 0.45F, 0.55F);
            strip(buffer, matrix, hand, tip, eye, 0.045F * strain, WHITE, 0.9F * flicker);
            if (electric(player.getId())) {
                fork(buffer, matrix, hand, tip, eye, colour, seed * 7 + side, roll, 0.9F);
                fork(buffer, matrix, hand, tip, eye, accent, seed * 11 + side, roll + 3, 0.6F);
                fork(buffer, matrix, hand, tip, eye, WHITE, seed * 17 + side, roll + 5, 0.4F);
            }
            glow(buffer, matrix, hand.subtract(eye), rotation, 0.18F * strain, colour, 0.7F);
            if (grown >= 1.0F) {
                Vec3d at = touch.subtract(eye);
                Vec3d normal = touch.subtract(centre).normalize();
                glow(buffer, matrix, at, rotation, splash * flicker, colour, 0.55F);
                glow(buffer, matrix, at, rotation, splash * 0.4F, WHITE, 0.85F);
                ring(buffer, matrix, at, normal, Math.min(splash, 0.2F + 0.06F * MathHelper.sin(time * 1.3F + side)), accent, 0.85F,
                        time, seed + side * 31, true, 0.0F);
            }
        }
        // The heart of it: a light at the caster, throbbing with the strain.
        float throb = 0.75F + 0.25F * MathHelper.sin(time * (1.2F + over));
        glow(buffer, matrix, centre.subtract(eye), rotation, (float) seen.bubbleRadius * 0.5F * throb, colour, 0.12F + 0.1F * over);
    }

    /** How far short of the bubble's shell the mending beams end. */
    private static final double MEND_SHORT = 0.12D;

    /**
     * The casting arm, seen from outside: a glow down it, and, crackling ({@code electric}), small arcs between points
     * on it, thrown anew every tick. The arm itself glowing is {@link SorceryArmGlow}.
     */
    private static void armArcs(VertexConsumer buffer, Matrix4f matrix, LivingEntity player, Vec3d hand, Vec3d eye,
                                float[] colour, int seed, float power, float tickDelta, boolean electric) {
        Vec3d look = player.getRotationVec(tickDelta);
        Vec3d shoulder = hand.subtract(look.multiply(0.7D));
        softTaper(buffer, matrix, shoulder, hand, eye, 0.18F, 0.28F, colour, 0.06F * power, 0.16F * power);
        if (!electric) return;
        int roll = SorceryClient.ticks;
        for (int arc = 0; arc < 2; arc++) {
            if (noise(seed + arc, roll) < 0.3F) continue;
            float from = 0.1F + 0.45F * noise(seed + arc, roll * 3);
            float to = Math.min(1.0F, from + 0.25F + 0.35F * noise(seed + arc, roll * 3 + 1));
            Vec3d a = shoulder.lerp(hand, from).add(scatter(seed + arc * 7, roll, 0.16D));
            Vec3d b = shoulder.lerp(hand, to).add(scatter(seed + arc * 7 + 3, roll, 0.16D));
            fork(buffer, matrix, a, b, eye, colour, seed * 31 + arc + 101, roll, 0.6F * power);
        }
    }

    /** A point within {@code size} of nothing, the same for the same seed and roll. */
    private static Vec3d scatter(int seed, int roll, double size) {
        return new Vec3d((noise(seed, roll * 5) - 0.5F) * size, (noise(seed, roll * 5 + 1) - 0.5F) * size,
                (noise(seed, roll * 5 + 2) - 0.5F) * size);
    }

    // -------------------------------------------------------------------------
    // The beam
    // -------------------------------------------------------------------------

    /**
     * Where a beam is aimed. In a duel, the meeting point. On someone (the server says who: it stays on
     * them while the aim is near), a spot on their body that moves every few ticks, so it crawls over
     * them. On a block, where it touched, held until the aim has gone far enough and then stepping
     * there, so it crawls over the ground. Otherwise as far as it reaches along the look, for the moment
     * before the server sees it is on nothing and puts it out.
     */
    private static Vec3d beamEnd(MinecraftClient client, LivingEntity player, Seen seen, Vec3d hand, float tickDelta,
                                 float reach, float time) {
        seen.beamHit = false;
        if (seen.clash >= 0 && seen.clashPoint != null) {
            seen.anchor = null;
            return seen.clashPoint;
        }

        Entity target = seen.target >= 0 ? client.world.getEntityById(seen.target) : null;
        if (target != null) {
            seen.anchor = null;
            seen.beamHit = true;
            int step = (int) (time / 4.0F);
            int seed = target.getId();
            return target.getLerpedPos(tickDelta).add((noise(seed + step, 1) - 0.5F) * target.getWidth() * 0.6D,
                    target.getHeight() * (0.3D + 0.5D * noise(seed + step, 2)),
                    (noise(seed + step, 3) - 0.5F) * target.getWidth() * 0.6D);
        }

        Vec3d from = player.getCameraPosVec(tickDelta);
        Vec3d look = player.getRotationVec(tickDelta);
        Vec3d to = from.add(look.multiply(reach));
        HitResult block = client.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        if (block.getType() == HitResult.Type.MISS) {
            seen.anchor = null;
            return to;
        }
        Vec3d touched = block.getPos();
        double step = 0.5D + 0.05D * touched.distanceTo(from);
        if (seen.anchor == null || seen.anchor.distanceTo(touched) > step) seen.anchor = touched;
        seen.beamHit = true;
        return seen.anchor;
    }

    private record BeamPath(Vec3d[] points,Vec3d side,Vec3d up) {}
    public record AnchoredBeam(Vec3d hand,Vec3d tip,int colour,int highlight,int seed) {}

    /** The same continuous Sorcery beam used in duels, with both endpoints supplied by another spell. */
    public static void drawAnchoredBeams(WorldRenderContext context,List<AnchoredBeam> beams,float time) {
        if(beams.isEmpty())return;
        var pos=context.matrixStack().peek().getPositionMatrix();
        var eye=context.camera().getPos();var rotation=context.camera().getRotation();
        var out=consumers();var activeLayer=layer();
        LateWorldDraw.prepareDepth();
        VertexConsumer buffer=out.getBuffer(activeLayer);
        float[] previous=accent;
        try {
            for(var b:beams){
                Vec3d axis=b.tip().subtract(b.hand());if(axis.lengthSquared()<.0025)continue;
                float[] colour=floats(b.colour());accent=floats(b.highlight());
                Vec3d hand=b.hand().subtract(eye),tip=b.tip().subtract(eye);
                glow(buffer,pos,hand,rotation,.22f,colour,.45f);
                orb(buffer,pos,hand,1.25f*PX,2.25f*PX,colour,time,b.seed()+7,1f);
                continuousBeam(buffer,pos,b.hand(),b.tip(),axis.normalize(),eye,colour,b.seed(),time,0,
                        hand.lengthSquared()<36*36?.2:.4,true);
                float swell=.8f+.2f*MathHelper.sin(time*2.1f);
                glow(buffer,pos,tip,rotation,.8f*swell,colour,.55f);
                glow(buffer,pos,tip,rotation,.35f*swell,WHITE,.7f);
                orb(buffer,pos,tip,2.5f*PX*swell,4.5f*PX*swell,colour,time*1.5f,b.seed(),1f);
            }
            out.draw(activeLayer);
        } finally {accent=previous;}
    }

    /**
     * The beam's body from {@code hand} to {@code tip}; crackling ({@code electric}, {@link #electric}), it zig-zags
     * between kinks thrown anew and flickers, and its thread is thrown into a new shape; calm, it waves smoothly, glows
     * steadily, and its thread winds slowly round it.
     */
    private static BeamPath continuousBeam(VertexConsumer buffer,Matrix4f matrix,Vec3d hand,Vec3d tip,Vec3d look,
                                           Vec3d eye,float[] colour,int seed,float time,float buckle,double spacing,
                                           boolean electric) {
        Vec3d along=tip.subtract(hand);
        double length=along.length();
        Vec3d dir = along.multiply(1.0D / length);
        Vec3d side = dir.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = dir.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(dir).normalize();
        // It leaves the hand along the look and curves to wherever the tip has got to.
        Vec3d control = hand.add(look.multiply(length * 0.5D));

        int n = Math.max(3, MathHelper.ceil(length / spacing));
        int roll = (int) (time / 2.0F);
        float flicker = electric ? 0.75F + 0.25F * noise(seed, roll) : 0.9F + 0.1F * MathHelper.sin(time * 0.6F + seed);
        // Bent out of line in the tug, it buckles: it gutters and dims, and its zig-zag goes wild (calm, it dims).
        if (buckle > 0.0F) flicker *= 1.0F - 0.45F * buckle * (electric ? noise(seed + 3, SorceryClient.ticks) : 0.6F);
        float jag = electric ? 0.13F * (1.0F + 1.8F * buckle) : 0.0F;
        Vec3d[] path = new Vec3d[n + 1];
        Vec3d[] at = new Vec3d[n + 1];
        float[][] coreColour = new float[n + 1][];
        float[] coreAlpha = new float[n + 1];
        float[][] layerColour = new float[n + 1][];
        float[] layerAlpha = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double u = 1.0D - t;
            Vec3d point = hand.multiply(u * u).add(control.multiply(2.0D * u * t)).add(tip.multiply(t * t));
            float s = (float) (t * length);
            if (i > 0 && i < n) {
                // Pinned at both ends, at the hand and on what it is on. Between: slow waves, and
                // lightning's zig-zag, kinks every few points with straight runs between.
                float pinned = MathHelper.sin(MathHelper.PI * (float) t);
                float sway = MathHelper.sin(s * 2.3F - time * 0.9F + seed) * 0.04F;
                float heave = MathHelper.sin(s * 1.7F - time * 0.75F + seed * 1.7F) * 0.04F;
                float k = i / 3.0F;
                int k0 = MathHelper.floor(k);
                float jagA = MathHelper.lerp(k - k0, kink(seed, roll, k0, 0), kink(seed, roll, k0 + 1, 0)) * jag;
                float jagB = MathHelper.lerp(k - k0, kink(seed, roll, k0, 1), kink(seed, roll, k0 + 1, 1)) * jag;
                point = point.add(side.multiply((sway + jagA) * pinned)).add(up.multiply((heave + jagB) * pinned));
            }
            path[i] = point;
            at[i] = point.subtract(eye);
            float pulse = pulse(s, time);
            coreColour[i] = mix(colour, 0.55F + 0.45F * pulse);
            coreAlpha[i] = 0.95F * flicker;
            layerColour[i] = pulse > 0.05F ? mix(colour, 0.3F * pulse) : colour;
            layerAlpha[i] = (0.16F + 0.34F * pulse) * flicker;
        }

        tube(buffer, matrix, at, side, up, PX, coreColour, coreAlpha);
        tube(buffer, matrix, at, side, up, 2.0F * PX, layerColour, layerAlpha);
        layerPixels(buffer, matrix, at, (float) length, side, up, 2.0F * PX, colour, time, seed);

        float throb = 0.85F + 0.15F * MathHelper.sin(time * 1.7F);
        for (int i = 0; i < n; i += 2) {
            int j = Math.min(i + 2, n);
            softTaper(buffer, matrix, path[i], path[j], eye, 0.36F * throb, 0.36F * throb, colour, 0.22F * flicker, 0.22F * flicker);
        }
        thread(buffer, matrix, path, side, up, eye, colour, seed, time, electric);
        return new BeamPath(path,side,up);
    }

    /**
     * The beam: lightning with give in it. A core two pixels square inside a translucent second layer
     * four pixels square, zig-zagging between kinks thrown into a new shape every two ticks and flickering
     * with them, slow waves running down it; pulses running from the hand; the layer's pixels flashing as
     * a current carries them along; round it a soft glow and the crackling thread; and near the tip,
     * branches reaching for what it is on.
     */
    private static void beam(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                             LivingEntity player, Seen seen, Vec3d hand, Vec3d eye, float[] colour, int seed,
                             float time, float tickDelta, float scale) {
        float reach = Math.min(seen.beamRange, (SorceryClient.ticks - seen.beamStart + tickDelta) * seen.beamExtend);
        Vec3d aim = beamEnd(client, player, seen, hand, tickDelta, reach, time);

        // The tip follows the aim a moment late, so the beam bends as it is swung, reaches out from the
        // hand instead of being there at once, and steps rather than jumps when its end moves.
        long now = System.nanoTime();
        float seconds = seen.tipNanos == 0L ? 0.0F : Math.min(0.1F, (now - seen.tipNanos) / 1.0E9F);
        seen.tipNanos = now;
        seen.tip = seen.tip == null ? hand : seen.tip.lerp(aim, 1.0D - Math.exp(-seconds / TIP_LAG_SECONDS));
        Vec3d tip = seen.tip;

        Vec3d handAt = hand.subtract(eye);
        glow(buffer, matrix, handAt, rotation, 0.22F * scale, colour, 0.45F);
        orb(buffer, matrix, handAt, 1.25F * PX * scale, 2.25F * PX * scale, colour, time, seed + 7, 1.0F);

        Vec3d along = tip.subtract(hand);
        double length = along.length();
        if (length < 0.05D) {
            seen.path = null;
            return;
        }

        ClashSeen inClash = seen.clash >= 0 ? SorceryClient.CLASHES.get(seen.clash) : null;
        float buckle = inClash != null ? 1.0F - inClash.strengthOf(player.getId()) : 0.0F;
        boolean electric = electric(player.getId());
        BeamPath geometry=continuousBeam(buffer,matrix,hand,tip,player.getRotationVec(tickDelta),eye,colour,seed,time,buckle,.2,electric);
        Vec3d[] path=geometry.points();
        int n=path.length-1;
        seen.path=path;
        seen.pathSide=geometry.side();
        seen.pathUp=geometry.up();
        legs(client, buffer, matrix, rotation, player, seen, path, hand, eye, colour, seed, time, tickDelta);
        // Buckling, it throws arcs off itself along its length (crackling).
        if (electric && buckle > 0.25F) {
            int tick = SorceryClient.ticks;
            for (int arc = 0; arc < 1 + Math.round(buckle * 3.0F); arc++) {
                if (noise(seed + arc * 7, tick) > 0.3F + 0.6F * buckle) continue;
                int from = 1 + (int) (noise(seed + arc * 11, tick) * (n - 2));
                Vec3d a = path[from];
                Vec3d b = a.add(scatter(seed + arc * 13, tick, 0.9D));
                fork(buffer, matrix, a, b, eye, arc % 2 == 0 ? accent : colour, seed * 37 + arc, tick, 0.5F + 0.5F * buckle);
            }
        }

        Vec3d tipAt = tip.subtract(eye);
        if (seen.clash >= 0) {
            float swell = 0.8F + 0.2F * MathHelper.sin(time * 2.1F);
            glow(buffer, matrix, tipAt, rotation, 0.8F * swell, colour, 0.55F);
            glow(buffer, matrix, tipAt, rotation, 0.35F * swell, WHITE, 0.7F);
            orb(buffer, matrix, tipAt, 2.5F * PX * swell, 4.5F * PX * swell, colour, time * 1.5F, seed, 1.0F);
        } else {
            // A blob at the tip, biggest while it is still reaching out.
            boolean reaching = !seen.beamHit && reach < seen.beamRange - 0.01F;
            float blob = reaching ? 2.0F : seen.beamHit ? 1.5F : 1.0F;
            glow(buffer, matrix, tipAt, rotation, 0.12F + 0.1F * blob, colour, 0.5F);
            orb(buffer, matrix, tipAt, blob * PX, (blob + 1.0F) * PX, colour, time, seed, 1.0F);
        }
    }

    /**
     * A clash's great light, where its beams meet: a blinding white heart inside glows in all their colours,
     * swelling and flickering, arcs thrown off it every tick in their colours (more, and longer, the harder it
     * is fought), a spinning cube at its heart, and a lens flare across the view. With five in it, it swells
     * and flickers faster and faster, brighter and brighter, throwing lightning down at the ground.
     */
    private static void clashLight(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                                   Vec3d eye, ClashSeen clash, float time, float tickDelta) {
        Vec3d point = clash.shown();
        Vec3d at = point.subtract(eye);
        int[] members = membersColours(clash);
        int count = Math.max(1, members.length);
        float[][] colours = new float[count][];
        for (int i = 0; i < count; i++) colours[i] = floats(i < members.length ? members[i] : 0xFFFFFF);
        int seed = clash.id * 7919;
        int roll = SorceryClient.ticks;
        float swelling = clash.overloaded(tickDelta);
        // Swelling, and in its breath drawn in on itself, before it goes off.
        float grow = (1.0F + 2.6F * swelling * swelling + 0.12F * Math.max(0, members.length - 2)) * (1.0F - 0.65F * clash.breath(tickDelta));
        // A beam of one's own (a clash of one, 2026-12-06): only where it strikes, a smaller light.
        if (clash.members.length < 2) grow *= 0.4F;
        float swell = (0.85F + 0.15F * MathHelper.sin(time * (1.9F + 7.0F * swelling)) + 0.1F * noise(seed, roll)) * grow;
        // Swelling, the crystal growing in it holds the light: its white heart stays small enough to see it by.
        float held = 1.0F / (1.0F + 1.8F * swelling);
        // Never into the ground under it.
        float floor = floorUnder(client, point, 3.2F * swell + 1.0F, eye);
        for (float[] colour : colours) {
            glow(buffer, matrix, at, rotation, 3.2F * swell, colour, (0.7F / count + 0.2F * swelling) * (1.0F - 0.4F * swelling), floor);
        }
        glow(buffer, matrix, at, rotation, 1.6F * swell * held, WHITE, 0.6F + 0.35F * swelling, floor);
        glow(buffer, matrix, at, rotation, 0.7F * swell * held, WHITE, 0.95F, floor);
        orb(buffer, matrix, at, 3.0F * PX * swell * held, 5.5F * PX * swell * held, WHITE, time * (2.0F + 6.0F * swelling), seed, 1.0F);
        // Arcs, and lightning at the ground, if anyone in it crackles.
        boolean electric = electric(clash.members);
        int arcs = electric ? 8 + Math.round(6.0F * clash.struggle + 10.0F * swelling) : 0;
        for (int arc = 0; arc < arcs; arc++) {
            if (noise(seed + arc, roll) < 0.2F) continue;
            Vec3d direction = scatter(seed + arc * 17, roll, 2.0D);
            if (direction.lengthSquared() < 1.0E-3D) continue;
            double reach = (0.8D + 2.4D * noise(seed + arc * 5, roll)) * (1.0D + 0.4D * clash.struggle + 1.5D * swelling);
            fork(buffer, matrix, point, point.add(direction.normalize().multiply(reach)), eye, colours[arc % count],
                    seed * 13 + arc, roll, 1.3F + swelling);
        }
        if (electric && swelling > 0.0F) {
            for (int bolt = 0; bolt < 1 + Math.round(4.0F * swelling); bolt++) {
                if (noise(seed + bolt * 3, roll) > 0.3F + 0.5F * swelling) continue;
                Vec3d ground = point.add((noise(seed + bolt, roll * 7) - 0.5F) * 12.0F, -2.5D - 2.0D * noise(seed + bolt, roll * 7 + 1),
                        (noise(seed + bolt, roll * 7 + 2) - 0.5F) * 12.0F);
                lightning(buffer, matrix, point, ground, eye, colours[bolt % count], seed * 31 + bolt, roll, 1.2F + swelling);
            }
        }
        lensFlare(client, buffer, matrix, rotation, point, eye, mix(colours[0], 0.3F), 1.0F + swelling);
    }

    /**
     * A lens flare for a light at {@code point}: a long thin streak across the view through it, and ghosts
     * of it strung along the line from it through the middle of the view, in and out of its colour. Drawn
     * a little way in front of the eye, scaled to look the same, so nothing in between hides it; it fades
     * as the light leaves the middle of the view, and is not there at all if a block is in the way.
     */
    private static void lensFlare(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                                  Vec3d point, Vec3d eye, float[] colour, float strength) {
        Vec3d to = point.subtract(eye);
        double distance = to.length();
        if (distance < 1.0D) return;
        Vec3d direction = to.multiply(1.0D / distance);
        double facing = direction.dotProduct(forward);
        if (facing < 0.5D) return;
        if (client.player != null && client.world.raycast(new RaycastContext(eye, point, RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, client.player)).getType() != HitResult.Type.MISS) {
            return;
        }
        float fade = (float) ((facing - 0.5D) / 0.5D) * strength;
        double near = 1.5D;
        Vec3d at = direction.multiply(near);
        Vector3f wide = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation).mul((float) near * 0.9F);
        Vector3f thin = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation).mul((float) near * 0.012F);
        ellipse(buffer, matrix, at, wide, thin, colour, 0.45F * fade);
        ellipse(buffer, matrix, at, new Vector3f(wide).mul(0.45F), new Vector3f(thin).mul(1.6F), WHITE, 0.35F * fade);
        // The ghosts, on the line from the light through the middle of the view and out the other side.
        Vec3d middle = forward.multiply(near);
        Vec3d across = middle.subtract(at);
        float[] reach = {0.45F, 0.8F, 1.3F, 1.65F, 2.1F};
        float[] size = {0.05F, 0.02F, 0.08F, 0.03F, 0.12F};
        for (int ghost = 0; ghost < reach.length; ghost++) {
            Vec3d where = at.add(across.multiply(reach[ghost]));
            glow(buffer, matrix, where, rotation, size[ghost] * (float) near, ghost % 2 == 0 ? colour : WHITE, 0.16F * fade);
        }
    }

    /** Lightning breaking from a lost clash into the loser: three thick jagged bolts, thrown anew every tick. */
    private static void strikes(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        for (Strike strike : STRIKES) {
            float age = (time - strike.start()) / STRIKE_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float[] colour = floats(strike.colour());
            int roll = SorceryClient.ticks;
            float strength = 2.5F * (1.0F - age);
            for (int bolt = 0; bolt < 3; bolt++) {
                Vec3d to = strike.to().add(scatter(strike.start() + bolt * 7, roll, 0.8D));
                lightning(buffer, matrix, strike.from(), to, eye, colour, strike.start() * 31 + bolt, roll, strength);
            }
            glow(buffer, matrix, strike.to().subtract(eye), rotation, 1.6F * (1.0F - age), WHITE, 0.8F * (1.0F - age));
        }
    }

    /** A pillar of light where someone a clash killed stood, rising, then thinning and fading. */
    private static void pillars(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        for (Pillar pillar : PILLARS) {
            float age = (time - pillar.start()) / PILLAR_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float left = (1.0F - age) * (1.0F - age);
            float[] colour = floats(pillar.colour());
            Vec3d base = pillar.at();
            Vec3d top = base.add(0.0D, 6.0D + 26.0D * Math.min(1.0F, age * 4.0F), 0.0D);
            float width = 1.6F * (1.0F - age * 0.7F);
            softTaper(buffer, matrix, base, top, eye, width, width * 0.4F, colour, 0.7F * left, 0.0F);
            softTaper(buffer, matrix, base, top, eye, width * 0.3F, width * 0.1F, WHITE, 0.9F * left, 0.0F);
            glow(buffer, matrix, base.add(0.0D, 0.6D, 0.0D).subtract(eye), rotation, 3.0F * (1.0F - age * 0.5F), colour, 0.6F * left);
        }
    }

    /** A thick jagged bolt of lightning from {@code a} to {@code b}, in eight runs, thrown anew every roll. */
    static void lightning(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye, float[] colour,
                                  int seed, int roll, float strength) {
        Vec3d along = b.subtract(a);
        double length = along.length();
        if (length < 0.05D) return;
        Vec3d dir = along.multiply(1.0D / length);
        Vec3d side = dir.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = dir.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(dir).normalize();
        float jag = (float) Math.min(0.6D, length * 0.07D);
        Vec3d previous = a;
        for (int i = 1; i <= 8; i++) {
            Vec3d point = a.add(along.multiply(i / 8.0D));
            if (i < 8) point = point.add(side.multiply(kink(seed, roll, i, 0) * jag)).add(up.multiply(kink(seed, roll, i, 1) * jag));
            strip(buffer, matrix, previous, point, eye, 0.05F * strength, WHITE, 0.9F);
            softTaper(buffer, matrix, previous, point, eye, 0.3F * strength, 0.3F * strength, colour, 0.5F, 0.5F);
            previous = point;
        }
    }

    /** A beam going out: what is left of it breaks into pieces that sag, drift apart and fade. */
    private static void fades(VertexConsumer buffer, Matrix4f matrix, Vec3d eye, float time) {
        for (Fade fade : FADES) {
            float age = (time - fade.start()) / BEAM_FADE_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float alpha = (1.0F - age) * (float) Math.sqrt(1.0F - age);
            float sag = age * age * 0.35F;
            Vec3d[] path = fade.path();
            int n = path.length - 1;
            for (int i = 0; i < n; i++) {
                // Gaps open along it, more as it goes.
                if (noise(fade.seed(), i / 2) < age * 1.3F - 0.1F) continue;
                Vec3d drift = fade.side().multiply((noise(fade.seed() + 1, i / 2) - 0.5F) * age * 0.4F)
                        .add(fade.up().multiply((noise(fade.seed() + 2, i / 2) - 0.5F) * age * 0.4F - sag));
                Vec3d a = path[i].add(drift);
                Vec3d b = path[i + 1].add(drift);
                strip(buffer, matrix, a, b, eye, 0.05F * (1.0F - age) + 0.01F, mix(fade.colour(), 0.6F), 0.9F * alpha);
                softTaper(buffer, matrix, a, b, eye, 0.28F, 0.28F, fade.colour(), 0.25F * alpha, 0.25F * alpha);
            }
        }
    }

    /** A kink's offset, -1 to 1, along one of the two axes across the beam; thrown anew each roll. */
    private static float kink(int seed, int roll, int k, int axis) {
        return (noise(seed + roll * 131 + axis * 977, k) - 0.5F) * 2.0F;
    }

    /**
     * The branches near the beam's tip. On someone, each holds on to a spot on their body; on a block,
     * to the surfaces round where it touches; in the air they are short forks. Each lets go and grabs
     * somewhere else every few ticks, so the tip seems to crawl on them.
     */
    private static void legs(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                             LivingEntity player, Seen seen, Vec3d[] path, Vec3d hand, Vec3d eye, float[] colour,
                             int seed, float time, float tickDelta) {
        Vec3d tip = path[path.length - 1];
        Entity target = seen.clash < 0 && seen.target >= 0 ? client.world.getEntityById(seen.target) : null;
        int count = target != null || seen.anchor != null ? SorceryClient.LEGS : 2;
        int roll = (int) (time / 2.0F);
        float[] spark = mix(colour, 0.5F);
        for (int leg = 0; leg < count; leg++) {
            boolean stale = target == null ? seen.legOn[leg] >= 0 : seen.legOn[leg] != target.getId();
            Vec3d foot = footOf(client.world, seen, leg, tickDelta);
            if (foot == null || stale || SorceryClient.ticks >= seen.legUntil[leg] || foot.squaredDistanceTo(tip) > 6.25D) {
                grab(client, player, seen, leg, target, tip, hand);
                foot = footOf(client.world, seen, leg, tickDelta);
                if (foot == null) continue;
            }
            if (electric(player.getId())) {
                fork(buffer, matrix, along(path, seen.legAlong[leg]), foot, eye, colour, seed * 31 + leg, roll, 1.0F);
            } else {
                wisp(buffer, matrix, along(path, seen.legAlong[leg]), foot, eye, colour, seed * 31 + leg, time, 1.0F);
            }
            glow(buffer, matrix, foot.subtract(eye), rotation, 0.08F, spark, 0.8F);
        }
    }

    /** Where a branch takes hold next. */
    private static void grab(MinecraftClient client, LivingEntity player, Seen seen, int leg, @Nullable Entity target,
                             Vec3d tip, Vec3d hand) {
        seen.legAlong[leg] = 0.62F + 0.33F * RANDOM.nextFloat();
        // A crackling branch lets go every few ticks; a calm one holds on a while.
        seen.legUntil[leg] = SorceryClient.ticks + (electric(player.getId()) ? 3 + RANDOM.nextInt(5) : 12 + RANDOM.nextInt(12));
        if (target != null) {
            // A spot on their body, kept from their feet so it moves with them.
            seen.legOn[leg] = target.getId();
            seen.legFoot[leg] = new Vec3d((RANDOM.nextDouble() - 0.5D) * target.getWidth() * 0.9D,
                    target.getHeight() * (0.05D + RANDOM.nextDouble() * 0.9D),
                    (RANDOM.nextDouble() - 0.5D) * target.getWidth() * 0.9D);
            return;
        }
        seen.legOn[leg] = -1;
        Vec3d direction = new Vec3d(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
        direction = direction.lengthSquared() < 1.0E-4D ? UP : direction.normalize();
        if (seen.anchor == null) {
            seen.legFoot[leg] = tip.add(direction.multiply(0.35D + RANDOM.nextDouble() * 0.5D));
            return;
        }
        // From just off the surface, back towards the caster, out in some direction to whatever it meets.
        Vec3d back = hand.subtract(tip);
        Vec3d from = back.lengthSquared() > 1.0E-4D ? tip.add(back.normalize().multiply(0.3D)) : tip;
        HitResult hit = client.world.raycast(new RaycastContext(from, from.add(direction.multiply(1.6D)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        seen.legFoot[leg] = hit.getType() == HitResult.Type.MISS ? from.add(direction.multiply(0.6D)) : hit.getPos();
    }

    /** Where a branch holds on now: a point in the world, or a spot on someone; null if they are gone. */
    @Nullable
    private static Vec3d footOf(ClientWorld world, Seen seen, int leg, float tickDelta) {
        Vec3d foot = seen.legFoot[leg];
        if (foot == null || seen.legOn[leg] < 0) return foot;
        Entity on = world.getEntityById(seen.legOn[leg]);
        return on == null ? null : on.getLerpedPos(tickDelta).add(foot);
    }

    /** A small branch of lightning from {@code a} to {@code b}, jagged, thrown anew every roll. */
    static void fork(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye, float[] colour,
                             int seed, int roll, float strength) {
        Vec3d along = b.subtract(a);
        double length = along.length();
        if (length < 0.05D) return;
        Vec3d dir = along.multiply(1.0D / length);
        Vec3d side = dir.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = dir.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(dir).normalize();
        float jag = (float) length * 0.12F;
        Vec3d previous = a;
        VertexConsumer glow = pick(buffer, colour);
        for (int i = 1; i <= 4; i++) {
            Vec3d point = a.add(along.multiply(i / 4.0D));
            if (i < 4) point = point.add(side.multiply(kink(seed, roll, i, 0) * jag)).add(up.multiply(kink(seed, roll, i, 1) * jag));
            strip(buffer, matrix, previous, point, eye, 0.02F * strength, WHITE, 0.7F * strength);
            softTaper(glow, matrix, previous, point, eye, 0.08F * strength, 0.08F * strength, colour, 0.4F * strength, 0.4F * strength);
            previous = point;
        }
    }

    /**
     * A wisp of light from {@code a} to {@code b}: a soft streak bowed gently out of line and swaying slowly, with a thin
     * bright heart; what a {@link #fork} is, calm ({@link #electric}).
     */
    static void wisp(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye, float[] colour,
                     int seed, float time, float strength) {
        Vec3d along = b.subtract(a);
        double length = along.length();
        if (length < 0.05D) return;
        Vec3d dir = along.multiply(1.0D / length);
        Vec3d side = dir.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = dir.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(dir).normalize();
        float angle = Math.floorMod(seed, 628) * 0.01F + time * 0.08F;
        Vec3d bow = side.multiply(MathHelper.cos(angle)).add(up.multiply(MathHelper.sin(angle))).multiply(length * 0.08D);
        VertexConsumer glow = pick(buffer, colour);
        Vec3d previous = a;
        for (int i = 1; i <= 6; i++) {
            float t = i / 6.0F;
            Vec3d point = a.add(along.multiply(t)).add(bow.multiply(MathHelper.sin(MathHelper.PI * t)));
            strip(buffer, matrix, previous, point, eye, 0.012F * strength, WHITE, 0.45F * strength);
            softTaper(glow, matrix, previous, point, eye, 0.07F * strength, 0.07F * strength, colour, 0.3F * strength, 0.3F * strength);
            previous = point;
        }
    }

    /** How bright a pulse is at {@code s} blocks down the beam: narrow bands running from the hand. */
    private static float pulse(float s, float time) {
        float x = (s - time * PULSE_SPEED) / PULSE_LENGTH;
        float band = Math.max(0.0F, MathHelper.cos((x - MathHelper.floor(x)) * MathHelper.TAU));
        band *= band;
        band *= band;
        return band * band;
    }

    /** A square tube along {@code at}, all four sides wound outward and both ends closed. */
    private static void tube(VertexConsumer buffer, Matrix4f matrix, Vec3d[] at, Vec3d side, Vec3d up, float half,
                             float[][] colours, float[] alphas) {
        int n = at.length - 1;
        for (int face = 0; face < 4; face++) {
            Vec3d out = face == 0 ? side : face == 1 ? side.negate() : face == 2 ? up : up.negate();
            Vec3d across = (face < 2 ? up : side).multiply(half);
            Vec3d lift = out.multiply(half);
            for (int i = 0; i < n; i++) {
                Vec3d a = at[i].add(lift);
                Vec3d b = at[i + 1].add(lift);
                facing(buffer, matrix, a.subtract(across), a.add(across), b.add(across), b.subtract(across), out,
                        colours[i], alphas[i], colours[i + 1], alphas[i + 1]);
            }
        }
        Vec3d s = side.multiply(half);
        Vec3d u = up.multiply(half);
        facing(buffer, matrix, at[0].subtract(s).subtract(u), at[0].add(s).subtract(u), at[0].add(s).add(u),
                at[0].subtract(s).add(u), at[0].subtract(at[1]), colours[0], alphas[0], colours[0], alphas[0]);
        facing(buffer, matrix, at[n].subtract(s).subtract(u), at[n].add(s).subtract(u), at[n].add(s).add(u),
                at[n].subtract(s).add(u), at[n].subtract(at[n - 1]), colours[n], alphas[n], colours[n], alphas[n]);
    }

    /**
     * The pixels of the beam's second layer, each flashing softly in its own time while a current
     * carries the whole pattern from the hand to the tip.
     */
    private static void layerPixels(VertexConsumer buffer, Matrix4f matrix, Vec3d[] at, float length, Vec3d side,
                                    Vec3d up, float half, float[] colour, float time, int seed) {
        float carried = time * CURRENT_SPEED;
        int first = MathHelper.ceil(-carried / PX);
        int last = MathHelper.floor((length - PX - carried) / PX);
        int across = Math.max(1, Math.round(2.0F * half / PX));
        for (int row = first; row <= last; row++) {
            float s = row * PX + carried;
            Vec3d here = along(at, s / length);
            Vec3d step = along(at, (s + PX) / length).subtract(here);
            for (int face = 0; face < 4; face++) {
                Vec3d out = face == 0 ? side : face == 1 ? side.negate() : face == 2 ? up : up.negate();
                Vec3d width = face < 2 ? up : side;
                Vec3d lift = out.multiply(half + 0.004F);
                for (int column = 0; column < across; column++) {
                    float lit = sparkle(seed * 7919 + row * 37 + face * 8 + column, time, 1.0F / 20.0F, 0.16F);
                    if (lit < 0.03F) continue;
                    Vec3d corner = here.add(lift).add(width.multiply(-half + column * PX));
                    Vec3d next = corner.add(width.multiply(PX));
                    float[] tint = mix(accent, 0.4F * lit);
                    facing(pick(buffer, tint), matrix, corner, next, next.add(step), corner.add(step), out, tint, 0.8F * lit, tint, 0.8F * lit);
                }
            }
        }
    }

    /** A point {@code u} of the way along a path of evenly spread points, 0 to 1. */
    private static Vec3d along(Vec3d[] path, float u) {
        float at = MathHelper.clamp(u, 0.0F, 1.0F) * (path.length - 1);
        int i = Math.min(path.length - 2, MathHelper.floor(at));
        return path[i].lerp(path[i + 1], at - i);
    }

    /**
     * The thread of light winding round the beam: crackling ({@code electric}), thrown into a new shape every two ticks;
     * calm, a slow helix turning round it.
     */
    private static void thread(VertexConsumer buffer, Matrix4f matrix, Vec3d[] path, Vec3d side, Vec3d up, Vec3d eye,
                               float[] colour, int seed, float time, boolean electric) {
        int roll = (int) (time / 2.0F);
        int n = path.length - 1;
        Vec3d previous = path[0];
        for (int i = 2; ; i += 2) {
            int k = Math.min(i, n);
            Vec3d point = path[k];
            if (k < n) {
                float angle = electric ? noise(seed + roll * 131, k) * MathHelper.TAU : k * 0.7F - time * 0.25F + seed;
                float spread = electric ? 0.06F + 0.08F * noise(seed + roll * 17, k + 999) : 0.09F;
                point = point.add(side.multiply(MathHelper.cos(angle) * spread)).add(up.multiply(MathHelper.sin(angle) * spread));
            }
            strip(buffer, matrix, previous, point, eye, 0.03F, WHITE, 0.55F);
            softTaper(buffer, matrix, previous, point, eye, 0.1F, 0.1F, colour, 0.35F, 0.35F);
            previous = point;
            if (k == n) break;
        }
    }

    // -------------------------------------------------------------------------
    // Cubes: the bolt, the bolt in the hand, the beam's ends
    // -------------------------------------------------------------------------

    /**
     * A spinning cube with a translucent second layer round it, pixels flashing on that layer, at
     * {@code at} from the camera. {@code core} and {@code layer} are half their sizes.
     */
    private static void orb(VertexConsumer buffer, Matrix4f matrix, Vec3d at, float core, float layer, float[] colour,
                            float time, int seed, float bright) {
        float phase = Math.floorMod(seed, 100);
        Matrix4f local = new Matrix4f(matrix).translate((float) at.x, (float) at.y, (float) at.z)
                .rotate(new Quaternionf().rotateY(time * 0.23F + phase).rotateX(time * 0.37F + phase * 0.5F));
        cube(buffer, local, core, mix(colour, 0.75F), 0.95F * bright);
        cube(buffer, local, layer, colour, 0.25F * bright);
        cubePixels(buffer, local, layer, colour, time, seed);
    }

    private static void cube(VertexConsumer buffer, Matrix4f matrix, float half, float[] colour, float alpha) {
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                axisQuad(buffer, matrix, 0.0F, 0.0F, 0.0F, axis, sign * half, sign, -half, -half, half, half, colour, alpha);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Voxels (telekinesis's, 2026-10-23: "more minecrafty, and pixely, like we have been having")
    // -------------------------------------------------------------------------

    /** A small cube of light, square to the world, at {@code at} from the camera; {@code half} its half size. */
    static void voxel(VertexConsumer buffer, Matrix4f matrix, Vec3d at, float half, float[] colour, float alpha) {
        Matrix4f local = new Matrix4f(matrix).translate((float) at.x, (float) at.y, (float) at.z);
        cube(pick(buffer, colour), local, half, colour, alpha);
    }

    /** As {@link #voxel}, turning as the bolt's cube does, each its own way. */
    static void spinningVoxel(VertexConsumer buffer, Matrix4f matrix, Vec3d at, float half, float[] colour, float alpha, float time,
                              int seed) {
        float phase = Math.floorMod(seed, 100);
        Matrix4f local = new Matrix4f(matrix).translate((float) at.x, (float) at.y, (float) at.z)
                .rotate(new Quaternionf().rotateY(time * 0.23F + phase).rotateX(time * 0.37F + phase * 0.5F));
        cube(pick(buffer, colour), local, half, colour, alpha);
    }

    /**
     * {@code Combo.FINISHER}: a combo made of combos gone off (2026-10-23), anyone's: a flash, rings thrown out flat
     * and upright, a strike of light down onto it, a sigil (if their add-on gives sigils), and a great spray of pixels
     * in both colours.
     */
    static void finisher(int id, byte which, Vec3d at, int colour, int colour2) {
        int ticks = SorceryClient.ticks;
        flash(at, colour, 7, 2.4F);
        shock(at, UP, colour, ticks, 2.8F);
        shock(at, UP, colour2, ticks + 2, 1.9F);
        shock(at, forward.lengthSquared() > 1.0E-6D ? forward : new Vec3d(1.0D, 0.0D, 0.0D), colour2, ticks + 1, 2.2F);
        strike(at.add(0.0D, 3.5D, 0.0D), at, colour2, ticks - 2);
        if (style(id).sigils()) sigil(at, UP, colour, colour2, 1.8F);
        float[] main = floats(colour);
        float[] second = floats(colour2);
        for (int i = 0; i < 70; i++) {
            Vec3d out = randomDirection();
            bit(at.add(out.multiply(0.3D)), out.multiply(0.25D + RANDOM.nextDouble() * 0.45D).add(0.0D, 0.1D, 0.0D),
                    i % 3 == 0 ? WHITE : i % 2 == 0 ? second : main, 0.02F, 10 + RANDOM.nextInt(14), i % 5 == 0 ? 2.0F : 1.0F, 1.0F,
                    0.92F, -1);
        }
    }

    /** A cube's faces cut into pixels, a few at a time flashing softly. */
    private static void cubePixels(VertexConsumer buffer, Matrix4f matrix, float half, float[] colour, float time, int seed) {
        int cells = Math.max(2, Math.round(2.0F * half / PX));
        float cell = 2.0F * half / cells;
        float out = half + 0.004F;
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                for (int a = 0; a < cells; a++) {
                    for (int b = 0; b < cells; b++) {
                        float lit = sparkle(seed * 7919 + ((axis * 2 + (sign + 1) / 2) * 32 + a) * 32 + b, time, 1.0F / 24.0F, 0.2F);
                        if (lit < 0.03F) continue;
                        float u = -half + a * cell;
                        float v = -half + b * cell;
                        float[] tint = mix(accent, 0.4F * lit);
                        axisQuad(pick(buffer, tint), matrix, 0.0F, 0.0F, 0.0F, axis, sign * out, sign, u, v, u + cell, v + cell,
                                tint, 0.8F * lit);
                    }
                }
            }
        }
    }

    /** Lines of light thrown out of a charging hand, more and longer as it fills, re-thrown every two ticks. */
    private static void spikes(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Vec3d eye, Seen seen, float charge,
                               float[] colour, float time, float scale) {
        int count = 2 + Math.round(charge * 5.0F);
        int roll = (int) (time / 2.0F);
        Vec3d centre = at.add(eye);
        for (int i = 0; i < count; i++) {
            float yaw = noise(roll * 31 + seen.chargeStart, i) * MathHelper.TAU;
            float pitch = (noise(roll * 47 + seen.chargeStart, i + 7) - 0.5F) * MathHelper.PI;
            Vec3d direction = new Vec3d(MathHelper.cos(yaw) * MathHelper.cos(pitch), MathHelper.sin(pitch),
                    MathHelper.sin(yaw) * MathHelper.cos(pitch));
            float reach = (0.08F + 0.2F * charge) * (0.5F + noise(roll, i + 13)) * scale;
            strip(buffer, matrix, centre, centre.add(direction.multiply(reach)), eye, 0.02F * scale, colour, 0.8F);
        }
    }

    /** The bolts in flight: each a spinning cube with its second layer inside a small soft glow. */
    private static void bolts(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                              Vec3d eye, float tickDelta) {
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof EnergyBoltEntity bolt)) continue;
            float[] colour = floats(bolt.colour());
            accent = floats(bolt.colour2());
            float time = bolt.age + tickDelta;
            Vec3d at = bolt.getLerpedPos(tickDelta).subtract(eye);
            if (bolt.kind() == EnergyBoltEntity.KIND_STUN) {
                stunBlast(buffer, matrix, rotation, eye, bolt, at, colour, time);
                continue;
            }
            // Smaller the further it has gone, until there is nothing left of it.
            float left = 1.0F - MathHelper.clamp(time / bolt.lifeTicks(), 0.0F, 1.0F);
            float size = (float) Math.pow(left, 0.6D);
            if (size < 0.03F) continue;
            float charge = bolt.charge();
            float flicker = 0.9F + 0.1F * MathHelper.sin(time * 2.3F);
            glow(buffer, matrix, at, rotation, (0.22F + 0.26F * charge) * flicker * size, colour, 0.35F);
            glow(buffer, matrix, at, rotation, (0.09F + 0.1F * charge) * flicker * size, mix(colour, 0.5F), 0.6F);
            float core = (1.0F + 1.0F * charge) * PX * size;
            orb(buffer, matrix, at, core, core + (1.0F + 0.5F * charge) * PX * size, colour,
                    time * (1.6F + bolt.momentum()), bolt.getId(), flicker);
        }
    }

    /**
     * The stun blast: not another ball but a blade of light, a broken ring of pixels in the accent spinning
     * edge on to its flight with a smaller one inside turning the other way, lightning thrown across it
     * every tick, a small glow at its heart.
     */
    private static void stunBlast(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye,
                                  EnergyBoltEntity bolt, Vec3d at, float[] colour, float time) {
        Vec3d velocity = bolt.getVelocity();
        Vec3d normal = velocity.lengthSquared() > 1.0E-6D ? velocity.normalize() : UP;
        glow(buffer, matrix, at, rotation, 0.24F, colour, 0.35F);
        glow(buffer, matrix, at, rotation, 0.08F, mix(accent, 0.5F), 0.8F);
        brokenRing(buffer, matrix, at, normal, 0.2F, accent, 0.95F, time * 0.7F, 3);
        brokenRing(buffer, matrix, at, normal, 0.11F, mix(colour, 0.4F), 0.8F, -time * 1.1F, 2);
        Vec3d side = normal.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = normal.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(normal).normalize();
        // Lightning across it, crackling.
        if (!electric(bolt.getOwner() != null ? bolt.getOwner().getId() : -1)) return;
        int roll = (int) time + bolt.getId() * 7;
        Vec3d middle = at.add(eye);
        for (int i = 0; i < 2; i++) {
            float angle = noise(bolt.getId() + i, roll) * MathHelper.TAU;
            Vec3d across = side.multiply(MathHelper.cos(angle)).add(up.multiply(MathHelper.sin(angle))).multiply(0.2D);
            fork(buffer, matrix, middle.subtract(across), middle.add(across), eye, i == 0 ? accent : colour, bolt.getId() * 13 + i, roll, 0.6F);
        }
    }

    /**
     * A ring of pixels facing {@code normal}, broken into {@code arcs} arcs with gaps between, turned
     * {@code angle} round: spun, it reads as a blade.
     */
    private static void brokenRing(VertexConsumer buffer, Matrix4f matrix, Vec3d centre, Vec3d normal, float radius,
                                   float[] colour, float alpha, float angle, int arcs) {
        Vec3d side = normal.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = normal.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(normal).normalize();
        Vector3f halfSide = new Vector3f((float) side.x, (float) side.y, (float) side.z).mul(PX * 0.5F);
        Vector3f halfUp = new Vector3f((float) up.x, (float) up.y, (float) up.z).mul(PX * 0.5F);
        VertexConsumer into = pick(buffer, colour);
        float pixels = radius / PX;
        int extent = MathHelper.ceil(pixels) + 1;
        for (int a = -extent; a < extent; a++) {
            for (int b = -extent; b < extent; b++) {
                float x = a + 0.5F;
                float y = b + 0.5F;
                if (Math.abs(MathHelper.sqrt(x * x + y * y) - pixels) >= 0.75F) continue;
                float around = (float) (MathHelper.atan2(y, x) + angle) * arcs / MathHelper.TAU;
                if (around - MathHelper.floor(around) > 0.62F) continue;
                Vec3d at = centre.add(side.multiply(x * PX)).add(up.multiply(y * PX));
                square(into, matrix, (float) at.x, (float) at.y, (float) at.z, halfSide, halfUp, colour, alpha);
            }
        }
    }

    /**
     * The paralysed and the held. Paralysed: lightning crawling over them in the stun's accent, thrown anew
     * every tick, and a broken ring turning round their middle. Held: three rings of the parrier's colour,
     * closing in as the hold takes, broken into links that turn, round their legs, waist and chest.
     */
    private static void marks(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation,
                              Vec3d eye, float time, float tickDelta) {
        boolean firstPerson = client.player != null && firstPerson(client, client.player);
        int roll = SorceryClient.ticks;
        for (Map.Entry<Integer, Mark> entry : STUNNED.entrySet()) {
            if (!(client.world.getEntityById(entry.getKey()) instanceof LivingEntity living)) continue;
            if (living == client.player && firstPerson) continue;
            Mark mark = entry.getValue();
            float[] colour = floats(mark.colour());
            float[] colour2 = floats(mark.colour2());
            Vec3d base = living.getLerpedPos(tickDelta);
            double width = Math.max(0.4D, living.getWidth());
            double height = Math.max(0.5D, living.getHeight());
            float left = 1.0F - MathHelper.clamp((time - mark.start()) / Math.max(1, mark.until() - mark.start()), 0.0F, 1.0F);
            if (mark.electric()) {
                for (int arc = 0; arc < 3; arc++) {
                    Vec3d a = base.add((noise(entry.getKey() + arc, roll) - 0.5F) * width, noise(entry.getKey() + arc, roll + 1) * height,
                            (noise(entry.getKey() + arc, roll + 2) - 0.5F) * width);
                    Vec3d b = a.add(scatter(entry.getKey() * 7 + arc, roll, 0.9D));
                    fork(buffer, matrix, a, b, eye, arc % 2 == 0 ? colour2 : colour, entry.getKey() * 31 + arc, roll, 0.6F * (0.4F + 0.6F * left));
                }
            } else {
                // Held still: motes of light hanging round them, as still as they are, each glinting in its own time.
                for (int mote = 0; mote < 7; mote++) {
                    int key = entry.getKey() * 13 + mote;
                    Vec3d at = base.add((noise(key, 1) - 0.5F) * width * 1.4D, (0.1D + 0.85D * noise(key, 2)) * height,
                            (noise(key, 3) - 0.5F) * width * 1.4D);
                    float glint = 0.5F + 0.5F * MathHelper.sin(time * 0.3F + mote * 1.9F);
                    glow(buffer, matrix, at.subtract(eye), rotation, 0.045F + 0.04F * glint, mote % 2 == 0 ? colour2 : colour,
                            (0.3F + 0.5F * glint) * (0.4F + 0.6F * left));
                }
            }
            Vec3d middle = base.add(0.0D, height * 0.55D, 0.0D).subtract(eye);
            brokenRing(buffer, matrix, middle, UP, (float) width * 0.8F + 0.15F, colour2, 0.8F * left + 0.2F, time * 0.5F, 3);
            glow(buffer, matrix, middle, rotation, (float) height * 0.6F, colour2, 0.18F * left);
        }
        for (Map.Entry<Integer, Mark> entry : HELD.entrySet()) {
            if (!(client.world.getEntityById(entry.getKey()) instanceof LivingEntity living)) continue;
            if (living == client.player && firstPerson) continue;
            Mark mark = entry.getValue();
            float[] colour = floats(mark.colour());
            float since = time - mark.start();
            float close = 1.0F + 0.8F * Math.max(0.0F, 1.0F - since / 4.0F);
            float pulse = 0.75F + 0.25F * MathHelper.sin(time * 0.8F);
            Vec3d base = living.getLerpedPos(tickDelta);
            double width = Math.max(0.4D, living.getWidth());
            double height = Math.max(0.5D, living.getHeight());
            float radius = ((float) width * 0.75F + 0.15F) * close;
            for (int ring = 0; ring < 3; ring++) {
                Vec3d at = base.add(0.0D, height * (0.22D + ring * 0.3D), 0.0D).subtract(eye);
                brokenRing(buffer, matrix, at, UP, radius, ring == 1 ? mix(colour, 0.4F) : colour, 0.85F * pulse,
                        time * (ring % 2 == 0 ? 0.15F : -0.15F), 6);
            }
        }
    }

    /**
     * Bodies a stun blast killed: their shape in pixels of the accent, frost creeping up them from the feet,
     * each pixel glinting in its own time, lightning crawling over them, brightening as they are about to
     * shatter.
     */
    private static void statues(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        int roll = SorceryClient.ticks;
        for (Statue statue : STATUES) {
            float age = (time - statue.start()) / STATUE_TICKS;
            if (age < 0.0F || age > 1.0F) continue;
            float[] ice = mix(floats(statue.colour2()), 0.5F);
            float[] main = floats(statue.colour());
            float frost = Math.min(1.0F, age * 3.0F) * statue.height();
            float bright = age > 0.75F ? 1.0F + (age - 0.75F) * 4.0F : 1.0F;
            float half = statue.width() * 0.5F;
            float height = statue.height();
            float ox = (float) (statue.base().x - eye.x);
            float oy = (float) (statue.base().y - eye.y);
            float oz = (float) (statue.base().z - eye.z);
            float cell = 0.125F;
            float gap = 0.006F;
            for (int axis = 0; axis < 3; axis++) {
                for (int sign = -1; sign <= 1; sign += 2) {
                    float at = axis == 1 ? (sign > 0 ? height : 0.0F) : sign * half;
                    // The two ways across this face: for x faces y then z, for y faces z then x, for z faces x then y.
                    float u0 = axis == 0 ? 0.0F : -half;
                    float u1 = axis == 0 ? height : half;
                    float v0 = axis == 2 ? 0.0F : -half;
                    float v1 = axis == 2 ? height : half;
                    int cu = Math.max(1, Math.round((u1 - u0) / cell));
                    int cv = Math.max(1, Math.round((v1 - v0) / cell));
                    for (int a = 0; a < cu; a++) {
                        for (int b = 0; b < cv; b++) {
                            float u = u0 + (u1 - u0) * a / cu;
                            float v = v0 + (v1 - v0) * b / cv;
                            float y = axis == 0 ? u : axis == 1 ? at : v;
                            if (y > frost) continue;
                            int id = statue.seed() * 7919 + ((axis * 2 + (sign + 1) / 2) * 64 + a) * 64 + b;
                            float glint = sparkle(id, time, 1.0F / 5.0F, 0.25F);
                            float alpha = (0.28F + 0.5F * glint) * bright * (0.8F + 0.2F * noise(id, roll));
                            float[] tint = glint > 0.3F ? mix(ice, glint * 0.5F) : (noise(id, 3) < 0.15F ? main : ice);
                            axisQuad(pick(buffer, tint), matrix, ox, oy, oz, axis, at, sign, u + gap, v + gap,
                                    u + (u1 - u0) / cu - gap, v + (v1 - v0) / cv - gap, tint, Math.min(1.0F, alpha));
                        }
                    }
                }
            }
            Vec3d base = statue.base();
            for (int arc = 0; statue.electric() && arc < 3 + Math.round(age * 5.0F); arc++) {
                Vec3d a = base.add((noise(statue.seed() + arc, roll) - 0.5F) * statue.width(), noise(statue.seed() + arc, roll + 1) * height,
                        (noise(statue.seed() + arc, roll + 2) - 0.5F) * statue.width());
                Vec3d b = a.add(scatter(statue.seed() * 7 + arc, roll, 0.9D));
                fork(buffer, matrix, a, b, eye, arc % 2 == 0 ? floats(statue.colour2()) : main, statue.seed() * 31 + arc, roll, 0.8F);
            }
            glow(buffer, matrix, base.add(0.0D, height * 0.5D, 0.0D).subtract(eye), rotation, height * (0.6F + 0.5F * age), ice,
                    0.2F + 0.3F * age);
        }
    }

    /** Waves of light rolling out from something going off: a ring of pixels, slowing as it spreads, fading. */
    private static void waves(VertexConsumer buffer, Matrix4f matrix, Quaternionf rotation, Vec3d eye, float time) {
        for (Wave wave : WAVES) {
            float age = (time - wave.start()) / wave.length();
            if (age < 0.0F || age > 1.0F) continue;
            float radius = wave.reach() * (1.0F - (1.0F - age) * (1.0F - age));
            float alpha = (float) Math.pow(1.0F - age, 1.5D);
            float[] colour = floats(wave.colour());
            Vec3d normal = wave.normal();
            Vec3d side = normal.crossProduct(UP);
            if (side.lengthSquared() < 1.0E-4D) side = normal.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
            side = side.normalize();
            Vec3d up = side.crossProduct(normal).normalize();
            float pixel = Math.max(2.0F * PX, radius / 60.0F);
            int count = Math.min(720, MathHelper.ceil(MathHelper.TAU * radius / pixel));
            Vec3d centre = wave.at().subtract(eye);
            for (int i = 0; i < count; i++) {
                double angle = i * MathHelper.TAU / count;
                Vec3d at = centre.add(side.multiply(Math.cos(angle) * radius)).add(up.multiply(Math.sin(angle) * radius));
                float lit = 0.6F + 0.4F * noise(wave.start() * 31 + i, SorceryClient.ticks / 2);
                billboard(buffer, matrix, at, rotation, pixel * 0.5F, i % 3 == 0 ? mix(colour, 0.5F) : colour, alpha * lit);
                if (i % 6 == 0) glow(buffer, matrix, at, rotation, pixel * 3.0F, colour, 0.3F * alpha);
            }
        }
    }

    // -------------------------------------------------------------------------
    // The bubble
    // -------------------------------------------------------------------------

    /**
     * The bubble: a ball of two-pixel cubes, each face shaded as Minecraft shades a block's, faint where
     * you look straight through it and bright at its rim. Pixels flash on it, a slow band of light
     * climbs it, and hits ripple out over it from where they struck. It forms, and goes when let go of,
     * as its caster's style forms things ({@code formation}): a sweep from its front to its back, or
     * pixel by pixel at random (a style's {@code PIXELS}; nobody's for now), each pixel fading and
     * drifting in or out with a flash. What it has taken shows: holes first, then cracks flickering, more
     * of both the closer it is to breaking, and near the end the whole of it unsteady. From inside, in
     * your own view, all of it fainter.
     */
    private static void bubble(VertexConsumer buffer, Matrix4f matrix, LivingEntity player, Vec3d centre, Vec3d eye,
                               Seen seen, float[] colour, float time, float tickDelta, PowerStyle.Formation formation) {
        Shell shell = shell(seen.bubbleRadius);
        boolean raised = (seen.flags & Sorcery.BUBBLE) != 0;
        float formed = (time - seen.bubbleStart) / BUBBLE_FORM_TICKS;
        float unformed = raised ? -1.0F : (time - seen.bubbleEnd) / BUBBLE_FADE_TICKS;
        Vec3d front = player.getRotationVec(tickDelta);
        float frontX = (float) front.x;
        float frontY = (float) front.y;
        float frontZ = (float) front.z;
        float ex = (float) (eye.x - centre.x);
        float ey = (float) (eye.y - centre.y);
        float ez = (float) (eye.z - centre.z);
        boolean inside = ex * ex + ey * ey + ez * ez < seen.bubbleRadius * seen.bubbleRadius;
        float flash = SorceryClient.ticks < seen.shieldFlashUntil ? 0.2F : 0.0F;
        // Where it meets the ground, a ring of light (2026-10-21). Below the ground it goes on as before,
        // hidden by the ground as anything in it is: leaving that out had been asked for and then taken back,
        // the ring kept.
        float ground = Float.NEGATIVE_INFINITY;
        HitResult under = player.getWorld().raycast(new RaycastContext(centre, centre.add(0.0D, -seen.bubbleRadius - 0.3D, 0.0D),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        if (under.getType() != HitResult.Type.MISS) ground = (float) (under.getPos().y - centre.y);
        // Past whole: brighter, the accent glinting more, throbbing; being poured into: shimmering.
        float over = MathHelper.clamp(seen.integrity - 1.0F, 0.0F, 1.0F);
        boolean mended = (seen.flags & Sorcery.MENDING) != 0;
        float charged = over * (0.75F + 0.25F * MathHelper.sin(time * 0.9F)) + (mended ? 0.12F : 0.0F);
        float damage = 1.0F - MathHelper.clamp(seen.integrity, 0.0F, 1.0F);
        float steady = seen.integrity < 0.35F ? 0.7F + 0.3F * MathHelper.sin(time * 2.3F) : 1.0F;
        float half = shell.voxel * 0.5F;
        // Changing size: the whole of it shimmers while only hostile mobs are held back.
        boolean resizing = (seen.flags & Sorcery.RESIZING) != 0;

        int ripples = 0;
        float[] rx = new float[4];
        float[] ry = new float[4];
        float[] rz = new float[4];
        float[] since = new float[4];
        for (int r = 0; r < 4; r++) {
            Vec3d from = seen.rippleFrom[r];
            float age = time - seen.rippleAt[r];
            if (from == null || age < 0.0F || age > RIPPLE_TICKS) continue;
            rx[ripples] = (float) from.x;
            ry[ripples] = (float) from.y;
            rz[ripples] = (float) from.z;
            since[ripples++] = age;
        }

        for (int f = 0; f < shell.count; f++) {
            float nx = shell.nx[f];
            float ny = shell.ny[f];
            float nz = shell.nz[f];
            // When this pixel comes and goes, as the style forms things: by how far it faces the caster's way, or at
            // its own random turn.
            float order = formation.order(nx * frontX + ny * frontY + nz * frontZ, shell.order[f]);
            float in = MathHelper.clamp((formed * 1.25F - order) / 0.25F, 0.0F, 1.0F);
            if (in <= 0.0F) continue;
            float out = unformed < 0.0F ? 1.0F : MathHelper.clamp((order + 0.25F - unformed * 1.25F) / 0.25F, 0.0F, 1.0F);
            if (out <= 0.0F) continue;
            float shown = in * out;

            float crack = noise(shell.id[f], 0xDA3A);
            if (crack < damage * 0.55F) continue;
            boolean cracked = crack < damage;

            // Coming or going, it drifts in from, or out to, a little way off the ball.
            float drift = (1.0F - shown) * 0.25F;
            float fx = shell.x[f] + nx * drift;
            float fy = shell.y[f] + ny * drift;
            float fz = shell.z[f] + nz * drift;
            int axis = shell.axis[f];
            int sign = shell.sign[f];
            boolean outer = (axis == 0 ? ex - fx : axis == 1 ? ey - fy : ez - fz) * sign > 0.0F;

            float vx = ex - fx;
            float vy = ey - fy;
            float vz = ez - fz;
            float distance = MathHelper.sqrt(vx * vx + vy * vy + vz * vz);
            float facing = distance < 1.0E-4F ? 1.0F : Math.abs(nx * vx + ny * vy + nz * vz) / distance;
            float rim = (1.0F - facing) * (1.0F - facing);
            float alpha = inside ? 0.03F + 0.1F * rim : outer ? 0.05F + 0.3F * rim : 0.02F + 0.1F * rim;

            float hot = flash + 0.55F * sparkle(shell.id[f], time, 1.0F / 30.0F, 0.1F);
            float band = MathHelper.sin(fy * 4.0F - time * 0.2F);
            if (band > 0.0F) {
                float b4 = band * band * band * band;
                hot += 0.25F * b4 * b4 * b4;
            }
            // The edge of the sweep, or each pixel as it comes or goes, flashes.
            hot += (1.0F - in) * 0.9F + (1.0F - out) * 0.9F;
            for (int r = 0; r < ripples; r++) {
                float angle = (float) Math.acos(MathHelper.clamp(nx * rx[r] + ny * ry[r] + nz * rz[r], -1.0F, 1.0F));
                float off = (angle - since[r] * RIPPLE_SPEED) / 0.3F;
                hot += (float) Math.exp(-off * off) * (1.0F - since[r] / RIPPLE_TICKS);
            }
            if (cracked) {
                alpha *= 0.35F + 0.65F * noise(shell.id[f], (int) (time * 0.7F));
                hot += 0.25F;
            }
            if (resizing) hot += 0.3F * sparkle(shell.id[f] + 77, time * 4.0F, 1.0F / 6.0F, 0.5F) + 0.1F;
            if (charged > 0.0F) {
                hot += charged * (0.25F + 0.5F * sparkle(shell.id[f] + 991, time * 2.0F, 1.0F / 8.0F, 0.3F));
                alpha *= 1.0F + 0.8F * charged;
            }
            hot = Math.min(1.0F, hot);

            float[] tint = hot > 0.02F ? mix(accent, hot * 0.6F) : colour;
            float value = (alpha + hot * (inside ? 0.14F : 0.35F)) * SHADE[axis * 2 + (sign > 0 ? 0 : 1)] * shown * steady;
            float at = axis == 0 ? fx : axis == 1 ? fy : fz;
            float uc = axis == 0 ? fy : axis == 1 ? fz : fx;
            float vc = axis == 0 ? fz : axis == 1 ? fx : fy;
            axisQuad(buffer, matrix, -ex, -ey, -ez, axis, at, outer ? sign : -sign,
                    uc - half, vc - half, uc + half, vc + half, tint, value);
        }
        float whole = MathHelper.clamp(formed, 0.0F, 1.0F) * (unformed < 0.0F ? 1.0F : MathHelper.clamp(1.0F - unformed, 0.0F, 1.0F));
        if (whole > 0.0F) {
            groundRing(player, buffer, matrix, centre, seen.bubbleRadius, ground > Float.NEGATIVE_INFINITY ? ground : -player.getHeight() * 0.5F,
                    eye, colour, (0.55F + 0.25F * flash) * whole * steady);
        }
    }

    /**
     * Where the bubble meets the ground, a line of light on it, wherever the ground is (2026-10-21: on an
     * edge, a ring at the feet's level floated out over the drop). Round the bubble, the ground under each
     * point of its shell is found and the point moved to where the shell meets it, a few times over; where
     * the shell meets no ground (over a drop, or into a wall) there is no line. Pixels along it, on the ground.
     */
    private static void groundRing(LivingEntity player, VertexConsumer buffer, Matrix4f matrix, Vec3d centre, float radius,
                                   float guess, Vec3d eye, float[] colour, float alpha) {
        if (alpha <= 0.01F) return;
        World world = player.getWorld();
        int samples = MathHelper.clamp(Math.round(MathHelper.TAU * radius / (PX * 6.0F)), 24, 128);
        Vec3d[] points = new Vec3d[samples];
        double square = radius * radius;
        for (int k = 0; k < samples; k++) {
            double angle = MathHelper.TAU * k / (double) samples;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double y = guess;
            for (int pass = 0; pass < 3 && !Double.isNaN(y); pass++) {
                double next = groundAt(world, player, centre, radius, y, cos, sin);
                if (Double.isNaN(next) || Math.abs(next - y) < 0.02D) {
                    y = next;
                    break;
                }
                y = next;
            }
            if (Double.isNaN(y) || y <= -radius || y >= radius * 0.9D) continue;
            // Checked where it ends up: the ground there must be where it was taken to be.
            double there = groundAt(world, player, centre, radius, y, cos, sin);
            if (Double.isNaN(there) || Math.abs(there - y) > 0.25D) continue;
            double across = Math.sqrt(Math.max(0.0D, square - y * y));
            points[k] = new Vec3d(centre.x + cos * across, centre.y + y + 0.03D, centre.z + sin * across);
        }
        float[] edge = mix(colour, 0.35F);
        Vector3f x = new Vector3f(PX * 0.5F, 0.0F, 0.0F);
        Vector3f z = new Vector3f(0.0F, 0.0F, PX * 0.5F);
        for (int k = 0; k < samples; k++) {
            Vec3d a = points[k];
            Vec3d b = points[(k + 1) % samples];
            if (a == null || b == null || Math.abs(a.y - b.y) > 0.6D) continue;
            int steps = Math.max(1, MathHelper.ceil(a.distanceTo(b) / PX));
            for (int i = 0; i < steps; i++) {
                Vec3d at = a.lerp(b, i / (double) steps).subtract(eye);
                // Both ways round, so it shows from above and from inside it, below.
                square(buffer, matrix, (float) at.x, (float) at.y, (float) at.z, x, z, edge, alpha);
                square(buffer, matrix, (float) at.x, (float) at.y, (float) at.z, z, x, edge, alpha);
            }
        }
    }

    /**
     * How high the ground is (from the bubble's middle) under the point of its shell at height {@code y}
     * that way ({@code cos}, {@code sin}): the first solid top below a little above it, down to below the
     * shell's bottom. NaN for none, or for a point inside a block.
     */
    private static double groundAt(World world, LivingEntity player, Vec3d centre, float radius, double y, double cos, double sin) {
        if (y <= -radius || y >= radius) return Double.NaN;
        double across = Math.sqrt(Math.max(0.0D, radius * radius - y * y));
        double x = centre.x + cos * across;
        double z = centre.z + sin * across;
        Vec3d from = new Vec3d(x, centre.y + Math.min(radius - 0.05D, y + 1.5D), z);
        Vec3d to = new Vec3d(x, centre.y - radius - 0.1D, z);
        BlockHitResult hit = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,
                player));
        if (hit.getType() == HitResult.Type.MISS || hit.isInsideBlock()) return Double.NaN;
        return hit.getPos().y - centre.y;
    }

    /** Broken bubbles flying apart: each pixel thrown out and falling, white-hot at first, going one by one. */
    private static void shatters(VertexConsumer buffer, Matrix4f matrix, Vec3d eye, float time) {
        for (Shatter shatter : SHATTERS) {
            float t = time - shatter.start();
            if (t < 0.0F || t > SHATTER_TICKS) continue;
            float age = t / SHATTER_TICKS;
            Shell shell = shell(shatter.radius());
            float half = shell.voxel * 0.5F;
            float heat = Math.max(0.0F, 1.0F - t / 3.0F);
            float[] tint = mix(floats(shatter.colour()), 0.3F + 0.6F * heat);
            float cx = (float) (shatter.centre().x - eye.x);
            float cy = (float) (shatter.centre().y - eye.y);
            float cz = (float) (shatter.centre().z - eye.z);
            for (int f = 0; f < shell.count; f++) {
                if (noise(shell.id[f], 0x5EA5) < age * 1.15F) continue;
                float speed = 0.03F + 0.07F * noise(shell.id[f], 0x5EED);
                float fx = shell.x[f] + shell.nx[f] * speed * t;
                float fy = shell.y[f] + shell.ny[f] * speed * t - 0.008F * t * t;
                float fz = shell.z[f] + shell.nz[f] * speed * t;
                int axis = shell.axis[f];
                int sign = shell.sign[f];
                boolean outer = ((axis == 0 ? -cx - fx : axis == 1 ? -cy - fy : -cz - fz)) * sign > 0.0F;
                float at = axis == 0 ? fx : axis == 1 ? fy : fz;
                float uc = axis == 0 ? fy : axis == 1 ? fz : fx;
                float vc = axis == 0 ? fz : axis == 1 ? fx : fy;
                float value = (0.4F * (1.0F - age) + 0.45F * heat) * SHADE[axis * 2 + (sign > 0 ? 0 : 1)];
                axisQuad(buffer, matrix, cx, cy, cz, axis, at, outer ? sign : -sign,
                        uc - half, vc - half, uc + half, vc + half, tint, value);
            }
        }
    }

    private static Shell shell(float radius) {
        return SHELLS.computeIfAbsent(Math.round(radius * 64.0F), key -> buildShell(radius));
    }

    /** Every face of a ball of cubes {@code radius} across that has open air on its other side. */
    private static Shell buildShell(float radius) {
        float voxel = voxelFor(radius);
        float cells = radius / voxel;
        float limit = cells * cells;
        int reach = MathHelper.ceil(cells) + 1;
        List<int[]> faces = new ArrayList<>();
        for (int i = -reach; i < reach; i++) {
            for (int j = -reach; j < reach; j++) {
                for (int k = -reach; k < reach; k++) {
                    if (!solid(i, j, k, limit)) continue;
                    for (int d = 0; d < 6; d++) {
                        int[] step = DIRECTIONS[d];
                        if (!solid(i + step[0], j + step[1], k + step[2], limit)) faces.add(new int[] {i, j, k, d});
                    }
                }
            }
        }

        Shell shell = new Shell();
        shell.voxel = voxel;
        int count = shell.count = faces.size();
        shell.x = new float[count];
        shell.y = new float[count];
        shell.z = new float[count];
        shell.nx = new float[count];
        shell.ny = new float[count];
        shell.nz = new float[count];
        shell.axis = new byte[count];
        shell.sign = new byte[count];
        shell.id = new int[count];
        shell.order = new float[count];
        for (int f = 0; f < count; f++) {
            int[] face = faces.get(f);
            int[] step = DIRECTIONS[face[3]];
            float cx = face[0] + 0.5F;
            float cy = face[1] + 0.5F;
            float cz = face[2] + 0.5F;
            shell.x[f] = (cx + step[0] * 0.5F) * voxel;
            shell.y[f] = (cy + step[1] * 0.5F) * voxel;
            shell.z[f] = (cz + step[2] * 0.5F) * voxel;
            float length = MathHelper.sqrt(cx * cx + cy * cy + cz * cz);
            shell.nx[f] = cx / length;
            shell.ny[f] = cy / length;
            shell.nz[f] = cz / length;
            shell.axis[f] = (byte) (face[3] / 2);
            shell.sign[f] = (byte) (face[3] % 2 == 0 ? 1 : -1);
            shell.id[f] = ((face[0] * 73 + face[1]) * 73 + face[2]) * 6 + face[3];
            shell.order[f] = noise(shell.id[f], 0x0BB1E);
        }
        return shell;
    }

    private static boolean solid(int i, int j, int k, float limit) {
        float x = i + 0.5F;
        float y = j + 0.5F;
        float z = k + 0.5F;
        return x * x + y * y + z * z <= limit;
    }

    // -------------------------------------------------------------------------
    // Rings: the parry, and what a cast throws off
    // -------------------------------------------------------------------------

    /**
     * A ring of pixels facing {@code normal}, with, if {@code fill}, its middle flickering faintly. As
     * {@code dissolve} goes from 0 to 1 its pixels go out one by one, each drifting outward as it fades.
     */
    static void ring(VertexConsumer buffer, Matrix4f matrix, Vec3d centre, Vec3d normal, float radius,
                             float[] colour, float alpha, float time, int seed, boolean fill, float dissolve) {
        Vec3d side = normal.crossProduct(UP);
        if (side.lengthSquared() < 1.0E-4D) side = normal.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        side = side.normalize();
        Vec3d up = side.crossProduct(normal).normalize();
        Vector3f halfSide = new Vector3f((float) side.x, (float) side.y, (float) side.z).mul(PX * 0.5F);
        Vector3f halfUp = new Vector3f((float) up.x, (float) up.y, (float) up.z).mul(PX * 0.5F);
        float[] edge = mix(colour, 0.35F);
        float pixels = radius / PX;
        float thickness = 0.75F + pixels * 0.04F;
        int extent = MathHelper.ceil(pixels + thickness) + 1;
        for (int a = -extent; a < extent; a++) {
            for (int b = -extent; b < extent; b++) {
                float distance = MathHelper.sqrt((a + 0.5F) * (a + 0.5F) + (b + 0.5F) * (b + 0.5F));
                boolean onRing = Math.abs(distance - pixels) < thickness;
                if (!onRing && (!fill || distance > pixels)) continue;
                int cell = seed * 977 + (a + 64) * 131 + b;
                // Each pixel's own moment to go; it fades over the last stretch before it.
                float goes = noise(cell, 0xD155);
                float left = MathHelper.clamp((goes + 0.2F - dissolve * 1.2F) / 0.2F, 0.0F, 1.0F);
                if (left <= 0.0F) continue;
                float value = onRing ? 1.0F : (0.06F + 0.3F * sparkle(cell, time, 1.0F / 6.0F, 0.35F)) * (1.0F - dissolve);
                double push = dissolve * goes * 0.12D;
                Vec3d at = centre.add(side.multiply((a + 0.5D) * PX * (1.0D + push))).add(up.multiply((b + 0.5D) * PX * (1.0D + push)));
                square(buffer, matrix, (float) at.x, (float) at.y, (float) at.z, halfSide, halfUp, onRing ? edge : colour,
                        alpha * value * left);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Trails and bits
    // -------------------------------------------------------------------------

    /** Each bolt's trail: a soft ribbon in its colour with a white heart, narrowing and fading behind it. */
    private static void trails(MinecraftClient client, VertexConsumer buffer, Matrix4f matrix, Vec3d eye, float tickDelta) {
        int roll = SorceryClient.ticks;
        for (Map.Entry<Integer, Trail> entry : TRAILS.entrySet()) {
            Trail trail = entry.getValue();
            List<Vec3d> points = new ArrayList<>(trail.points);
            if (client.world.getEntityById(entry.getKey()) instanceof EnergyBoltEntity bolt) {
                // The newest point is where the blast is at the end of this tick; it is drawn short of that.
                if (!points.isEmpty()) points.remove(points.size() - 1);
                points.add(bolt.getLerpedPos(tickDelta));
            }
            if (points.size() < 2) continue;
            // The tail draws in smoothly rather than a tick at a time.
            if (trail.points.size() >= trail.keep) points.set(0, points.get(0).lerp(points.get(1), tickDelta));
            int last = points.size() - 1;

            if (trail.kind == EnergyBoltEntity.KIND_STUN && trail.electric) {
                // Crackling, a stun blast leaves lightning, not a ribbon: a jagged crackle in its accent, thrown anew each tick.
                for (int i = 0; i < last; i++) {
                    float from = (i + 1) / (float) last;
                    fork(buffer, matrix, points.get(i), points.get(i + 1), eye, i % 2 == 0 ? trail.colour2 : trail.colour,
                            entry.getKey() * 17 + i, roll, 0.3F + 0.5F * from);
                }
                continue;
            }

            float width = (0.16F + 0.14F * trail.charge) * (1.0F + 0.3F * trail.momentum) * (0.2F + 0.8F * trail.left);
            // A calm stun blast's ribbon is a thin one.
            if (trail.kind == EnergyBoltEntity.KIND_STUN) width *= 0.55F;
            float[] heart = mix(trail.colour2, 0.6F);
            float heat = 0.6F + 0.3F * trail.momentum;
            for (int i = 0; i < last; i++) {
                float from = i / (float) last;
                float to = (i + 1) / (float) last;
                float wideFrom = width * (0.1F + 0.9F * from);
                float wideTo = width * (0.1F + 0.9F * to);
                softTaper(buffer, matrix, points.get(i), points.get(i + 1), eye, wideFrom, wideTo, trail.colour,
                        0.65F * from * from, 0.65F * to * to);
                taper(pick(buffer, heart), matrix, points.get(i), points.get(i + 1), eye, wideFrom * 0.25F, wideTo * 0.25F, heart,
                        heat * from * from, heat * to * to);
            }
        }
    }

    /** Every bit: a pixel of light with a short streak behind it, white-hot at first. */
    private static void bits(VertexConsumer buffer, Matrix4f matrix, Vec3d eye, Quaternionf rotation, float tickDelta) {
        for (Bit bit : BITS) {
            float age = (bit.age + tickDelta) / bit.life;
            if (age >= 1.0F) continue;
            float fade = 1.0F - age * age;
            float[] colour = mix(bit.colour, bit.heat * Math.max(0.0F, 1.0F - age * 1.6F));
            Vec3d head = new Vec3d(MathHelper.lerp(tickDelta, bit.x1, bit.x), MathHelper.lerp(tickDelta, bit.y1, bit.y),
                    MathHelper.lerp(tickDelta, bit.z1, bit.z));
            Vec3d last = new Vec3d(bit.x1, bit.y1, bit.z1);
            Vec3d before = new Vec3d(bit.x2, bit.y2, bit.z2);
            float half = bit.size * PX * 0.5F;
            VertexConsumer into = pick(buffer, colour);
            billboard(into, matrix, head.subtract(eye), rotation, half, colour, 0.95F * fade);
            strip(into, matrix, last, head, eye, half * 1.6F, colour, 0.5F * fade);
            strip(pick(buffer, bit.colour), matrix, before, last, eye, half, bit.colour, 0.25F * fade);
        }
    }

    // -------------------------------------------------------------------------
    // Geometry. Everything is from the camera; solid things are wound to face out, flat things face the
    // camera or go both ways round. Every vertex goes through put().
    // -------------------------------------------------------------------------

    /**
     * One vertex, moved by {@code matrix} here and written whole, so the same call fills a
     * position-and-colour buffer (which skips what it has no room for) and the shader-pack layer's entity
     * format alike. The texture coordinates only need to land somewhere on a white texture.
     */
    private static void put(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z,
                            float r, float g, float b, float alpha) {
        matrix.transformPosition(x, y, z, SCRATCH);
        buffer.vertex(SCRATCH.x, SCRATCH.y, SCRATCH.z, r, g, b, clamp(alpha), SCRATCH.x * 0.5F, SCRATCH.y * 0.5F,
                OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, 0.0F, 1.0F, 0.0F);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, Vec3d at, float[] colour, float alpha) {
        put(buffer, matrix, (float) at.x, (float) at.y, (float) at.z, colour[0], colour[1], colour[2], alpha);
    }

    /**
     * A soft round glow facing the camera: {@code alpha} in the middle, nothing at the edge, which is
     * {@code size} out.
     */
    static void glow(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Quaternionf rotation,
                             float size, float[] colour, float alpha) {
        glow(buffer, matrix, at, rotation, size, colour, alpha, Float.NEGATIVE_INFINITY);
    }

    /**
     * As {@link #glow}, kept off the ground: nothing of it lower than {@code floor} (from the camera, as
     * {@code at} is), its lower half squashed above it instead, so a big glow near the ground fades out over
     * it rather than being cut off by it (2026-10-21: the clash's light "clips into the ground").
     */
    static void glow(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Quaternionf rotation,
                     float size, float[] colour, float alpha, float floor) {
        ellipse(buffer, matrix, at, new Vector3f(size, 0.0F, 0.0F).rotate(rotation),
                new Vector3f(0.0F, size, 0.0F).rotate(rotation), colour, alpha, floor);
    }

    /**
     * Where the ground is under {@code at}, within {@code depth} blocks, a hair above it and from the camera
     * at {@code eye}, for {@link #glow(VertexConsumer, Matrix4f, Vec3d, Quaternionf, float, float[], float, float)};
     * with no ground that near, no floor at all.
     */
    static float floorUnder(MinecraftClient client, Vec3d at, double depth, Vec3d eye) {
        if (client.world == null || client.player == null) return Float.NEGATIVE_INFINITY;
        HitResult hit = client.world.raycast(new RaycastContext(at, at.add(0.0D, -depth, 0.0D), RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, client.player));
        if (hit.getType() == HitResult.Type.MISS) return Float.NEGATIVE_INFINITY;
        return (float) (hit.getPos().y + 0.05D - eye.y);
    }

    /**
     * A soft glow stretched along {@code side} and {@code up}: {@code alpha} in the middle, nothing at the
     * rim. Eight triangles, each a quad with the middle given twice, both ways round (the camera's rotation
     * turns +x to the viewer's left, which makes the winding easy to get backwards).
     */
    private static void ellipse(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Vector3f side, Vector3f up,
                                float[] colour, float alpha) {
        ellipse(buffer, matrix, at, side, up, colour, alpha, Float.NEGATIVE_INFINITY);
    }

    /** As {@link #ellipse(VertexConsumer, Matrix4f, Vec3d, Vector3f, Vector3f, float[], float)}, none of it lower than {@code floor}. */
    private static void ellipse(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Vector3f side, Vector3f up,
                                float[] colour, float alpha, float floor) {
        float x = (float) at.x, y = Math.max(floor, (float) at.y), z = (float) at.z;
        float r = colour[0], g = colour[1], b = colour[2];
        for (int i = 0; i < 8; i++) {
            float c0 = MathHelper.cos(MathHelper.TAU * i / 8.0F), s0 = MathHelper.sin(MathHelper.TAU * i / 8.0F);
            float c1 = MathHelper.cos(MathHelper.TAU * (i + 1) / 8.0F), s1 = MathHelper.sin(MathHelper.TAU * (i + 1) / 8.0F);
            float ax = x + side.x * c0 + up.x * s0, ay = Math.max(floor, y + side.y * c0 + up.y * s0), az = z + side.z * c0 + up.z * s0;
            float bx = x + side.x * c1 + up.x * s1, by = Math.max(floor, y + side.y * c1 + up.y * s1), bz = z + side.z * c1 + up.z * s1;
            put(buffer, matrix, x, y, z, r, g, b, alpha);
            put(buffer, matrix, x, y, z, r, g, b, alpha);
            put(buffer, matrix, ax, ay, az, r, g, b, 0.0F);
            put(buffer, matrix, bx, by, bz, r, g, b, 0.0F);
            put(buffer, matrix, x, y, z, r, g, b, alpha);
            put(buffer, matrix, x, y, z, r, g, b, alpha);
            put(buffer, matrix, bx, by, bz, r, g, b, 0.0F);
            put(buffer, matrix, ax, ay, az, r, g, b, 0.0F);
        }
    }

    /** A hard square of light facing the camera, both ways round: a pixel. */
    static void billboard(VertexConsumer buffer, Matrix4f matrix, Vec3d at, Quaternionf rotation,
                                  float size, float[] colour, float alpha) {
        Vector3f side = new Vector3f(size, 0.0F, 0.0F).rotate(rotation);
        Vector3f up = new Vector3f(0.0F, size, 0.0F).rotate(rotation);
        square(buffer, matrix, (float) at.x, (float) at.y, (float) at.z, side, up, colour, alpha);
    }

    /** A square at {@code x, y, z} (from the camera), {@code side} and {@code up} from its middle to its edges, both ways round. */
    static void square(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z,
                       Vector3f side, Vector3f up, float[] colour, float alpha) {
        float r = colour[0], g = colour[1], b = colour[2];
        put(buffer, matrix, x - side.x - up.x, y - side.y - up.y, z - side.z - up.z, r, g, b, alpha);
        put(buffer, matrix, x + side.x - up.x, y + side.y - up.y, z + side.z - up.z, r, g, b, alpha);
        put(buffer, matrix, x + side.x + up.x, y + side.y + up.y, z + side.z + up.z, r, g, b, alpha);
        put(buffer, matrix, x - side.x + up.x, y - side.y + up.y, z - side.z + up.z, r, g, b, alpha);
        put(buffer, matrix, x - side.x + up.x, y - side.y + up.y, z - side.z + up.z, r, g, b, alpha);
        put(buffer, matrix, x + side.x + up.x, y + side.y + up.y, z + side.z + up.z, r, g, b, alpha);
        put(buffer, matrix, x + side.x - up.x, y + side.y - up.y, z + side.z - up.z, r, g, b, alpha);
        put(buffer, matrix, x - side.x - up.x, y - side.y - up.y, z - side.z - up.z, r, g, b, alpha);
    }

    /** A strip from {@code a} to {@code b} in the world, {@code width} across, turned to face the camera. */
    static void strip(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye,
                              float width, float[] colour, float alpha) {
        taper(buffer, matrix, a, b, eye, width, width, colour, alpha, alpha);
    }

    /** As {@link #strip}, its width and brightness running from one end's to the other's. */
    static void taper(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye,
                              float widthA, float widthB, float[] colour, float alphaA, float alphaB) {
        Vec3d across = across(a, b, eye);
        if (across == null) return;
        Vec3d ra = a.subtract(eye);
        Vec3d rb = b.subtract(eye);
        Vec3d xa = across.multiply(widthA * 0.5D);
        Vec3d xb = across.multiply(widthB * 0.5D);
        Vec3d[] corners = {ra.subtract(xa), ra.add(xa), rb.add(xb), rb.subtract(xb)};
        float[] alphas = {alphaA, alphaA, alphaB, alphaB};
        for (int i = 0; i < 4; i++) vertex(buffer, matrix, corners[i], colour, alphas[i]);
        for (int i = 3; i >= 0; i--) vertex(buffer, matrix, corners[i], colour, alphas[i]);
    }

    /** As {@link #taper}, but soft: bright along its middle and fading to nothing at both edges. */
    static void softTaper(VertexConsumer buffer, Matrix4f matrix, Vec3d a, Vec3d b, Vec3d eye,
                                  float widthA, float widthB, float[] colour, float alphaA, float alphaB) {
        Vec3d across = across(a, b, eye);
        if (across == null) return;
        Vec3d ra = a.subtract(eye);
        Vec3d rb = b.subtract(eye);
        Vec3d xa = across.multiply(widthA * 0.5D);
        Vec3d xb = across.multiply(widthB * 0.5D);
        for (int half = -1; half <= 1; half += 2) {
            Vec3d[] corners = {ra, ra.add(xa.multiply(half)), rb.add(xb.multiply(half)), rb};
            float[] alphas = {alphaA, 0.0F, 0.0F, alphaB};
            for (int i = 0; i < 4; i++) vertex(buffer, matrix, corners[i], colour, alphas[i]);
            for (int i = 3; i >= 0; i--) vertex(buffer, matrix, corners[i], colour, alphas[i]);
        }
    }

    /** The way across a strip from {@code a} to {@code b} that faces the camera, or null if it is end on. */
    @Nullable
    private static Vec3d across(Vec3d a, Vec3d b, Vec3d eye) {
        Vec3d along = b.subtract(a);
        Vec3d toEye = eye.subtract(a.add(b).multiply(0.5D));
        Vec3d across = along.crossProduct(toEye);
        return across.lengthSquared() < 1.0E-8D ? null : across.normalize();
    }

    /**
     * One quad, wound so it faces {@code outward} and shows from that side only. The first two corners
     * take the first colour, the last two the second.
     */
    static void facing(VertexConsumer buffer, Matrix4f matrix, Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3,
                               Vec3d outward, float[] colourA, float alphaA, float[] colourB, float alphaB) {
        Vec3d normal = p1.subtract(p0).crossProduct(p3.subtract(p0));
        vertex(buffer, matrix, p0, colourA, alphaA);
        if (normal.dotProduct(outward) >= 0.0D) {
            vertex(buffer, matrix, p1, colourA, alphaA);
            vertex(buffer, matrix, p2, colourB, alphaB);
            vertex(buffer, matrix, p3, colourB, alphaB);
        } else {
            vertex(buffer, matrix, p3, colourB, alphaB);
            vertex(buffer, matrix, p2, colourB, alphaB);
            vertex(buffer, matrix, p1, colourA, alphaA);
        }
    }

    /**
     * A square on the plane across {@code axis} (0 x, 1 y, 2 z), {@code at} along it, from (u0, v0) to
     * (u1, v1) on the other two (y and z, z and x, x and y), facing {@code facing} (+1 or -1) along the
     * axis; all from (ox, oy, oz).
     */
    private static void axisQuad(VertexConsumer buffer, Matrix4f matrix, float ox, float oy, float oz, int axis,
                                 float at, int facing, float u0, float v0, float u1, float v1, float[] colour, float alpha) {
        if (facing > 0) {
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u0, v0, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u1, v0, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u1, v1, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u0, v1, colour, alpha);
        } else {
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u0, v0, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u0, v1, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u1, v1, colour, alpha);
            axisVertex(buffer, matrix, ox, oy, oz, axis, at, u1, v0, colour, alpha);
        }
    }

    private static void axisVertex(VertexConsumer buffer, Matrix4f matrix, float ox, float oy, float oz, int axis,
                                   float at, float u, float v, float[] colour, float alpha) {
        float x;
        float y;
        float z;
        if (axis == 0) {
            x = at;
            y = u;
            z = v;
        } else if (axis == 1) {
            x = v;
            y = at;
            z = u;
        } else {
            x = u;
            y = v;
            z = at;
        }
        put(buffer, matrix, ox + x, oy + y, oz + z, colour[0], colour[1], colour[2], alpha);
    }

    // -------------------------------------------------------------------------
    // Numbers
    // -------------------------------------------------------------------------

    /**
     * A pixel's soft flash: dark most of the time; now and then, in a cycle of its own, it fades up and
     * back down. {@code rate} is cycles a tick, {@code chance} the share of cycles it lights in.
     */
    static float sparkle(int cell, float time, float rate, float chance) {
        float cycles = time * rate + noise(cell, 0x5EED);
        int cycle = MathHelper.floor(cycles);
        if (noise(cell, cycle) > chance) return 0.0F;
        float glow = MathHelper.sin((cycles - cycle) * MathHelper.PI);
        return glow * glow;
    }

    static float noise(int a, int b) {
        int h = a * 0x9E3779B9 + b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** {@link #mix}, for the clash's circles. */
    static float[] mixed(float[] colour, float amount) {
        return mix(colour, amount);
    }

    /** {@code colour} taken {@code amount} of the way to white. */
    private static float[] mix(float[] colour, float amount) {
        float w = clamp(amount);
        return new float[] {colour[0] + (1.0F - colour[0]) * w, colour[1] + (1.0F - colour[1]) * w, colour[2] + (1.0F - colour[2]) * w};
    }

    private static float clamp(float value) {
        return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
    }

    static float[] floats(int colour) {
        return new float[] {(colour >> 16 & 0xFF) / 255.0F, (colour >> 8 & 0xFF) / 255.0F, (colour & 0xFF) / 255.0F};
    }

    // -------------------------------------------------------------------------
    // The bolt's renderer
    // -------------------------------------------------------------------------

    /**
     * The bolt's entity renderer draws nothing: bolts are drawn with the rest of Sorcery at the end of the
     * world ({@link #bolts}), where they can hide nothing behind them.
     */
    public static final class BoltRenderer extends EntityRenderer<EnergyBoltEntity> {

        private static final Identifier TEXTURE = new Identifier("textures/misc/white.png");

        public BoltRenderer(EntityRendererFactory.Context context) {
            super(context);
        }

        @Override
        public void render(EnergyBoltEntity bolt, float yaw, float tickDelta, MatrixStack matrices,
                           VertexConsumerProvider consumers, int light) {
        }

        @Override
        public Identifier getTexture(EnergyBoltEntity bolt) {
            return TEXTURE;
        }
    }
}
