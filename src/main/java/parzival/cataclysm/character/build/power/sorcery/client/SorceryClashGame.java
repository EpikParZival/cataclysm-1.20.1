package parzival.cataclysm.character.build.power.sorcery.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.power.PowerNetworking;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.ClashSeen;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient.Seen;

/**
 * The clash's game, for a player in one (2026-10-20: the swinging marker became circles, after the rhythm
 * game Osu!, then Sorcery's own). Sigils come up round the crosshair, each a disc of pixels in your own
 * colour (a rune at its heart only if your style has sigils, {@code PowerStyle#sigils}: not
 * plainly, since 2026-12-07) and your accent flickering over it, a broken ring of the accent turning
 * as it closes on it, lightning snapping between them as it nears; X as the ring meets the disc strikes.
 * Some close faster than others, and all of them close faster as the clash goes on. Judged here, on the
 * frame the key goes down, where the timing is: perfect, good, just in time, or missed (a press far too
 * early is not counted at all; one left alone is missed). A hit bursts into pixels of your colours; a miss
 * goes grey, cracks and falls. The server only limits how often. A strike shoves the meeting point the way
 * you are looking. Left-click strikes as X does (and in a clash does nothing else: see
 * {@code MinecraftClientSorceryMixin}).
 *
 * <p>Below them, who is closest to losing: a bar split between everyone in it, each their own colour,
 * each as wide as the meeting point is far from them, yours outlined, each dimmer the more that beam is
 * bent, flickering as it buckles. With five in it there is nothing left to strike: it is going to go
 * off, and the bar fills with white (no word for it: 2026-10-21, asked for). With one left in it (the
 * other let go or lost, and the beam is going on into them), nothing.</p>
 *
 * <p>And the tug ({@link #tug}): chevrons running out from the crosshair the way to haul your view, PULL
 * BACK into line when the meeting point is on your side, PULL AWAY out of it when it is on theirs (never
 * down: sideways instead).</p>
 *
 * <p>And a white flash over the whole screen when the beams first lock, when you are thrown into one, and
 * when one goes off near you.</p>
 *
 * <h2>By ear (2026-10-21)</h2>
 * <p>"A sound cue so you can time your hits perfectly without having to look": every sigil counts itself in,
 * two soft ticks a beat apart and a bell on its moment, a little higher for each one, so the third note is the
 * press. The beat is a third of its ring's closing, between four and eight ticks.</p>
 */
public final class SorceryClashGame {

    /**
     * How far either side of a sigil's moment a press still counts, in ticks: perfect, good, just in time.
     * Earlier than {@link #EARLY}, a press is not for it at all.
     */
    private static final float PERFECT = 1.1F;
    private static final float GOOD = 2.2F;
    private static final float OK = 3.4F;
    private static final float EARLY = 5.0F;
    /** The size of a sigil's pixels and its radius in them, in the HUD's pixels; how long a judged one lasts. */
    private static final int PIXEL = 2;
    private static final float RADIUS = 6.0F;
    private static final float GONE_TICKS = 10.0F;

    private static final String[] WORDS = {"hud.cataclysm.sorcery.perfect", "hud.cataclysm.sorcery.good",
            "hud.cataclysm.sorcery.ok", "hud.cataclysm.sorcery.miss"};

