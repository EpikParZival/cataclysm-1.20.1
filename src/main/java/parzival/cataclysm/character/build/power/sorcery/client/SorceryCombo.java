package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.SorcerySounds;

/**
 * The chain, on your own HUD (2026-10-21, with the chain itself: see {@code Sorcery}; everyone's since
 * {@code Combo}, in your own character's colours whoever you are). In a panel
 * beside the hotbar (moved there from beside the crosshair, asked for) from the second hit on: the count in
 * pixel digits in your own colour, popping on every link
 * (more for the big moves), your accent flickering through them as it climbs; under it "HITS" and how much
 * harder your next hit lands, the name of the move that just linked it (in your accent when it was a
 * different move from the last, which is what makes a chain climb fastest), and a bar running down to when
 * it runs out (held full while you are in a clash, where the beam keeps it going). Above it, at three,
 * six, ten and fifteen hits, a rank. At its right, how much shorter the chain makes every wait, and AIR for
 * a hit in the air. Broken by a hit, it goes grey, cracks and falls; run out, it rises and
 * fades. Each link a soft pluck of its own ({@code SorcerySounds.COMBO}), higher as the chain grows.
 */
public final class SorceryCombo {

    /** Three by five, a row at a time: the digits (the dummies' numbers are drawn from them too). */
    static final String[] DIGITS = {
            "####.##.##.####", ".#.##..#..#.###", "###..#####..###", "###..####..####", "#.##.####..#..#",
            "####..###..####", "####..####.####", "###..#..#.#..#.", "####.#####.####", "####.####..####"
    };
    /** The HUD's name for each move, by {@code Sorcery.MOVE_}. */
    private static final String[] MOVES = {"bolt", "stun", "jab", "kickback", "launcher", "rising_kick", "sky_kick", "air_bolt",
            "sky_bolt", "smash", "shatter", "counter", "parry", "burst", "spike", "spun_bolt", "beam", "bolt_punch", "firework",
            "blowout", "spun_stun", "backstab", "uppercut", "spin", "spin_180", "spin_270", "spin_360", "lunge", "plunge", "juggle",
            "kinetic_impact", "tk_throw", "tk_hurl", "tk_slam", "tk_crash", "tk_push", "tks_infuse", "tks_detonate", "tks_suspend",
            "tks_batter"};
    /** How many hits each rank takes. */
    private static final int[] RANKS = {3, 6, 10, 15};
    private static final int PIXEL = 2;
    /** The panel beside the hotbar. */
    private static final int PANEL_WIDTH = 104;
    private static final int PANEL_HEIGHT = 34;

    private static final Random RANDOM = Random.create();

    /** A pixel thrown off a broken count. */
    private static final class Spark {
        float x;
        float y;
        float vx;
        float vy;
        float age;
        float life;
        int colour;
    }

    private static final List<Spark> SPARKS = new ArrayList<>();

    private static int chain;
    /** The count shown: kept while a broken or finished chain goes. */
    private static int shown;
    private static float multiplier = 1.0F;
    private static int move = -1;
    /** Whether the last link was a different move from the one before it. */
    private static boolean mixed;
    private static float linkedAt = -1000.0F;
    private static float until;
    private static int window = 50;
    /** 0 going, 1 broken, 2 run out, -1 nothing to show. */
    private static int state = -1;
    private static float endedAt;
    private static int rank;
    private static float rankAt = -1000.0F;
    private static float lastFrame = -1.0F;
    /** Held by a clash, where it does not run out; and bolts going as if swung, after two in a row. */
    private static boolean held;
    private static boolean spun;
    /** How much of each wait the chain leaves (2026-10-21: "the more combo the less cooldown"); whether the last hit was in the air. */
    private static float waits = 1.0F;
    private static boolean aerial;
    /** The last combo made of combos you finished ({@code Combo}'s key), and when: its banner over the panel. */
    @org.jetbrains.annotations.Nullable
    private static String finisher;
    private static float finishedAt = -1000.0F;
    /** Your own colours, as the server last told them with the chain: everyone's, Sorcery or not. */
    static int colour = -1;
    static int accent = -1;

    private SorceryCombo() {
    }

    static void clear() {
        SPARKS.clear();
        colour = -1;
        accent = -1;
        chain = 0;
        shown = 0;
        state = -1;
        move = -1;
        rank = 0;
    }

