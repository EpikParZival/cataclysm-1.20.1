package parzival.cataclysm.character.build.power.telekinesis.client;

import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * Held by someone's telekinesis, you struggle (2026-10-23: "make it a bit harder to escape, maybe like a mini
 * minigame for it"): a key is shown (forward, back, left, right or jump, as you have them bound), and pressing it
 * is a step toward breaking free and shows the next; the wrong one costs you a step back and a moment's lock. The
 * hold wears your progress down all the while, so it takes quick hands. Each right key is told to the server
 * ({@link Telekinesis#STRUGGLE}), which counts them (no faster than it allows) and lets you go when there are
 * enough; this keeps the same count, as near as it can, to show it.
 *
 * <p>On your screen, under the crosshair: BREAK FREE!, a bar of segments filling in your captor's colour, and the
 * key to press in a box, pulsing; red and shaking on a miss.</p>
 */
public final class TelekinesisStruggle {

    private static final Random RANDOM = Random.create();
    private static final int KEYS = 5;
    private static final int PIXEL = 2;

    /** Who holds you, -1 for nobody; the key asked for; how far along; the lock after a miss. */
    private static int holder = -1;
    private static int prompt = -1;
    private static float progress;
    private static int lockedUntil;
    private static int rightAt = -1000;
    private static int wrongAt = -1000;
    private static int heldSince;
    private static int ticks;

    private TelekinesisStruggle() {
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TelekinesisStruggle::tick);
        HudRenderCallback.EVENT.register(TelekinesisStruggle::render);
    }

    /** Whoever's telekinesis holds you, as the server last said; -1 for nobody. */
    private static int holderOf(MinecraftClient client) {
        if (client.player == null) return -1;
        for (Map.Entry<Integer, TelekinesisClient.State> entry : TelekinesisClient.STATES.entrySet()) {
            TelekinesisClient.State state = entry.getValue();
            if ((state.flags & Telekinesis.HOLDING) != 0 && state.target == client.player.getId()) return entry.getKey();
        }
        return -1;
    }

    private static KeyBinding[] keys(MinecraftClient client) {
        return new KeyBinding[] {client.options.forwardKey, client.options.backKey, client.options.leftKey, client.options.rightKey,
                client.options.jumpKey};
    }

    private static void tick(MinecraftClient client) {
        ticks++;
        int by = holderOf(client);
        if (by < 0) {
            holder = -1;
            return;
        }
        Telekinesis.Config config = Telekinesis.config();
        if (holder != by) {
            holder = by;
            progress = 0.0F;
            prompt = next(-1);
            heldSince = ticks;
            // Presses from before you were held do not count.
            for (KeyBinding key : keys(client)) while (key.wasPressed()) { }
        }
        progress = Math.max(0.0F, progress - config.struggleDecayPerSecond / 20.0F);
        if (client.currentScreen != null) return;
        KeyBinding[] keys = keys(client);
        for (int i = 0; i < KEYS; i++) {
            while (keys[i].wasPressed()) {
                if (ticks < lockedUntil) continue;
                if (i == prompt) {
                    progress = Math.min(config.struggleNeeded, progress + 1.0F);
                    rightAt = ticks;
                    prompt = next(prompt);
                    lockedUntil = ticks + config.struggleMinTicks;
                    ClientPlayNetworking.send(Telekinesis.STRUGGLE, PacketByteBufs.empty());
                    client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(),
                            0.9F + 0.8F * progress / config.struggleNeeded, 0.5F));
                    if (client.player != null) CataclysmScreenShakeClient.addShake(client.player.getEyePos(), 0.35F, 2.0F, 3);
                } else {
                    wrongAt = ticks;
                    lockedUntil = ticks + 10;
                    progress = Math.max(0.0F, progress - 0.5F);
                    client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.6F, 0.7F));
                }
            }
        }
    }

    /** Another key, not the one just asked for. */
    private static int next(int was) {
        int key = RANDOM.nextInt(KEYS);
        return key == was ? (key + 1 + RANDOM.nextInt(KEYS - 1)) % KEYS : key;
    }

    private static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (holder < 0 || prompt < 0 || client.player == null || client.options.hudHidden) return;
        Telekinesis.Config config = Telekinesis.config();
        TextRenderer text = client.textRenderer;
        float time = ticks + tickDelta;
        TelekinesisClient.State state = TelekinesisClient.STATES.get(holder);
        int colour = state != null ? state.colour : 0xB48CFF;
        int accent = state != null ? state.colour2 : 0xE0C8FF;
        boolean missed = ticks - wrongAt < 10;
        float in = MathHelper.clamp((time - heldSince) / 4.0F, 0.0F, 1.0F);
        int shake = missed ? Math.round((RANDOM.nextFloat() - 0.5F) * 6.0F) : 0;
        int cx = context.getScaledWindowWidth() / 2 + shake;
        int top = context.getScaledWindowHeight() / 2 + 22;

        // BREAK FREE!
        Text title = Text.translatable("hud.cataclysm.telekinesis.struggle");
        float pop = 1.15F + 0.1F * MathHelper.sin(time * 0.7F);
        int titleColour = missed ? 0xFF5050 : (ticks - rightAt < 3 ? 0xFFFFFF : mix(accent, 0.35F));
        scaled(context, text, title, cx - text.getWidth(title) * pop / 2.0F, top - 2.0F * (1.0F - in), pop, alpha(titleColour, in));

        // The bar: a segment for each key it takes, filling in their colour, white as it nears the end.
        int segments = Math.max(1, Math.round(config.struggleNeeded));
        int segment = 7;
        int gap = 1;
        int width = segments * (segment + gap) - gap;
        int x0 = cx - width / 2;
        int y0 = top + 14;
        context.fill(x0 - 2, y0 - 2, x0 + width + 2, y0 + 6 + 2, alpha(0x0C0C0C, 0.7F * in));
        float filled = progress / config.struggleNeeded;
        for (int i = 0; i < segments; i++) {
            float share = MathHelper.clamp(progress - i, 0.0F, 1.0F);
            int sx = x0 + i * (segment + gap);
            context.fill(sx, y0, sx + segment, y0 + 6, alpha(0x2A2A2A, 0.9F * in));
            if (share > 0.0F) {
                int fill = Math.round(segment * share);
                int c = missed ? 0xC04040 : mix(colour, 0.6F * filled);
                context.fill(sx, y0, sx + fill, y0 + 6, alpha(c, in));
                context.fill(sx, y0, sx + fill, y0 + 1, alpha(0xFFFFFF, 0.5F * in));
            }
        }

        // The key, in a box of pixels, pulsing; locked after a miss, grey.
        KeyBinding key = keys(client)[prompt];
        Text name = key.getBoundKeyLocalizedText();
        int boxWidth = Math.max(18, text.getWidth(name) + 10);
        int bx = cx - boxWidth / 2;
        int by = y0 + 12;
        boolean locked = ticks < lockedUntil && missed;
        float pulse = 0.7F + 0.3F * MathHelper.sin(time * 1.1F);
        int edge = locked ? 0x606060 : mix(colour, 0.3F + 0.4F * pulse);
        context.fill(bx, by, bx + boxWidth, by + 18, alpha(0x101010, 0.85F * in));
        for (int px = 0; px < boxWidth; px += PIXEL) {
            context.fill(bx + px, by, bx + px + PIXEL, by + PIXEL, alpha(edge, in));
            context.fill(bx + px, by + 18 - PIXEL, bx + px + PIXEL, by + 18, alpha(edge, in));
        }
        context.fill(bx, by, bx + PIXEL, by + 18, alpha(edge, in));
        context.fill(bx + boxWidth - PIXEL, by, bx + boxWidth, by + 18, alpha(edge, in));
        int nameColour = locked ? 0x808080 : (ticks - rightAt < 3 ? 0xFFFFFF : 0xF0F0F0);
        context.drawTextWithShadow(text, name, cx - text.getWidth(name) / 2, by + 5, alpha(nameColour, in));
    }

    private static void scaled(DrawContext context, TextRenderer text, Text line, float x, float y, float scale, int colour) {
        if ((colour >>> 24) < 8) return;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0.0F);
        matrices.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(text, line, 0, 0, colour);
        matrices.pop();
    }

    /** {@code rgb} taken {@code amount} of the way to white. */
    private static int mix(int rgb, float amount) {
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int b = rgb & 0xFF;
        r += Math.round((255 - r) * amount);
        g += Math.round((255 - g) * amount);
        b += Math.round((255 - b) * amount);
        return r << 16 | g << 8 | b;
    }

    private static int alpha(int rgb, float alpha) {
        return Math.round(MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | (rgb & 0xFFFFFF);
    }
}