    /** The runes at the sigils' hearts, five by five, one for each of the four that come round in turn. */
    private static final String[][] RUNES = {
            {"..#..", ".###.", "#.#.#", "..#..", "..#.."},
            {"..#..", ".#.#.", "#...#", ".#.#.", "..#.."},
            {"#.#.#", ".###.", "..#..", "..#..", "..#.."},
            {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"},
    };

    private static final Random RANDOM = Random.create();

    private static final class Sigil {
        int x;
        int y;
        float spawn;
        float hit;
        float approach;
        int rune;
        int seed;
        /** -1 until judged: 0 perfect, 1 good, 2 just in time, 3 missed. */
        int result = -1;
        float judged;
        /** Which of its count-in's three notes have been heard. */
        int cued;
    }

    /** A pixel thrown off a struck sigil: where, how fast, how long, what colour, whether it falls. */
    private static final class Spark {
        float x;
        float y;
        float vx;
        float vy;
        float age;
        float life;
        int colour;
        boolean falls;
    }

    private static final List<Sigil> SIGILS = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static int clashId = -1;
    private static float nextSpawn;
    private static int number;
    private static float lastX;
    private static float lastY = -60.0F;
    private static float lastFrame = -1.0F;
    private static boolean keyDown;
    private static boolean clickDown;
    private static int combo;

    /** The white over everything: how strong, from when, for how long. */
    private static float flash;
    private static float flashAt = -1000.0F;
    private static float flashLength = 1.0F;

    private SorceryClashGame() {
    }

    static void clear() {
        SIGILS.clear();
        SPARKS.clear();
        clashId = -1;
        combo = 0;
        flash = 0.0F;
    }

    /** {@code line} centred at ({@code x}, {@code y}) on a faint dark band, so it reads against the light. */
    private static void backed(DrawContext context, TextRenderer text, Text line, float x, float y, float scale, int colour) {
        if ((colour >>> 24) < 8) return;
        float half = text.getWidth(line) * scale * 0.5F + 4.0F;
        float alpha = (colour >>> 24) / 255.0F;
        context.fill(Math.round(x - half), Math.round(y - 2.0F), Math.round(x + half), Math.round(y + 9.0F * scale + 1.0F),
                alpha(0x080808, 0.45F * alpha));
        centred(context, text, line, x, y, scale, colour);
    }

    /** A white flash over the screen, fading over {@code ticks}; a weaker one does not cut a stronger one short. */
    static void flash(float strength, float ticks) {
        float now = SorceryClient.ticks;
        if (strength < flashLeft(now)) return;
        flash = MathHelper.clamp(strength, 0.0F, 1.0F);
        flashAt = now;
        flashLength = Math.max(1.0F, ticks);
    }

    private static float flashLeft(float time) {
        float age = (time - flashAt) / flashLength;
        if (age >= 1.0F || age < 0.0F) return 0.0F;
        return flash * (1.0F - age) * (1.0F - age);
    }

    static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        float time = SorceryClient.ticks + tickDelta;
        float frame = lastFrame < 0.0F ? 0.0F : MathHelper.clamp(time - lastFrame, 0.0F, 3.0F);
        lastFrame = time;
        // X, or left-click (2026-10-21, asked for), each a strike as it goes down.
        boolean down = PowerKeybindHandler.primary() != null && PowerKeybindHandler.primary().isPressed()
                && client.currentScreen == null;
        boolean clicked = client.options.attackKey.isPressed() && client.currentScreen == null;
        ClashSeen clash = SorceryClient.ownClash(client);
        Seen own = client.player == null ? null : SorceryClient.SEEN.get(client.player.getId());
        int middleX = context.getScaledWindowWidth() / 2;
        int middleY = context.getScaledWindowHeight() / 2;
        if (own != null && (own.flags & parzival.cataclysm.character.build.power.sorcery.Sorcery.RIPOSTE) != 0) {
            // A parry's answer owed: what answers it, pulsing under the crosshair while there is time.
            Text blast = PowerKeybindHandler.primary() != null ? PowerKeybindHandler.primary().getBoundKeyLocalizedText() : Text.literal("X");
            Text stun = PowerKeybindHandler.secondary() != null ? PowerKeybindHandler.secondary().getBoundKeyLocalizedText() : Text.literal("Z");
            float pulse = 0.7F + 0.3F * MathHelper.sin(time * 1.6F);
            centred(context, client.textRenderer, Text.translatable("hud.cataclysm.sorcery.answer", blast, stun), middleX, middleY + 18.0F,
                    0.9F, alpha(mix(own.colour, 0.5F), pulse));
        }
        if (clash == null || own == null || clash.members.length < 2) {
            SIGILS.clear();
            clashId = -1;
            combo = 0;
            keyDown = down;
            clickDown = clicked;
            sparks(context, middleX, middleY, frame);
            drawFlash(context, time);
            return;
        }
        if (clash.id != clashId) {
            SIGILS.clear();
            clashId = clash.id;
            nextSpawn = time + 16.0F;
            number = 0;
            combo = 0;
        }
        boolean overloaded = clash.overload >= 0;

        if (!overloaded) {
            if (time - nextSpawn > 20.0F) nextSpawn = time;
            while (time >= nextSpawn) spawn(clash, nextSpawn);
            if ((down && !keyDown) || (clicked && !clickDown)) judge(own, time);
        } else {
            SIGILS.removeIf(sigil -> sigil.result < 0);
        }
        keyDown = down;
        clickDown = clicked;
        for (Sigil sigil : SIGILS) {
            if (sigil.result < 0 && time > sigil.hit + OK) settle(own, sigil, 3, time);
            if (sigil.result < 0) countIn(sigil, time);
        }
        SIGILS.removeIf(sigil -> sigil.result >= 0 && time - sigil.judged > GONE_TICKS);

        TextRenderer text = client.textRenderer;
        boolean runes = SorceryVisuals.style(client.player.getId()).sigils();
        // Newest underneath: the next one to strike is always on top.
        for (int i = SIGILS.size() - 1; i >= 0; i--) {
            drawSigil(context, text, SIGILS.get(i), middleX, middleY, own, time, runes);
        }
        sparks(context, middleX, middleY, frame);
        standing(context, text, client, clash, own, middleX, middleY, time);
        tug(context, text, client, clash, own, middleX, middleY, time);
        drawFlash(context, time);
    }

