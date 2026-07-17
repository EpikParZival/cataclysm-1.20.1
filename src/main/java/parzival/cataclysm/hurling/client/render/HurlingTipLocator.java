package parzival.cataclysm.hurling.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.joml.Vector3f;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.mixin.hurling.client.SpriteContentsAccessor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds where a hurled weapon's tips are by reading its item texture.
 *
 * <p>A generated item model is just its sprite on a plane, so an opaque pixel
 * at (u, v) sits at a known point in model space: x = u/w - 0.5, y = 0.5 - v/h
 * (model space is -0.5..0.5 with +Y up, and texture rows run downwards). The
 * two tips are simply the opaque pixels farthest from the sprite's centre of
 * mass, on opposite sides of it — for a scythe that is the blade point and the
 * butt of the haft, which is exactly where trails should be anchored.</p>
 *
 * <p>Results are cached per item: the scan is a few thousand pixel reads and
 * the texture never changes at runtime.</p>
 */
public final class HurlingTipLocator {
    /** Alpha at or below this is treated as empty texture. */
    private static final int ALPHA_THRESHOLD = 16;
    /** A second tip is only used if it is at least this far from the first (model space). */
    private static final float MIN_TIP_SEPARATION = 0.25F;

    private static final Map<Item, List<Vector3f>> CACHE = new HashMap<>();

    private HurlingTipLocator() {
    }

    /**
     * Ends of a diagonal weapon in model space, used when the texture can't be
     * scanned (dynamic/builtin item renderers such as Arsenal's scythe have no
     * flat sprite). Corner to corner captures a scythe's reach well enough for
     * a trail.
     */
    private static final List<Vector3f> FALLBACK_TIPS = List.of(
            new Vector3f(0.42F, 0.42F, 0.0F),
            new Vector3f(-0.42F, -0.42F, 0.0F));

    /** Tip offsets in item-model space; a generic corner pair if the texture can't be read. */
    public static List<Vector3f> getTips(ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        return CACHE.computeIfAbsent(stack.getItem(), ignored -> {
            List<Vector3f> tips = scanTips(stack);
            Cataclysm.LOGGER.info("[trail] tips for {}: {}{}", stack.getItem(), tips,
                    tips == FALLBACK_TIPS ? " (fallback — texture unreadable)" : " (from texture pixels)");
            return tips;
        });
    }

    private static List<Vector3f> scanTips(ItemStack stack) {
        Sprite sprite = findSprite(stack);
        if (sprite == null) return FALLBACK_TIPS;

        NativeImage image;
        try {
            image = ((SpriteContentsAccessor) (Object) sprite.getContents()).cataclysm$getImage();
        } catch (Exception ignored) {
            return FALLBACK_TIPS;
        }
        if (image == null) return FALLBACK_TIPS;

        int width = sprite.getContents().getWidth();
        int height = sprite.getContents().getHeight();
        if (width <= 0 || height <= 0) return FALLBACK_TIPS;

        // Pass 1: centre of mass of the opaque pixels.
        double sumX = 0.0D;
        double sumY = 0.0D;
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!isOpaque(image, x, y)) continue;
                sumX += x;
                sumY += y;
                count++;
            }
        }
        if (count == 0) return FALLBACK_TIPS;

        double centerX = sumX / count;
        double centerY = sumY / count;

        // Pass 2: farthest opaque pixel from that centre — the primary tip.
        int tipX = 0;
        int tipY = 0;
        double bestDistance = -1.0D;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!isOpaque(image, x, y)) continue;
                double distance = squaredDistance(x, y, centerX, centerY);
                if (distance > bestDistance) {
                    bestDistance = distance;
                    tipX = x;
                    tipY = y;
                }
            }
        }

        // Pass 3: farthest opaque pixel pointing the OTHER way from the centre,
        // i.e. the opposite end of the weapon rather than the same corner.
        double primaryDx = tipX - centerX;
        double primaryDy = tipY - centerY;
        int oppositeX = 0;
        int oppositeY = 0;
        double bestOpposite = -1.0D;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!isOpaque(image, x, y)) continue;
                double dx = x - centerX;
                double dy = y - centerY;
                if ((dx * primaryDx + dy * primaryDy) >= 0.0D) continue;  // same half
                double distance = (dx * dx) + (dy * dy);
                if (distance > bestOpposite) {
                    bestOpposite = distance;
                    oppositeX = x;
                    oppositeY = y;
                }
            }
        }

        List<Vector3f> tips = new ArrayList<>(2);
        Vector3f primary = toModelSpace(tipX, tipY, width, height);
        tips.add(primary);

        if (bestOpposite >= 0.0D) {
            Vector3f opposite = toModelSpace(oppositeX, oppositeY, width, height);
            if (primary.distance(opposite) >= MIN_TIP_SEPARATION) {
                tips.add(opposite);
            }
        }
        return List.copyOf(tips);
    }

    /**
     * Pixel to item-model space. Sprites are addressed from the top-left with
     * +v downwards; model space is centred with +Y up, hence the flip. Pixel
     * centres (+0.5) keep the tip off the very edge of the quad.
     */
    private static Vector3f toModelSpace(int x, int y, int width, int height) {
        float u = (x + 0.5F) / width;
        float v = (y + 0.5F) / height;
        return new Vector3f(u - 0.5F, 0.5F - v, 0.0F);
    }

    private static boolean isOpaque(NativeImage image, int x, int y) {
        // getColor packs ABGR; the alpha byte is the top one.
        return ((image.getColor(x, y) >> 24) & 0xFF) > ALPHA_THRESHOLD;
    }

    private static double squaredDistance(int x, int y, double centerX, double centerY) {
        double dx = x - centerX;
        double dy = y - centerY;
        return (dx * dx) + (dy * dy);
    }

    private static Sprite findSprite(ItemStack stack) {
        try {
            BakedModel model = MinecraftClient.getInstance().getItemRenderer().getModel(stack, null, null, 0);
            return model == null ? null : model.getParticleSprite();
        } catch (Exception ignored) {
            return null;
        }
    }
}
