package parzival.cataclysm.character.build.power.sorcery.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.spell_engine.client.gui.HudRenderHelper;
import net.spell_engine.client.util.Rect;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.combat.Combo;

/**
 * Every wait you are under, listed on the HUD (2026-10-21: "a list of every active cooldown, so when your
 * shield breaks, or until you can parry again, or your attacks"): to the left of the spell slot, wherever
 * Spell Engine's HUD settings put it (left of the hotbar and the off-hand slot when it has not been drawn,
 * or is over the hotbar), stacked up from its bottom. Each a dark band with the wait's name, the seconds left, and a bar in your
 * colour filling as it comes back; done, it says READY in white for a moment and goes. The server tells
 * them as they start ({@link Sorcery#COOLDOWNS}); they run down here.
 */
public final class SorceryCooldowns {

    /** The HUD's name for each wait, by {@code Sorcery.WAIT_}, then by {@code Combo.WAIT_}. */
    private static final String[] NAMES = {"bolt", "stun", "parry", "shield", "smash", "launcher", "kickback", "kick", "burnout",
            "kickback", "uppercut", "parry"};
    private static final int ROW_HEIGHT = 10;
    private static final int WIDTH = 74;
    private static final float READY_TICKS = 10.0F;

    /** When each wait ends and how long it was, client ticks; an end of 0 for none. Sorcery's, then Combo's. */
    private static final float[] ENDS = new float[Sorcery.WAITS + Combo.WAITS];
    private static final float[] LENGTHS = new float[Sorcery.WAITS + Combo.WAITS];

    private SorceryCooldowns() {
    }

    static void clear() {
        java.util.Arrays.fill(ENDS, 0.0F);
    }

    /** {@code Sorcery.COOLDOWNS}: Sorcery's waits running now, and only those. */
    static void told(int[] ids, int[] left, int[] lengths) {
        told(ids, left, lengths, 0, Sorcery.WAITS);
    }

    /** {@code Combo.COOLDOWNS}: the regular moves' waits running now, and only those; your colour with them. */
    static void toldCombo(int[] ids, int[] left, int[] lengths, int colour) {
        if (SorceryCombo.colour < 0) SorceryCombo.colour = colour;
        told(ids, left, lengths, Sorcery.WAITS, Combo.WAITS);
    }

    private static void told(int[] ids, int[] left, int[] lengths, int from, int count) {
        float now = SorceryClient.ticks;
        // One no longer listed has ended (or been ended early): it shows READY as any other.
        for (int i = from; i < from + count; i++) {
            if (ENDS[i] > now) ENDS[i] = now;
        }
        for (int k = 0; k < ids.length; k++) {
            int id = ids[k];
            if (id < 0 || id >= count) continue;
            ENDS[from + id] = now + left[k];
            LENGTHS[from + id] = Math.max(1, lengths[k]);
        }
    }

    /** Whether one of the regular moves' waits is running, as last told. */
    public static boolean comboWaiting(int which) {
        return ENDS[Sorcery.WAITS + which] > SorceryClient.ticks;
    }

    static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        float time = SorceryClient.ticks + tickDelta;
        boolean any = false;
        for (float end : ENDS) any |= end > 0.0F && time < end + READY_TICKS;
        if (!any) return;

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        int right;
        int bottom;
        Rect slot = HudRenderHelper.SpellHotBarWidget.lastRendered;
        // Left of the spell slot; but where that is over the hotbar (Spell Engine puts it in the middle when its
        // settings are lost), or over the bars above it, left of the hotbar and the off-hand slot instead.
        int middle = screenWidth / 2;
        boolean overHotbar = slot != null && slot.bottomRight().x > middle - 91 - 30 && slot.topLeft().x < middle + 91 + 30
                && slot.bottomRight().y > screenHeight - 60;
        if (slot != null && !overHotbar && slot.topLeft().x > 0.0F && slot.topLeft().x < screenWidth) {
            right = Math.round(slot.topLeft().x) - 4;
            bottom = Math.round(slot.bottomRight().y);
        } else {
            right = middle - 91 - 34;
            bottom = screenHeight - 2;
        }
        right = Math.max(WIDTH + 2, right);

        int colour = SorceryCombo.ownColour(client);
        TextRenderer text = client.textRenderer;
        int row = 0;
        for (int id = 0; id < ENDS.length; id++) {
            float end = ENDS[id];
            if (end <= 0.0F || time >= end + READY_TICKS) continue;
            int top = bottom - (row + 1) * (ROW_HEIGHT + 1);
            int left = right - WIDTH;
            boolean ready = time >= end;
            float fade = ready ? 1.0F - (time - end) / READY_TICKS : 1.0F;
            context.fill(left, top, right, top + ROW_HEIGHT, alpha(0x0C0C0C, 0.55F * fade));
            context.fill(right - 1, top, right, top + ROW_HEIGHT, alpha(colour, 0.85F * fade));
            Text name = ready ? Text.translatable("hud.cataclysm.sorcery.ready")
                    : Text.translatable("hud.cataclysm.sorcery.cooldown." + NAMES[id]);
            small(context, text, name, left + 3.0F, top + 1.5F, 0.6F, alpha(ready ? 0xFFFFFF : 0xE0E0E0, fade));
            if (!ready) {
                float secondsLeft = (end - time) / 20.0F;
                Text seconds = Text.literal(secondsLeft >= 10.0F ? String.valueOf(Math.round(secondsLeft)) : String.format(java.util.Locale.ROOT, "%.1f", secondsLeft));
                small(context, text, seconds, right - 4.0F - text.getWidth(seconds) * 0.6F, top + 1.5F, 0.6F, alpha(0xC8C8C8, fade));
                float back = 1.0F - MathHelper.clamp((end - time) / LENGTHS[id], 0.0F, 1.0F);
                int barLeft = left + 3;
                int barRight = right - 4;
                context.fill(barLeft, top + ROW_HEIGHT - 3, barRight, top + ROW_HEIGHT - 2, alpha(0x050505, 0.8F));
                context.fill(barLeft, top + ROW_HEIGHT - 3, barLeft + Math.round((barRight - barLeft) * back), top + ROW_HEIGHT - 2,
                        alpha(colour, 0.95F));
            }
            row++;
        }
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

    private static int alpha(int rgb, float alpha) {
        return Math.round(MathHelper.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | (rgb & 0xFFFFFF);
    }
}