    /**
     * The tug (see {@code Sorcery.step}), shown: which way to haul your view, as chevrons running out from
     * the crosshair. With the meeting point on your side, back the other way from wherever it has been
     * dragged out of line, more urgent the more your beam is bent; on theirs, out the way it already leans,
     * to bend theirs more. With a word under the bar while it matters.
     */
    private static void tug(DrawContext context, TextRenderer text, MinecraftClient client, ClashSeen clash, Seen own,
                            int middleX, int middleY, float time) {
        if (client.player == null || client.world == null || clash.overload >= 0 || clash.members.length < 2) return;
        Vec3d point = clash.shown();
        Vec3d mine = Sorcery.handOf(client.player);
        Vec3d centre = mine;
        int count = 1;
        double theirs = 0.0D;
        for (int id : clash.members) {
            if (id == client.player.getId() || !(client.world.getEntityById(id) instanceof LivingEntity other)) continue;
            Vec3d hand = Sorcery.handOf(other);
            centre = centre.add(hand);
            theirs += hand.distanceTo(point);
            count++;
        }
        if (count < 2) return;
        centre = centre.multiply(1.0D / count);
        theirs /= count - 1;
        Vec3d axis = centre.subtract(mine);
        if (axis.lengthSquared() < 1.0E-4D) return;
        axis = axis.normalize();
        Vec3d out = point.subtract(mine);
        double along = out.dotProduct(axis);
        Vec3d aside = out.subtract(axis.multiply(along));
        float bend = (float) Math.toDegrees(Math.atan2(aside.length(), Math.max(0.01D, along)));
        // In the middle, bent or not, the beams give way alike: nothing to pull for yet.
        double reach = out.length();
        if (Math.abs(reach - theirs) < 0.06D * (reach + theirs)) return;
        boolean losing = reach < theirs;

        Vec3d way;
        float urgency;
        if (losing) {
            if (bend < 1.5F) return;
            way = aside.negate();
            urgency = MathHelper.clamp(bend / 12.0F, 0.0F, 1.0F);
        } else {
            Vec3d look = client.player.getRotationVec(1.0F);
            Vec3d leaning = look.subtract(axis.multiply(look.dotProduct(axis)));
            way = aside.lengthSquared() > 0.01D ? aside : leaning;
            if (way.lengthSquared() < 1.0E-5D) way = axis.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
            urgency = MathHelper.clamp(0.35F + bend / 20.0F, 0.0F, 1.0F);
        }
        Camera camera = client.gameRenderer.getCamera();
        Vector3f up = camera.getVerticalPlane();
        Vector3f left = camera.getDiagonalPlane();
        double sx = -(way.x * left.x() + way.y * left.y() + way.z * left.z());
        double sy = -(way.x * up.x() + way.y * up.y() + way.z * up.z());
        // Pulling away, never down (2026-10-21, asked for): out of line downward is into the ground; sideways
        // instead, the way it leans. Pulling back may be any way.
        if (!losing && sy > 0.0D) {
            sy = 0.0D;
            if (Math.abs(sx) < 1.0E-3D) sx = 1.0D;
        }
        double length = Math.sqrt(sx * sx + sy * sy);
        if (length < 1.0E-4D) return;
        sx /= length;
        sy /= length;

        // Whether your view is turning the way to pull right now (2026-10-21: hauling the view "only seems to
        // do not much"): the chevrons light up white and run faster while it is.
        float yaw = client.player.getYaw();
        float pitch = client.player.getPitch();
        float dYaw = MathHelper.wrapDegrees(yaw - lastYaw);
        float dPitch = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        float moved = MathHelper.sqrt(dYaw * dYaw + dPitch * dPitch);
        float turningTheWay = moved > 0.05F ? (float) ((dYaw * sx + dPitch * sy) / moved) : 0.0F;
        pulling = MathHelper.lerp(0.25F, pulling, turningTheWay > 0.5F ? Math.min(1.0F, moved / 3.0F + 0.4F) : 0.0F);

        // Four chevrons, running outward along the way to pull, the leading one brightest, and bigger than
        // they were. Red to pull back; your own colour (not your accent, which can be white in all that light)
        // to pull away; white while you are pulling.
        int colour = losing ? 0xFF3A2A : mix(own.colour, 0.15F);
        int lit = mixRgb(colour, 0xFFFFFF, pulling);
        float run = (time * (0.12F + 0.2F * pulling)) % 1.0F;
        for (int k = 0; k < 4; k++) {
            float at = 30.0F + (k + run) * 10.0F;
            float alpha = Math.min(1.0F, 0.35F + urgency + pulling) * (0.35F + 0.65F * (k + run) / 4.0F)
                    * (losing ? 0.8F + 0.2F * MathHelper.sin(time * 1.2F) : 0.9F);
            chevron(context, middleX + (float) sx * at, middleY + (float) sy * at, (float) sx, (float) sy, lit, alpha, 3);
        }
        if (urgency > 0.3F) {
            // Above the bar (2026-10-21, asked for).
            Text word = Text.translatable(losing ? "hud.cataclysm.sorcery.pull_back" : "hud.cataclysm.sorcery.pull_away");
            backed(context, text, word, middleX, middleY + 96 - 16.0F, 0.9F, alpha(mix(lit, 0.25F), Math.min(1.0F, 0.4F + urgency)));
        }
    }

