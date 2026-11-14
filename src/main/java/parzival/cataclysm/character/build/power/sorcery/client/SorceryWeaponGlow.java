package parzival.cataclysm.character.build.power.sorcery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.client.render.LateWorldDraw;

/**
 * What a sorcerer holds lights up with their arm (2026-10-21: "when you use a spell, not only the arm
 * lights up, but the weapon as well"), with the arm's own crackle (2026-10-21: "the exact same type of
 * effect that we have on the arm during sorcery, over the sword"): the arm's streams of light
 * ({@code sorcery_arm_energy.png}, {@link SorceryArmGlow}) running up it to its tip and jumping from column to
 * column every two ticks, in the caster's colour, added as light, as strongly as the casting arm glows
 * ({@link SorceryClient#armGlow}: a flare on every cast and hit, steady while a bolt is held or a beam is out).
 * (The first try drew the item again lit up, and its clear pixels lit up with it, a glowing square; the second
 * was a pixelated glint, "a bit funky, and not that magical".)
 *
 * <p>Drawn as vanilla draws the enchantment glint: the item's own faces again, on only what the item itself
 * drew (an equal depth test), its texture coordinates turned into the streams' so that each of their texels
 * lies on exactly one of the item's pixels (from the item's sprite: where it is on the atlas and how many pixels
 * it has), moving a whole pixel at a time. Tinted through the shader colour, so each colour and strength is a
 * layer of its own, made once.</p>
 *
 * <p>From {@code HeldItemRendererSorceryMixin}, wherever a held item is drawn, in first person and on the
 * body. Only the main hand's, the casting arm's; only ordinary item models: an item drawn by a renderer of
 * its own, a shield or a trident, keeps its look.</p>
 *
 * <h2>After the item, never before it</h2>
 * <p>The equal depth test needs the item's depth there already, and the item itself is drawn late: its layer
 * is one of the world buffer's fixed ones, drawn when the whole buffer is, after any other layer asked for in
 * between. So in first person (and in a screen) the buffer is drawn first, item and all, and the glint goes
 * after it; in the world it is held, as it was placed, and drawn at {@code WorldRenderEvents.LAST} with the
 * rest of Sorcery's light ({@link LateWorldDraw}).</p>
 */
public final class SorceryWeaponGlow {

    /** The arm's streams, the very texture: greyscale, so the light is the caster's colour. */
    private static final Identifier STREAMS = Cataclysm.id("textures/entity/sorcery_arm_energy.png");
    /** Its size in texels. */
    private static final int TEXELS = 64;
    /** How fast the streams run, as the arm's (texture across a tick), and every how many ticks they jump columns. */
    private static final float RUN_PER_TICK = 0.0375F;
    private static final float JUMP_TICKS = 2.0F;
    /** How many strengths it is drawn at (each a layer). */
    private static final int LEVELS = 8;

    /** The enchantment shimmer's layers: the shimmer's own quads are not glinted a second time. */
    private static final Set<RenderLayer> GLINTS = Set.of(RenderLayer.getGlint(), RenderLayer.getDirectGlint(),
            RenderLayer.getGlintTranslucent(), RenderLayer.getEntityGlint(), RenderLayer.getDirectEntityGlint(),
            RenderLayer.getArmorGlint(), RenderLayer.getArmorEntityGlint());

    /** A layer for each sprite, colour and strength: its placing on the sprite and its tint are its own. */
    private static final Map<String, RenderLayer> LAYERS = new HashMap<>();

    /** Glints placed in the world this frame, drawn at {@code LAST}. */
    private static final List<Late> LATE = new ArrayList<>();

    /** Between the start of the world's render and its {@code LAST}: where a glint is held rather than drawn. */
    private static boolean inWorld;

    private SorceryWeaponGlow() {
    }

    static void register() {
        WorldRenderEvents.START.register(context -> {
            LATE.clear();
            inWorld = true;
        });
        WorldRenderEvents.LAST.register(SorceryWeaponGlow::drawLate);
    }

    public static void render(LivingEntity entity, ItemStack stack, ModelTransformationMode mode, boolean leftHanded,
                              MatrixStack matrices, VertexConsumerProvider consumers) {
        if (!(entity instanceof PlayerEntity player) || stack.isEmpty()) return;
        // The main hand's: in first person the hand it is drawn in (the stack can be a step behind while it
        // is swapped), on the body the very stack.
        boolean main = mode.isFirstPerson() ? leftHanded == (player.getMainArm() == Arm.LEFT) : stack == player.getMainHandStack();
        if (!main) return;
        float power = SorceryClient.armGlow(player, player.getMainArm());
        if (power <= 0.02F) return;
        MinecraftClient client = MinecraftClient.getInstance();
        BakedModel model = client.getItemRenderer().getModel(stack, player.getWorld(), player, player.getId());
        if (model.isBuiltin()) return;
        float time = player.age + client.getTickDelta();
        float flicker = 0.75F + 0.25F * SorceryVisuals.noise(player.getId() * 7 + 3, (int) (time / 2.0F));
        int level = Math.max(1, Math.min(LEVELS, Math.round(Math.min(1.0F, power * flicker) * LEVELS)));
        RenderLayer layer = layerFor(model.getParticleSprite(), SorceryClient.colourOf(player), level);

        if (inWorld && !mode.isFirstPerson()) {
            MatrixStack.Entry entry = matrices.peek();
            LATE.add(new Late(stack, mode, leftHanded, model, layer, new Matrix4f(entry.getPositionMatrix()),
                    new Matrix3f(entry.getNormalMatrix())));
            return;
        }
        if (!(consumers instanceof VertexConsumerProvider.Immediate immediate)) return;
        immediate.draw();
        draw(client, stack, mode, leftHanded, matrices, model, immediate.getBuffer(layer));
    }

