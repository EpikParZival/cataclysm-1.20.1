package parzival.cataclysm.character.build.power.telekinesis.client;

import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.telekinesis.Telekinesis;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * Telekinesis felt (2026-11-06: "the telekinesis shouldn't be overly visual, but it should be felt, for the opponent
 * and yourself"): on your own screen, in your view and in your ears, rather than drawn in the world.
 *
 * <ul>
 *   <li><b>Holding</b>: taking hold jolts you, the view narrowing a moment; while you hold, a tremor of strain, worse for
 *       something heavier, the view a little narrowed with the focus of it, and a thin haze of your colour in the
 *       corners of your sight. Hurling, slamming, pushing and flinging back what the barrier caught kick back, the view
 *       punching out.</li>
 *   <li><b>Held</b>: the grab jolts you hard and the view closes in; while you are held a fog of your captor's colour
 *       creeps in round the edges of your sight in pixels, churning, the world trembles and your heart pounds, faster
 *       the longer it goes on, the view throbbing with each beat. Let go, it clears; thrown, the view stretches with
 *       how fast you are flying.</li>
 *   <li>Pushed, or near something going off: a jolt.</li>
 * </ul>
 *
 * <p>The tremors and jolts are {@link CataclysmScreenShakeClient}'s; the view's narrowing and stretching goes through
 * the field of view ({@link #lens}, from {@code AbstractClientPlayerMorphMixin}), as much as the game's own "FOV
 * effects" setting allows.</p>
 */
public final class TelekinesisFeel {

    /** The fog's pixels on the screen, in the HUD's own. */
    private static final int CELL = 8;

    private static int ticks;
    /** Whose telekinesis holds you (-1 nobody), since when; when your heart next beats. */
    private static int holder = -1;
    private static int heldSince;
    private static int nextBeat;
    /** What your own telekinesis holds (-1 nothing). */
    private static int holding = -1;
    /** The fog at the edges of your sight, this tick and last, in whose colour. */
    private static float haze;
    private static float hazeBefore;
    private static int hazeColour = 0xB48CFF;
    /** A kick of the view: narrower below 0, wider above; it dies away. */
    private static float punch;
    /** Until when you may be flying from it, the view stretched with how fast you go. */
    private static int flungUntil = -1;

    private TelekinesisFeel() {
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TelekinesisFeel::tick);
        HudRenderCallback.EVENT.register(TelekinesisFeel::render);
    }

    static void clear() {
        holder = -1;
        holding = -1;
        haze = 0.0F;
        hazeBefore = 0.0F;
        punch = 0.0F;
        flungUntil = -1;
    }

    private static void tick(MinecraftClient client) {
        ticks++;
        hazeBefore = haze;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            clear();
            return;
        }
        if (client.isPaused()) return;
        punch *= 0.75F;

        int by = -1;
        TelekinesisClient.State byState = null;
        for (Map.Entry<Integer, TelekinesisClient.State> entry : TelekinesisClient.STATES.entrySet()) {
            TelekinesisClient.State state = entry.getValue();
            if ((state.flags & Telekinesis.HOLDING) != 0 && state.target == player.getId()) {
                by = entry.getKey();
                byState = state;
                break;
            }
        }
        if (by != holder) {
            if (by >= 0) {
                heldSince = ticks;
                nextBeat = ticks + 4;
            } else {
                // Let go: flying, perhaps.
                flungUntil = ticks + 40;
            }
            holder = by;
        }
        TelekinesisClient.State own = TelekinesisClient.STATES.get(player.getId());
        holding = own != null && (own.flags & Telekinesis.HOLDING) != 0 ? own.target : -1;
        Entity held = holding >= 0 ? client.world.getEntityById(holding) : null;

        float want = 0.0F;
        if (byState != null) {
            want = 1.0F;
            hazeColour = byState.colour;
        } else if (held != null) {
            want = 0.2F;
            hazeColour = own.colour;
        }
        haze += (want - haze) * (want > haze ? 0.2F : 0.07F);

        // Trembling: held, badly; holding, with the strain of it, worse for something heavier.
        if (ticks % 3 == 0) {
            if (holder >= 0) shake(player, 0.16F, 6);
            else if (held != null) shake(player, 0.03F + 0.09F * strain(held), 6);
        }
        // Held: your heart pounding, faster the longer it goes on, the view throbbing with it.
        if (holder >= 0 && ticks >= nextBeat) {
            float on = MathHelper.clamp((ticks - heldSince) / (float) Math.max(1, Telekinesis.config().playerHoldTicks), 0.0F, 1.0F);
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.85F + 0.25F * on, 0.7F));
            nextBeat = ticks + Math.round(MathHelper.lerp(on, 19.0F, 9.0F));
            punch -= 0.02F;
        }
    }

    /** How hard {@code held} is to hold, 0 to 1: its size, as the server weighs it, a player being about a third. */
    private static float strain(Entity held) {
        double volume = held.getWidth() * held.getWidth() * held.getHeight();
        return (float) MathHelper.clamp(volume / 0.65D / 3.0D, 0.1D, 1.0D);
    }

    private static void shake(ClientPlayerEntity player, float strength, int ticks) {
        CataclysmScreenShakeClient.addShake(player.getEyePos(), strength, 4.0F, ticks);
    }

    /** {@link Telekinesis#EVENT}, felt: by whoever's telekinesis it was, and by whoever it was done to. */
    static void event(int id, byte kind, Vec3d at, Vec3d way, int power) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        if (kind == Telekinesis.EVENT_DETONATE) {
            // Felt by everyone near, as an explosion is.
            CataclysmScreenShakeClient.addShake(at, 0.8F + 0.2F * power, 10.0F, 10);
            return;
        }
        if (id == player.getId()) {
            switch (kind) {
                case Telekinesis.EVENT_GRAB -> kick(player, 0.3F, 5, -0.05F);
                case Telekinesis.EVENT_THROW -> kick(player, 0.2F, 4, 0.03F);
                case Telekinesis.EVENT_HURL -> kick(player, 0.55F, 7, 0.09F);
                case Telekinesis.EVENT_SLAM -> kick(player, 0.6F, 7, 0.06F);
                case Telekinesis.EVENT_PUSH -> kick(player, 0.6F, 7, 0.1F);
                case Telekinesis.EVENT_FLING -> kick(player, 0.35F, 5, 0.06F);
                default -> { }
            }
            return;
        }
        Vec3d centre = player.getBoundingBox().getCenter();
        // Done to you: it was where you are, or you are held by whoever did it.
        boolean me = holder == id || centre.squaredDistanceTo(at) < 2.25D;
        switch (kind) {
            case Telekinesis.EVENT_GRAB -> {
                if (me) kick(player, 0.8F, 8, -0.12F);
            }
            case Telekinesis.EVENT_THROW, Telekinesis.EVENT_HURL, Telekinesis.EVENT_SLAM, Telekinesis.EVENT_BATTER -> {
                if (me) {
                    kick(player, kind == Telekinesis.EVENT_THROW ? 0.4F : 0.9F, 8, 0.08F);
                    flungUntil = ticks + 40;
                }
            }
            case Telekinesis.EVENT_ESCAPE -> {
                if (me) kick(player, 0.5F, 6, 0.06F);
            }
            case Telekinesis.EVENT_PUSH -> {
                Vec3d to = centre.subtract(at);
                double distance = to.length();
                Vec3d look = way.lengthSquared() > 1.0E-6D ? way.normalize() : Vec3d.ZERO;
                if (distance < 8.0D && distance > 1.0E-3D && to.multiply(1.0D / distance).dotProduct(look) > 0.5D) {
                    kick(player, 0.8F, 8, 0.1F);
                    flungUntil = ticks + 30;
                }
            }
            default -> { }
        }
    }

    private static void kick(ClientPlayerEntity player, float shake, int ticks, float lens) {
        shake(player, shake, ticks);
        punch += lens;
    }

    /**
     * From {@code AbstractClientPlayerMorphMixin}: what telekinesis does to your field of view, as a multiplier of it,
     * put in before the game scales its own changes by its "FOV effects" setting, so that governs this too. 1 for
     * anyone but you.
     */
    public static float lens(AbstractClientPlayerEntity player) {
        if (player != MinecraftClient.getInstance().player) return 1.0F;
        float lens = 1.0F + punch;
        if (holder >= 0) lens -= 0.08F * haze;
        else if (holding >= 0) lens -= 0.025F;
        if (ticks < flungUntil) lens += (float) MathHelper.clamp((player.getVelocity().length() - 0.6D) * 0.1D, 0.0D, 0.2D);
        return MathHelper.clamp(lens, 0.7F, 1.3F);
    }

    /** The fog at the edges of your sight, in pixels as big as the HUD's, churning slowly. */
    private static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        float strength = MathHelper.lerp(tickDelta, hazeBefore, haze);
        if (strength < 0.01F || client.player == null || client.options.hudHidden) return;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float time = ticks + tickDelta;
        // How far in from the edges it has crept.
        float inner = 1.0F - 0.5F * strength;
        int rgb = darker(hazeColour, 0.35F);
        int flickerStep = (int) (time / 3.0F);
        for (int x = 0; x < width; x += CELL) {
            float dx = ((x + CELL * 0.5F) / width - 0.5F) * 2.0F;
            int i = x / CELL;
            for (int y = 0; y < height; y += CELL) {
                float dy = ((y + CELL * 0.5F) / height - 0.5F) * 2.0F;
                // 0 in the middle; 1 at the corners, and nearly at the edges.
                float edge = 0.55F * MathHelper.sqrt((dx * dx + dy * dy) * 0.5F) + 0.45F * Math.max(Math.abs(dx), Math.abs(dy));
                if (edge <= inner) continue;
                float thick = MathHelper.clamp((edge - inner) / (1.0F - inner), 0.0F, 1.0F);
                thick = thick * thick * (3.0F - 2.0F * thick);
                int j = y / CELL;
                float churn = 0.6F + 0.4F * MathHelper.sin(i * 0.61F + time * 0.09F) * MathHelper.cos(j * 0.83F - time * 0.07F);
                float flicker = 0.85F + 0.15F * hash(i, j, flickerStep);
                float alpha = 0.55F * strength * thick * churn * flicker;
                if (alpha < 0.02F) continue;
                context.fill(x, y, x + CELL, y + CELL, Math.round(MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | rgb);
            }
        }
    }

    /** {@code rgb} taken {@code amount} of the way to black. */
    private static int darker(int rgb, float amount) {
        float keep = 1.0F - amount;
        int r = Math.round((rgb >> 16 & 0xFF) * keep);
        int g = Math.round((rgb >> 8 & 0xFF) * keep);
        int b = Math.round((rgb & 0xFF) * keep);
        return r << 16 | g << 8 | b;
    }

    private static float hash(int a, int b, int c) {
        int h = a * 0x9E3779B9 + b * 0x85EBCA6B + c * 0xC2B2AE35;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / (float) 0xFFFF;
    }
}