    /** The view as last seen by the tug, and how much it has been turning the way to pull. */
    private static float lastYaw;
    private static float lastPitch;
    private static float pulling;

    /** {@code from} towards {@code to} by {@code amount}, channel by channel. */
    private static int mixRgb(int from, int to, float amount) {
        float t = MathHelper.clamp(amount, 0.0F, 1.0F);
        int r = Math.round(MathHelper.lerp(t, from >> 16 & 0xFF, to >> 16 & 0xFF));
        int g = Math.round(MathHelper.lerp(t, from >> 8 & 0xFF, to >> 8 & 0xFF));
        int b = Math.round(MathHelper.lerp(t, from & 0xFF, to & 0xFF));
        return r << 16 | g << 8 | b;
    }

    /** A chevron of pixels {@code size} across at ({@code x}, {@code y}) pointing along ({@code dx}, {@code dy}). */
    private static void chevron(DrawContext context, float x, float y, float dx, float dy, int colour, float alpha, int size) {
        // Across the way it points.
        float ax = -dy;
        float ay = dx;
        float spread = size * 0.75F;
        // A dark edge first, a pixel out all round, so it stands out against the light behind it.
        for (int i = -4; i <= 4; i++) {
            float back = Math.abs(i) * spread * 0.85F;
            int px = Math.round((x + ax * i * spread - dx * back) / size) * size;
            int py = Math.round((y + ay * i * spread - dy * back) / size) * size;
            context.fill(px - 1, py - 1, px + size + 1, py + size + 1, alpha(0x080808, alpha * 0.75F));
        }
        for (int i = -4; i <= 4; i++) {
            float back = Math.abs(i) * spread * 0.85F;
            int px = Math.round((x + ax * i * spread - dx * back) / size) * size;
            int py = Math.round((y + ay * i * spread - dy * back) / size) * size;
            pixel(context, px, py, size, i == 0 ? mix(colour, 0.6F) : colour, alpha);
        }
    }

    /** How long a ring takes to close at first, and at its fastest, in ticks; and how many ticks faster each second. */
    private static final float SLOWEST = 26.0F;
    private static final float FASTEST = 10.0F;
    private static final float QUICKENING = 0.75F;

    /**
     * How far the rings have sped up {@code time} into a clash, 0 at the start to 1 at their fastest, about
     * twenty seconds in (2026-10-21: "scale up in speed faster"; it took a minute). The score follows it
     * ({@link SorceryAudio}).
     */
    static float pace(ClashSeen clash, float time) {
        float seconds = Math.max(0.0F, (time - clash.firstSeen) / 20.0F);
        return MathHelper.clamp(seconds * QUICKENING / (SLOWEST - FASTEST), 0.0F, 1.0F);
    }