    private static void drawLate(WorldRenderContext context) {
        inWorld = false;
        if (LATE.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        LateWorldDraw.prepareDepth();
        VertexConsumerProvider.Immediate immediate = LateWorldDraw.consumers();
        MatrixStack matrices = new MatrixStack();
        for (Late late : LATE) {
            matrices.peek().getPositionMatrix().set(late.position);
            matrices.peek().getNormalMatrix().set(late.normal);
            draw(client, late.stack, late.mode, late.leftHanded, matrices, late.model, immediate.getBuffer(late.layer));
        }
        immediate.draw();
        LATE.clear();
    }

    private static void draw(MinecraftClient client, ItemStack stack, ModelTransformationMode mode, boolean leftHanded,
                             MatrixStack matrices, BakedModel model, VertexConsumer buffer) {
        client.getItemRenderer().renderItem(stack, mode, leftHanded, matrices, layer -> GLINTS.contains(layer) ? Nothing.INSTANCE : buffer,
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, model);
    }

    /**
     * The layer for {@code sprite} in {@code colour} at {@code level} of {@link #LEVELS}: vanilla's held item
     * glint program (an equal depth test, no culling, colour only), added as light, with the arm's streams,
     * unblurred, its texture matrix putting one of their texels on each of the sprite's pixels, running them up
     * to its top (where a held tool's tip is) and jumping them sideways, a whole pixel at a time.
     */
    private static RenderLayer layerFor(Sprite sprite, int colour, int level) {
        String key = sprite.getContents().getId() + "/" + Integer.toHexString(colour) + "/" + level;
        return LAYERS.computeIfAbsent(key, unused -> {
            float minU = sprite.getMinU();
            float minV = sprite.getMinV();
            float pixelU = (sprite.getMaxU() - minU) / Math.max(1, sprite.getContents().getWidth());
            float pixelV = (sprite.getMaxV() - minV) / Math.max(1, sprite.getContents().getHeight());
            float strength = Math.min(1.0F, 0.35F + 0.65F * level / (float) LEVELS);
            float r = (colour >> 16 & 0xFF) / 255.0F * strength;
            float g = (colour >> 8 & 0xFF) / 255.0F * strength;
            float b = (colour & 0xFF) / 255.0F * strength;
            int seed = colour * 31 + level;
            RenderPhase.Texturing texturing = new RenderPhase.Texturing(Cataclysm.MOD_ID + "_sorcery_weapon", () -> {
                float ticks = Util.getMeasuringTimeMs() / 50.0F;
                // Whole texels only, so the streams stay on the item's pixels as they go.
                int jump = (int) (SorceryVisuals.noise(seed, (int) (ticks / JUMP_TICKS)) * TEXELS);
                int run = (int) (ticks * RUN_PER_TICK * TEXELS) % TEXELS;
                Matrix4f m = new Matrix4f()
                        .translation(jump / (float) TEXELS, run / (float) TEXELS, 0.0F)
                        .scale(1.0F / (TEXELS * pixelU), 1.0F / (TEXELS * pixelV), 1.0F)
                        .translate(-minU, -minV, 0.0F);
                RenderSystem.setTextureMatrix(m);
                RenderSystem.setShaderColor(r, g, b, 1.0F);
            }, () -> {
                RenderSystem.resetTextureMatrix();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            });
            return RenderLayer.of(Cataclysm.MOD_ID + ":sorcery_weapon", VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS, 256,
                    RenderLayer.MultiPhaseParameters.builder()
                            .program(RenderPhase.DIRECT_GLINT_PROGRAM)
                            .texture(new RenderPhase.Texture(STREAMS, false, false))
                            .writeMaskState(RenderPhase.COLOR_MASK)
                            .cull(RenderPhase.DISABLE_CULLING)
                            .depthTest(RenderPhase.EQUAL_DEPTH_TEST)
                            .transparency(RenderPhase.ADDITIVE_TRANSPARENCY)
                            .texturing(texturing)
                            .build(false));
        });
    }

    /** A glint placed in the world, as it was placed. */
    private record Late(ItemStack stack, ModelTransformationMode mode, boolean leftHanded, BakedModel model, RenderLayer layer,
                        Matrix4f position, Matrix3f normal) {
    }

    /** Where the shimmer's quads go: nowhere. */
    private enum Nothing implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void next() {
        }

        @Override
        public void fixedColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unfixColor() {
        }
    }
}
