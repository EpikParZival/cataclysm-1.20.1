package parzival.cataclysm.character.build.power.client;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.PowerSlots;

/**
 * Colours a greyscale power icon in a character's colour, the way a pixel artist would shade it.
 *
 * <h2>Why not just multiply</h2>
 * <p>Multiplying the colour in is what the first version did, through the shader colour. It keeps
 * the same hue from light to dark and only changes brightness. For lime that is fatal: dark
 * yellow-green is olive, so every shadow in the icon came out khaki, and the lime looked "off" no
 * matter which lime was picked.</p>
 *
 * <h2>A ramp instead</h2>
 * <p>Each grey is mapped through three stops built from the one character colour. At the file's
 * mid-grey it is exactly that colour. Toward black it deepens and turns slightly cooler, so lime
 * shadows are deep green rather than olive. Toward white it pales and turns slightly warmer. That hue
 * shift is the standard pixel-art way of keeping a colour vivid across its whole range, and it works
 * for any hue: Kjenta's purple deepens toward blue-violet and pales toward pink.</p>
 *
 * <p>The result is a real texture, built once per icon when the colour arrives and drawn as-is, so
 * nothing is recomputed per frame. It is rebuilt only when the colour changes or resources reload.</p>
 */
public final class PowerIconColour {

    /** The file's grey that comes out as exactly the character's colour. */
    private static final float MID = 0.62F;

    private static final Map<Identifier, Identifier> RAMPED = new HashMap<>();
    private static int rampedFor = PowerSlots.NO_COLOUR;

    private PowerIconColour() {}

    /**
     * The texture to draw in place of {@code source}, coloured through {@code rgb}'s ramp. Falls
     * back to {@code source} itself if the file cannot be read, so a missing icon is drawn grey
     * rather than not at all.
     */
    public static Identifier forIcon(Identifier source, int rgb) {
        if (rgb != rampedFor) {
            clear();
            rampedFor = rgb;
        }
        return RAMPED.computeIfAbsent(source, s -> build(s, rgb));
    }

    /** Drops every coloured texture. On a resource reload, and whenever the colour changes. */
    public static void clear() {
        TextureManager textures = MinecraftClient.getInstance().getTextureManager();
        RAMPED.forEach((source, ramped) -> {
            if (!ramped.equals(source)) textures.destroyTexture(ramped);
        });
        RAMPED.clear();
        rampedFor = PowerSlots.NO_COLOUR;
    }

    private static Identifier build(Identifier source, int rgb) {
        MinecraftClient client = MinecraftClient.getInstance();
        try (InputStream in = client.getResourceManager().open(source)) {
            NativeImage image = NativeImage.read(in);
            int[] lut = lookup(rgb);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int abgr = image.getColor(x, y);
                    int grey = abgr & 0xFF;                     // greyscale: any channel will do
                    int colour = lut[grey];
                    image.setColor(x, y, (abgr & 0xFF000000)
                            | (colour & 0xFF) << 16             // ABGR: blue
                            | (colour >> 8 & 0xFF) << 8         //       green
                            | (colour >> 16 & 0xFF));           //       red
                }
            }
            return client.getTextureManager().registerDynamicTexture(
                    "cataclysm_power_icon", new NativeImageBackedTexture(image));
        } catch (Exception e) {
            Cataclysm.LOGGER.warn("[Power] Could not colour icon {}; drawing it grey", source, e);
            return source;
        }
    }

    /** All 256 greys through the ramp, as {@code 0xRRGGBB}. */
    private static int[] lookup(int rgb) {
        float[] mid = hsv(rgb);
        float[] shadow = {toward(mid[0], 240F, 28F), Math.min(1F, mid[1] * 1.05F), 0.14F};
        float[] light = {toward(mid[0], 60F, 16F), mid[1] * 0.30F, 1F};

        int[] lut = new int[256];
        for (int grey = 0; grey < 256; grey++) {
            float l = grey / 255F;
            float[] a = l <= MID ? shadow : mid;
            float[] b = l <= MID ? mid : light;
            float t = l <= MID ? l / MID : (l - MID) / (1F - MID);
            float dh = ((b[0] - a[0] + 540F) % 360F) - 180F;
            lut[grey] = fromHsv((a[0] + dh * t + 360F) % 360F, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t);
        }
        return lut;
    }

    /** Hue {@code h} moved toward {@code target} by at most {@code amount} degrees, the short way round. */
    private static float toward(float h, float target, float amount) {
        float d = ((target - h + 540F) % 360F) - 180F;
        return (h + Math.max(-amount, Math.min(amount, d)) + 360F) % 360F;
    }

    private static float[] hsv(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h;
        if (d == 0F) h = 0F;
        else if (max == r) h = 60F * ((g - b) / d);
        else if (max == g) h = 60F * ((b - r) / d + 2F);
        else h = 60F * ((r - g) / d + 4F);
        if (h < 0F) h += 360F;
        return new float[] {h, max == 0F ? 0F : d / max, max};
    }

    private static int fromHsv(float h, float s, float v) {
        float c = v * s, x = c * (1F - Math.abs((h / 60F) % 2F - 1F)), m = v - c;
        float r, g, b;
        switch ((int) (h / 60F) % 6) {
            case 0 -> { r = c; g = x; b = 0; }
            case 1 -> { r = x; g = c; b = 0; }
            case 2 -> { r = 0; g = c; b = x; }
            case 3 -> { r = 0; g = x; b = c; }
            case 4 -> { r = x; g = 0; b = c; }
            default -> { r = c; g = 0; b = x; }
        }
        return Math.round((r + m) * 255F) << 16 | Math.round((g + m) * 255F) << 8 | Math.round((b + m) * 255F);
    }
}