    /**
     * The next sigil: how fast its ring closes (from 1.3 s at first to half a second about twenty seconds in,
     * each a little faster or slower than that), where (round the crosshair, never on it, a jump from the
     * last), and when the one after it comes: most of the way through this one, so seldom more than two are
     * up.
     */
    private static void spawn(ClashSeen clash, float at) {
        float base = MathHelper.lerp(pace(clash, at), SLOWEST, FASTEST);
        float approach = base * (0.7F + RANDOM.nextFloat() * 0.6F);
        Sigil sigil = new Sigil();
        sigil.spawn = at;
        sigil.approach = approach;
        sigil.hit = at + approach;
        sigil.rune = number++ % RUNES.length;
        sigil.seed = RANDOM.nextInt(1 << 20);
        float x = 0.0F;
        float y = 0.0F;
        for (int tries = 0; tries < 8; tries++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU;
            double reach = 46.0D + RANDOM.nextDouble() * 34.0D;
            x = (float) (Math.cos(angle) * reach);
            y = (float) (Math.sin(angle) * reach * 0.72D);
            if (Math.hypot(x - lastX, y - lastY) >= 36.0D) break;
        }
        // On the pixel grid, so it stays sharp.
        sigil.x = Math.round(x / PIXEL) * PIXEL;
        sigil.y = Math.round(y / PIXEL) * PIXEL;
        lastX = x;
        lastY = y;
        SIGILS.add(sigil);
        nextSpawn = at + Math.max(8.0F, approach * (0.8F + RANDOM.nextFloat() * 0.3F));
    }

    /** A sigil's count-in: a tick two beats before its moment, another one beat before, a bell on it. */
    private static void countIn(Sigil sigil, float time) {
        float beat = MathHelper.clamp(sigil.approach / 3.0F, 4.0F, 8.0F);
        float pitch = 1.0F + 0.06F * (sigil.rune % 4);
        for (int note = 0; note < 3; note++) {
            if ((sigil.cued & (1 << note)) != 0) continue;
            float at = sigil.hit - (2 - note) * beat;
            if (time < at) continue;
            sigil.cued |= 1 << note;
            // A note gone by long since (the sigil came up late) is not played late.
            if (time - at > 2.0F) continue;
            if (note < 2) {
                SorceryAudio.personal(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 0.45F, pitch + 0.3F * note);
            } else {
                SorceryAudio.personal(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 0.55F, pitch + 0.5F);
            }
        }
    }

    /** X went down: it is for the next sigil due, judged by how far off its moment it is. */
    private static void judge(Seen own, float time) {
        Sigil next = null;
        for (Sigil sigil : SIGILS) {
            if (sigil.result < 0 && (next == null || sigil.hit < next.hit)) next = sigil;
        }
        if (next == null) return;
        float off = time - next.hit;
        if (off < -EARLY) return;
        float away = Math.abs(off);
        settle(own, next, away <= PERFECT ? 0 : away <= GOOD ? 1 : away <= OK ? 2 : 3, time);
    }

    /** A sigil judged: told to the server, heard, and burst (or cracked and dropped). */
    private static void settle(Seen own, Sigil sigil, int result, float time) {
        sigil.result = result;
        sigil.judged = time;
        combo = result == 3 ? 0 : combo + 1;
        PowerKeybindHandler.send(PowerNetworking.BUTTON_STRIKE, result);
        SorceryAudio.hit(result, combo);
        int count = result == 0 ? 22 : result == 1 ? 14 : result == 2 ? 8 : 16;
        for (int i = 0; i < count; i++) {
            Spark spark = new Spark();
            double angle = RANDOM.nextDouble() * MathHelper.TAU;
            float speed = result == 3 ? 0.3F + RANDOM.nextFloat() * 0.5F : 1.2F + RANDOM.nextFloat() * (result == 0 ? 2.6F : 1.6F);
            float start = result == 3 ? RANDOM.nextFloat() * RADIUS * PIXEL : RADIUS * PIXEL * 0.8F;
            spark.x = sigil.x + (float) Math.cos(angle) * start;
            spark.y = sigil.y + (float) Math.sin(angle) * start;
            spark.vx = (float) Math.cos(angle) * speed;
            spark.vy = (float) Math.sin(angle) * speed;
            spark.life = 8.0F + RANDOM.nextFloat() * 8.0F;
            spark.falls = result == 3;
            spark.colour = result == 3 ? 0x707070 : i % 3 == 0 ? 0xFFFFFF : i % 3 == 1 ? own.colour : own.colour2;
            SPARKS.add(spark);
        }
    }