    /** {@code Sorcery.COMBO}: the chain, as the server says. */
    static void told(int count, float times, byte linked, int left, int length, byte kind, float dealt, boolean inClash,
                     boolean spinning, float waitShare, boolean inAir, int primary, int secondary) {
        float now = SorceryClient.ticks;
        colour = primary;
        accent = secondary;
        held = inClash;
        spun = spinning;
        waits = waitShare;
        aerial = inAir;
        if (kind == Sorcery.CHAIN_HOLD) {
            until = now + left;
            return;
        }
        if (kind == Sorcery.CHAIN_LINK) {
            // Your own big hit, felt (2026-10-22: "more satisfying"): a jolt of the view, harder the longer the chain.
            MinecraftClient client = MinecraftClient.getInstance();
            if (big(linked) && client.player != null) {
                parzival.cataclysm.client.fx.CataclysmScreenShakeClient.addShake(client.player.getEyePos(),
                        0.45F + 0.25F * Math.min(2.0F, times - 1.0F) * 2.0F, 3.0F, 5);
            }
            mixed = chain > 0 && move >= 0 && move != linked;
            if (count <= 1) mixed = false;
            chain = count;
            shown = count;
            multiplier = times;
            move = linked;
            linkedAt = now;
            until = now + left;
            window = Math.max(1, length);
            state = 0;
            int reached = rankOf(count);
            // Its own sound (2026-10-21: "a combo noise, a simple one but not obnoxious"): a soft pluck,
            // a little higher each link; for a rank, two rising notes and a shimmer instead.
            boolean ranked = reached > rank && reached > 0;
            if (ranked) {
                rankAt = now;
                SorceryAudio.personal(SorcerySounds.COMBO_RANK, 0.55F, 0.9F + 0.08F * reached);
            } else if (count >= 2) {
                SorceryAudio.personal(SorcerySounds.COMBO, mixed ? 0.5F : 0.4F, Math.min(1.9F, 0.8F + 0.045F * (count - 2)));
            }
            rank = reached;
            return;
        }
        if (chain >= 2 && state == 0) {
            state = kind == Sorcery.CHAIN_BROKEN ? 1 : 2;
            endedAt = now;
            if (state == 1 && chain >= 3) SorceryAudio.personal(SorcerySounds.COMBO_BREAK, 0.5F, 1.0F);
            if (state == 1) crack();
        } else {
            state = -1;
        }
        chain = 0;
        rank = 0;
        held = false;
        spun = false;
        waits = 1.0F;
        aerial = false;
    }