    private static void drawSigil(DrawContext context, TextRenderer text, Sigil sigil, int middleX, int middleY, Seen own,
                                  float time, boolean runes) {
        int cx = middleX + sigil.x;
        int cy = middleY + sigil.y;
        int colour = own.colour;
        int accent = own.colour2;
        if (sigil.result < 0) {
            float into = MathHelper.clamp((time - sigil.spawn) / sigil.approach, 0.0F, 1.2F);
            float alpha = MathHelper.clamp(into / 0.3F, 0.0F, 1.0F);
            // Late, it blinks: it has to be now.
            if (into > 1.0F) alpha *= 0.55F + 0.45F * MathHelper.sin(time * 3.0F);
            disc(context, cx, cy, RADIUS, colour, accent, alpha, sigil.seed, time, 1.0F);
            if (runes) rune(context, cx, cy, sigil.rune, alpha);
            float ring = MathHelper.lerp(Math.min(1.0F, into), RADIUS * 3.0F, RADIUS + 1.0F);
            brokenRing(context, cx, cy, ring, mix(accent, 0.3F), alpha * 0.95F, time * 0.09F + sigil.seed, 3);
            // As it closes, lightning snaps from the ring to the disc.
            int roll = (int) time;
            if (into > 0.45F && noise(sigil.seed, roll) < 0.35F + 0.4F * into) {
                double angle = noise(sigil.seed + 7, roll) * MathHelper.TAU;
                lightning(context, cx, cy, angle, ring, RADIUS, mix(accent, 0.5F), alpha, sigil.seed + roll);
            }
            return;
        }
        float since = MathHelper.clamp((time - sigil.judged) / GONE_TICKS, 0.0F, 1.0F);
        float left = 1.0F - since;
        if (sigil.result < 3) {
            int judged = sigil.result == 0 ? mix(accent, 0.5F) : sigil.result == 1 ? colour : 0xB8B0A0;
            pixelRing(context, cx, cy, RADIUS + 1.0F + since * RADIUS * 1.4F, judged, left * left);
            if (sigil.result == 0) pixelRing(context, cx, cy, RADIUS + since * RADIUS * 0.8F, 0xFFFFFF, left * left * 0.8F);
            disc(context, cx, cy, RADIUS * (1.0F - 0.5F * since), colour, accent, left * 0.9F, sigil.seed, time, 1.0F + since);
        } else {
            disc(context, cx, cy + Math.round(since * 6.0F), RADIUS, 0x5A5A5A, 0x2A2A2A, left * 0.7F, sigil.seed, time, 0.0F);
        }
        Text word = Text.translatable(WORDS[sigil.result]);
        int wordColour = sigil.result == 0 ? mix(accent, 0.55F) : sigil.result == 1 ? mix(colour, 0.35F)
                : sigil.result == 2 ? 0xC8C0A8 : 0xD05040;
        centred(context, text, word, cx, cy - RADIUS * PIXEL - 10.0F - since * 6.0F, sigil.result == 0 ? 1.15F : 0.9F,
                alpha(wordColour, left));
    }

    /**
     * A disc of pixels: the colour, its rim lighter, a darker heart for the rune, and pixels of the accent
     * flashing on and off over it, each in its own time ({@code flicker} how much).
     */
    private static void disc(DrawContext context, int cx, int cy, float radius, int colour, int accent, float alpha,
                             int seed, float time, float flicker) {
        if (alpha <= 0.01F) return;
        int reach = MathHelper.ceil(radius);
        int rim = mix(colour, 0.45F);
        int heart = darken(colour, 0.55F);
        for (int i = -reach; i < reach; i++) {
            for (int j = -reach; j < reach; j++) {
                float d = MathHelper.sqrt((i + 0.5F) * (i + 0.5F) + (j + 0.5F) * (j + 0.5F));
                if (d > radius) continue;
                int c;
                float a;
                if (d > radius - 1.0F) {
                    c = rim;
                    a = alpha;
                } else if (d < radius * 0.45F) {
                    c = heart;
                    a = alpha * 0.95F;
                } else {
                    c = colour;
                    a = alpha * 0.8F;
                }
                if (flicker > 0.0F && d >= radius * 0.45F && sparkle(seed * 131 + (i + 16) * 37 + j, time, 1.0F / 7.0F, 0.18F) > 0.4F) {
                    c = accent;
                    a = alpha;
                }
                pixel(context, cx + i * PIXEL, cy + j * PIXEL, PIXEL, c, a);
            }
        }
    }

    /** The rune at a sigil's heart, in single HUD pixels, centred. */
    private static void rune(DrawContext context, int cx, int cy, int which, float alpha) {
        String[] rows = RUNES[which];
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                if (rows[r].charAt(c) == '#') pixel(context, cx - 2 + c, cy - 2 + r, 1, 0xFFFFFF, alpha);
            }
        }
    }

    /** A ring of pixels {@code radius} pixels out, broken into {@code arcs} arcs, turned {@code angle}. */
    private static void brokenRing(DrawContext context, int cx, int cy, float radius, int colour, float alpha, float angle, int arcs) {
        if (alpha <= 0.01F) return;
        int reach = MathHelper.ceil(radius) + 1;
        for (int i = -reach; i < reach; i++) {
            for (int j = -reach; j < reach; j++) {
                float x = i + 0.5F;
                float y = j + 0.5F;
                if (Math.abs(MathHelper.sqrt(x * x + y * y) - radius) >= 0.55F) continue;
                float around = (float) (MathHelper.atan2(y, x) + angle) * arcs / MathHelper.TAU;
                float within = around - MathHelper.floor(around);
                if (within > 0.6F) continue;
                // The arcs' leading ends burn brighter.
                pixel(context, cx + i * PIXEL, cy + j * PIXEL, PIXEL, within > 0.5F ? 0xFFFFFF : colour, alpha);
            }
        }
    }

    /** A whole ring of pixels, for a hit going off. */
    private static void pixelRing(DrawContext context, int cx, int cy, float radius, int colour, float alpha) {
        brokenRing(context, cx, cy, radius, colour, alpha, 0.0F, 1);
        brokenRing(context, cx, cy, radius, colour, alpha, MathHelper.PI, 1);
    }

    /** A jag of lightning in pixels from the ring at {@code angle} in to the disc's edge. */
    private static void lightning(DrawContext context, int cx, int cy, double angle, float from, float to, int colour,
                                  float alpha, int seed) {
        float x0 = (float) Math.cos(angle) * from;
        float y0 = (float) Math.sin(angle) * from;
        float x1 = (float) Math.cos(angle) * to;
        float y1 = (float) Math.sin(angle) * to;
        float px = x0;
        float py = y0;
        for (int k = 1; k <= 3; k++) {
            float t = k / 3.0F;
            float nx = MathHelper.lerp(t, x0, x1) + (k < 3 ? (noise(seed, k) - 0.5F) * 3.0F : 0.0F);
            float ny = MathHelper.lerp(t, y0, y1) + (k < 3 ? (noise(seed, k + 9) - 0.5F) * 3.0F : 0.0F);
            int steps = Math.max(1, Math.round(Math.max(Math.abs(nx - px), Math.abs(ny - py))));
            for (int s = 0; s <= steps; s++) {
                float u = s / (float) steps;
                pixel(context, cx + Math.round(MathHelper.lerp(u, px, nx)) * PIXEL, cy + Math.round(MathHelper.lerp(u, py, ny)) * PIXEL,
                        PIXEL, s == steps ? 0xFFFFFF : colour, alpha);
            }
            px = nx;
            py = ny;
        }
    }

    /** The pixels thrown off struck sigils: flying out, slowing, the grey ones of a miss falling. */
    private static void sparks(DrawContext context, int middleX, int middleY, float frame) {
        for (Iterator<Spark> it = SPARKS.iterator(); it.hasNext(); ) {
            Spark spark = it.next();
            spark.age += frame;
            if (spark.age >= spark.life) {
                it.remove();
                continue;
            }
            float drag = (float) Math.pow(0.88D, frame);
            spark.vx *= drag;
            spark.vy *= drag;
            if (spark.falls) spark.vy += 0.25F * frame;
            spark.x += spark.vx * frame;
            spark.y += spark.vy * frame;
            float left = 1.0F - spark.age / spark.life;
            pixel(context, middleX + Math.round(spark.x / PIXEL) * PIXEL, middleY + Math.round(spark.y / PIXEL) * PIXEL, PIXEL,
                    spark.colour, left);
        }
    }

    /**
     * Who is closest to losing: a bar split between everyone in it, each as wide as the meeting point is far
     * from them, yours outlined; your keys under it, and your run of strikes. With five in it, a warning
     * instead, and the bar filling with white as it swells.
     */
    private static void standing(DrawContext context, TextRenderer text, MinecraftClient client, ClashSeen clash, Seen own,
                                 int middleX, int middleY, float time) {
        int width = 160;
        int top = middleY + 96;
        int left = middleX - width / 2;
        int count = clash.members.length;
        float[] far = new float[count];
        float total = 0.0F;
        for (int i = 0; i < count; i++) {
            Entity member = client.world == null ? null : client.world.getEntityById(clash.members[i]);
            far[i] = member == null ? 1.0F : (float) Math.max(0.2D, member.getEyePos().distanceTo(clash.point));
            total += far[i];
        }
        context.fill(left - 2, top - 2, left + width + 2, top + 7, 0xC0101010);
        float x = left;
        for (int i = 0; i < count; i++) {
            Seen seen = SorceryClient.SEEN.get(clash.members[i]);
            // Each beam as strong as it is pushing: a bent one dims, and flickers as it buckles.
            float strength = i < clash.strengths.length ? clash.strengths[i] : 1.0F;
            float lit = 0.45F + 0.55F * strength;
            if (strength < 0.5F && noise(clash.members[i], (int) (time * 0.7F)) < 0.4F) lit *= 0.6F;
            int colour = 0xFF000000 | darken(seen != null ? seen.colour : 0xFFFFFF, lit);
            float span = width * far[i] / Math.max(0.01F, total);
            int from = Math.round(x);
            int to = Math.round(x + span);
            context.fill(from, top, to, top + 5, colour);
            if (client.player != null && clash.members[i] == client.player.getId()) {
                context.fill(from, top - 2, to, top - 1, 0xFFFFFFFF);
                context.fill(from, top + 6, to, top + 7, 0xFFFFFFFF);
            }
            if (i > 0) context.fill(from - 1, top - 1, from + 1, top + 6, 0xFF101010);
            x += span;
        }

        if (clash.overload >= 0) {
            float swelled = clash.overloaded(0.0F);
            context.fill(left, top, left + Math.round(width * swelled), top + 5, alpha(0xFFFFFF, 0.5F + 0.5F * MathHelper.sin(time * 1.5F)));
            return;
        }

        Text strike = PowerKeybindHandler.primary() != null ? PowerKeybindHandler.primary().getBoundKeyLocalizedText() : Text.literal("X");
        Text leave = PowerKeybindHandler.secondary() != null ? PowerKeybindHandler.secondary().getBoundKeyLocalizedText() : Text.literal("Z");
        centred(context, text, Text.translatable("hud.cataclysm.sorcery.keys", strike, leave), middleX, top + 11.0F, 0.75F, 0xA0E0E0E0);
        if (combo >= 2) {
            context.drawTextWithShadow(text, Text.literal(combo + "x"), left + width + 6, top - 2, alpha(mix(own.colour2, 0.5F), 0.9F));
        }
    }

    private static void drawFlash(DrawContext context, float time) {
        float left = flashLeft(time);
        if (left <= 0.004F) return;
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(), alpha(0xFFFFFF, left));
    }

    private static void pixel(DrawContext context, int x, int y, int size, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        context.fill(x, y, x + size, y + size, alpha(rgb, alpha));
    }

    private static void centred(DrawContext context, TextRenderer text, Text line, float x, float y, float scale, int colour) {
        if ((colour >>> 24) < 8) return;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0.0F);
        matrices.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(text, line, -text.getWidth(line) / 2, 0, colour);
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

    private static int darken(int rgb, float keep) {
        return Math.round((rgb >> 16 & 0xFF) * keep) << 16 | Math.round((rgb >> 8 & 0xFF) * keep) << 8 | Math.round((rgb & 0xFF) * keep);
    }

    private static int alpha(int rgb, float alpha) {
        return Math.round(MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | (rgb & 0xFFFFFF);
    }

    private static float noise(int a, int b) {
        return SorceryVisuals.noise(a, b);
    }

    /** A pixel's soft flash: dark most of the time, now and then fading up and back down. */
    private static float sparkle(int cell, float time, float rate, float chance) {
        float cycles = time * rate + noise(cell, 0x5EED);
        int cycle = MathHelper.floor(cycles);
        if (noise(cell, cycle) > chance) return 0.0F;
        float glow = MathHelper.sin((cycles - cycle) * MathHelper.PI);
        return glow * glow;
    }
}