    /**
     * A combo made of combos finished (2026-10-23): its name in a banner over the panel, big, popping in and
     * shaking, then fading; a chord of the rank's sound, higher, and a jolt of the view.
     */
    static void finished(byte which) {
        String key = parzival.cataclysm.combat.Combo.finisherKey(which);
        if (key == null) return;
        finisher = key;
        finishedAt = SorceryClient.ticks;
        SorceryAudio.personal(SorcerySounds.COMBO_RANK, 0.8F, 1.35F);
        SorceryAudio.personal(SorcerySounds.COMBO_RANK, 0.5F, 1.8F);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            parzival.cataclysm.client.fx.CataclysmScreenShakeClient.addShake(client.player.getEyePos(), 1.1F, 4.0F, 7);
        }
    }

    /** Your main colour on the HUD: as told with the chain, or as seen casting, or Sorcery's violet. */
    static int ownColour(MinecraftClient client) {
        if (colour >= 0) return colour;
        SorceryClient.Seen own = client.player != null ? SorceryClient.SEEN.get(client.player.getId()) : null;
        return own != null ? own.colour : 0xB48CFF;
    }

    static int ownAccent(MinecraftClient client) {
        if (accent >= 0) return accent;
        SorceryClient.Seen own = client.player != null ? SorceryClient.SEEN.get(client.player.getId()) : null;
        return own != null ? own.colour2 : 0xE0C8FF;
    }

    private static int rankOf(int count) {
        int reached = 0;
        for (int i = 0; i < RANKS.length; i++) if (count >= RANKS[i]) reached = i + 1;
        return reached;
    }

    /** Whether a move is one of the big ones, that pop the count harder. */
    private static boolean big(int which) {
        return which == Sorcery.MOVE_KICKBACK || which == Sorcery.MOVE_LAUNCHER || which == Sorcery.MOVE_SKY_KICK
                || which == Sorcery.MOVE_SMASH || which == Sorcery.MOVE_SHATTER || which == Sorcery.MOVE_SKY_BOLT
                || which == Sorcery.MOVE_COUNTER || which == Sorcery.MOVE_BURST || which == Sorcery.MOVE_BOLT_PUNCH
                || which == Sorcery.MOVE_BLOWOUT || which == Sorcery.MOVE_FIREWORK || which == Sorcery.MOVE_SPIN_270
                || which == Sorcery.MOVE_SPIN_360 || which == Sorcery.MOVE_LUNGE || which == Sorcery.MOVE_PLUNGE
                || which == Sorcery.MOVE_KINETIC_IMPACT || which == Sorcery.MOVE_TK_HURL || which == Sorcery.MOVE_TK_SLAM
                || which == Sorcery.MOVE_TK_CRASH || which == Sorcery.MOVE_TKS_DETONATE || which == Sorcery.MOVE_TKS_BATTER
                || which == Sorcery.MOVE_TKS_SUSPEND;
    }

    /** Where the count's digits were last drawn, for the pieces of a broken one to fall from. */
    private static int digitsX;
    private static int digitsY;

    /**
     * The panel, beside the hotbar (2026-10-21: "a combo screen that isn't in the middle of the screen, next
     * to the hotbar, with the cooldown bar, the combo and multiplier, and what combo"): right of it, past the
     * attack indicator (or the off-hand slot, for the left-handed) and Arsenal's back slot when it is drawn, or as
     * far right as the screen allows.
     * A dark band edged in your colour; the count, HITS and the multiplier; the move; the bar running down;
     * the rank and SPIN SHOTS READY over it.
     */
    static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        float time = SorceryClient.ticks + tickDelta;
        float frame = lastFrame < 0.0F ? 0.0F : MathHelper.clamp(time - lastFrame, 0.0F, 3.0F);
        lastFrame = time;
        sparks(context, digitsX, digitsY, frame);
        // Gone quiet without being told (the packet lost to a dimension change): let it go. Held by a
        // clash, it does not run out.
        if (state == 0 && held) until = Math.max(until, time + window);
        if (state == 0 && !held && time > until + 20.0F) {
            state = 2;
            endedAt = time;
        }
        if (state < 0 || shown < 2) return;

        float fade = 1.0F;
        float lift = 0.0F;
        if (state == 1) {
            float t = (time - endedAt) / 20.0F;
            if (t >= 1.0F) {
                state = -1;
                return;
            }
            fade = 1.0F - t;
        } else if (state == 2) {
            float t = (time - endedAt) / 12.0F;
            if (t >= 1.0F) {
                state = -1;
                return;
            }
            fade = 1.0F - t;
            lift = t * 6.0F;
        }

        int colour = ownColour(client);
        int accent = ownAccent(client);
        TextRenderer text = client.textRenderer;
        float since = time - linkedAt;
        int heat = Math.min(rank, 4);
        int digitColour = state == 1 ? 0x8A7070 : mix(colour, 0.12F * heat);

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        boolean offhandRight = client.player.getMainArm() == net.minecraft.util.Arm.LEFT;
        // Past Arsenal's back slot too, when it is drawn there (something on your back).
        int x0 = screenWidth / 2 + 91 + 28 + (offhandRight ? 10 : 0) + (hasBackWeapon(client.player) ? 14 : 0);
        if (x0 + PANEL_WIDTH > screenWidth - 2) x0 = screenWidth - 2 - PANEL_WIDTH;
        int y0 = Math.round(screenHeight - PANEL_HEIGHT - 2 - lift);

        // The band.
        context.fill(x0, y0, x0 + PANEL_WIDTH, y0 + PANEL_HEIGHT, alpha(0x0C0C0C, 0.55F * fade));
        context.fill(x0, y0, x0 + PANEL_WIDTH, y0 + 1, alpha(colour, 0.85F * fade));
        context.fill(x0, y0, x0 + 2, y0 + PANEL_HEIGHT, alpha(colour, 0.85F * fade));

        // The count: popping on each link, the big moves more.
        float pop = state == 0 ? 1.0F + (big(move) ? 0.6F : 0.35F) * (float) Math.exp(-since / 2.5F) : 1.0F;
        String digits = Integer.toString(shown);
        int width = digits.length() * 4 * PIXEL - PIXEL;
        digitsX = x0 + 7;
        digitsY = y0 + 5;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(digitsX + width / 2.0F, digitsY + 2.5F * PIXEL, 0.0F);
        matrices.scale(pop, pop, 1.0F);
        matrices.translate(-width / 2.0F, -2.5F * PIXEL, 0.0F);
        for (int d = 0; d < digits.length(); d++) {
            String glyph = DIGITS[digits.charAt(d) - '0'];
            for (int cell = 0; cell < 15; cell++) {
                if (glyph.charAt(cell) != '#') continue;
                int px = d * 4 * PIXEL + (cell % 3) * PIXEL;
                int py = (cell / 3) * PIXEL;
                pixel(context, px + 1, py + 1, 0x050505, 0.8F * fade);
                int c = digitColour;
                // As it climbs, the accent flickers through it.
                if (state == 0 && heat >= 2 && SorceryVisuals.noise(d * 31 + cell, (int) (time * 0.5F)) < 0.1F * heat) c = accent;
                if (state == 0 && since < 2.0F) c = 0xFFFFFF;
                pixel(context, px, py, c, fade);
            }
        }
        matrices.pop();

        // HITS, and how much harder the next lands.
        float textX = digitsX + width + 6.0F;
        Text hits = Text.translatable("hud.cataclysm.sorcery.hits");
        small(context, text, hits, textX, y0 + 4.0F, 0.6F, alpha(0xD8D8D8, 0.9F * fade));
        Text times = Text.literal("\u00D7" + String.format(Locale.ROOT, "%.2f", multiplier));
        small(context, text, times, textX, y0 + 10.0F, 0.8F, alpha(mix(accent, 0.4F), fade));

        // Right of them: how much shorter the waits are for it, and AIR for a hit in the air.
        if (waits < 0.995F && state == 0) {
            Text shorter = Text.translatable("hud.cataclysm.sorcery.waits", Math.round((1.0F - waits) * 100.0F));
            small(context, text, shorter, x0 + PANEL_WIDTH - 5.0F - text.getWidth(shorter) * 0.6F, y0 + 4.0F, 0.6F,
                    alpha(mix(colour, 0.45F), 0.9F * fade));
        }
        if (aerial && state == 0 && since < 40.0F) {
            Text air = Text.translatable("hud.cataclysm.sorcery.aerial");
            float shownFor = since > 25.0F ? 1.0F - (since - 25.0F) / 15.0F : 1.0F;
            small(context, text, air, x0 + PANEL_WIDTH - 5.0F - text.getWidth(air) * 0.6F, y0 + 11.0F, 0.6F,
                    alpha(0x9FE8FF, shownFor * fade));
        }

        // The move that linked it, sliding in: the accent if it was a different one from the last.
        if (move >= 0 && move < MOVES.length && state != 1) {
            float slide = (1.0F - Math.min(1.0F, since / 3.0F)) * 8.0F;
            float shownFor = since > 30.0F ? Math.max(0.4F, 1.0F - (since - 30.0F) / 20.0F) : 1.0F;
            Text name = Text.translatable("hud.cataclysm.sorcery.move." + MOVES[move]);
            small(context, text, name, x0 + 7.0F + slide, y0 + 18.0F, 0.65F,
                    alpha(mixed ? mix(accent, 0.3F) : 0xF0F0F0, shownFor * fade));
        }

        // The time it has left, running down; full while a clash holds it.
        float left = state == 0 ? MathHelper.clamp((until - time) / window, 0.0F, 1.0F) : 0.0F;
        int barLeft = x0 + 7;
        int barRight = x0 + PANEL_WIDTH - 5;
        int barTop = y0 + PANEL_HEIGHT - 6;
        context.fill(barLeft - 1, barTop - 1, barRight + 1, barTop + 3, alpha(0x050505, 0.8F * fade));
        int filled = Math.round((barRight - barLeft) * left);
        boolean blink = left < 0.25F && !held && ((int) (time * 0.5F)) % 2 == 0;
        context.fill(barLeft, barTop, barLeft + filled, barTop + 2, alpha(blink ? 0xFFFFFF : colour, 0.95F * fade));

        // Over the band: the rank, pulsing, bright as it is reached; and the spin shots, ready.
        if (rank > 0 && state != 1) {
            float fresh = MathHelper.clamp(1.0F - (time - rankAt) / 10.0F, 0.0F, 1.0F);
            float pulse = 0.75F + 0.25F * MathHelper.sin(time * 0.4F);
            Text name = Text.translatable("hud.cataclysm.sorcery.rank." + rank);
            small(context, text, name, x0 + 1.0F, y0 - 8.0F - fresh * 2.0F, 0.7F + 0.3F * fresh,
                    alpha(fresh > 0.0F ? mix(accent, 0.3F + 0.7F * fresh) : mix(accent, 0.25F), pulse * fade));
        }
        // A combo made of combos, just finished: its banner, popping in big and shaking, then fading.
        float banner = time - finishedAt;
        if (finisher != null && banner < 50.0F && state != 1) {
            float in = MathHelper.clamp(banner / 3.0F, 0.0F, 1.0F);
            float out = banner > 35.0F ? 1.0F - (banner - 35.0F) / 15.0F : 1.0F;
            float scale = 1.25F + 0.6F * (1.0F - in) + 0.08F * MathHelper.sin(time * 0.8F) * out;
            float shake = banner < 10.0F ? (10.0F - banner) * 0.15F : 0.0F;
            Text name = Text.translatable("hud.cataclysm.combo.finisher." + finisher);
            float textWidth = text.getWidth(name) * scale;
            float bx = x0 + PANEL_WIDTH / 2.0F - textWidth / 2.0F + (RANDOM.nextFloat() - 0.5F) * shake;
            float by = y0 - 22.0F - (1.0F - in) * 6.0F + (RANDOM.nextFloat() - 0.5F) * shake;
            int flash = banner < 4.0F ? 0xFFFFFF : mix(accent, 0.25F + 0.2F * MathHelper.sin(time * 0.6F));
            small(context, text, name, bx, by, scale, alpha(flash, in * out * fade));
        }
        if (spun && state == 0) {
            float glint = 0.7F + 0.3F * MathHelper.sin(time * 0.9F);
            Text ready = Text.translatable("hud.cataclysm.sorcery.spin_ready");
            small(context, text, ready, x0 + PANEL_WIDTH - text.getWidth(ready) * 0.6F, y0 - 7.0F, 0.6F, alpha(mix(accent, 0.4F), glint * fade));
        }
    }

    /** Whether Arsenal is drawing its back slot beside the hotbar: something is on your back. */
    private static boolean hasBackWeapon(net.minecraft.entity.player.PlayerEntity player) {
        return !parzival.cataclysm.compat.ArsenalBackSlotCompat.backWeapon(player).isEmpty();
    }

    /** Broken: the count's pixels thrown off grey and falling. */
    private static void crack() {
        String digits = Integer.toString(shown);
        for (int d = 0; d < digits.length(); d++) {
            String glyph = DIGITS[digits.charAt(d) - '0'];
            for (int cell = 0; cell < 15; cell++) {
                if (glyph.charAt(cell) != '#' || RANDOM.nextFloat() < 0.4F) continue;
                Spark spark = new Spark();
                spark.x = d * 4 * PIXEL + (cell % 3) * PIXEL;
                spark.y = (cell / 3) * PIXEL;
                spark.vx = (RANDOM.nextFloat() - 0.5F) * 2.4F;
                spark.vy = -0.5F - RANDOM.nextFloat() * 1.5F;
                spark.life = 14.0F + RANDOM.nextFloat() * 10.0F;
                spark.colour = RANDOM.nextInt(3) == 0 ? 0xD05040 : 0x707070;
                SPARKS.add(spark);
            }
        }
    }

    private static void sparks(DrawContext context, int x, int y, float frame) {
        for (Iterator<Spark> it = SPARKS.iterator(); it.hasNext(); ) {
            Spark spark = it.next();
            spark.age += frame;
            if (spark.age >= spark.life) {
                it.remove();
                continue;
            }
            spark.vy += 0.22F * frame;
            spark.vx *= (float) Math.pow(0.92D, frame);
            spark.x += spark.vx * frame;
            spark.y += spark.vy * frame;
            pixel(context, x + Math.round(spark.x), y + Math.round(spark.y), spark.colour, 1.0F - spark.age / spark.life);
        }
    }

    private static void pixel(DrawContext context, int x, int y, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        context.fill(x, y, x + PIXEL, y + PIXEL, alpha(rgb, alpha));
    }

    private static void small(DrawContext context, TextRenderer text, Text line, float x, float y, float scale, int colour) {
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
