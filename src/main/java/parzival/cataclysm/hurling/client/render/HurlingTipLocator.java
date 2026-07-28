package parzival.cataclysm.hurling.client.render;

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
 * (model space is -0.5..0.5 with +Y up, and texture rows run downwards).</p>
 *
 * <p>The two tips are the <b>middle of the topmost opaque row</b> and the
 * <b>middle of the bottommost opaque row</b> — i.e. the high and low ends of the
 * artwork, each centred horizontally on the pixels actually present in that row.
 * If the artwork doesn't reach the edge of the texture, the outermost row that
 * <i>does</i> have pixels is used; if that row's pixels aren't centred (or are
 * split into two blobs), the anchor snaps to the nearest opaque pixel rather than
 * floating in empty space. This generalises across weapon models far better than
 * the old "farthest pixels from the centre of mass", which returned diagonal
 * corners whose X component pushed the anchor off the weapon entirely
 * (changelog #31).</p>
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
     * High and low ends of the model's centreline, used when the texture can't be
     * scanned (dynamic/builtin item renderers have no flat sprite). Matches the
     * scanned result's shape: vertical, centred, so it can't throw the anchor off
     * to one side.
     */
    private static final List<Vector3f> FALLBACK_TIPS = List.of(
            new Vector3f(0.0F, 0.42F, 0.0F),
            new Vector3f(0.0F, -0.42F, 0.0F));

    /**
     * Tip offsets in item-model space; a generic vertical pair if the texture can't
     * be read.
     *
     * @param model the model that is actually being rendered — pass the same one the
     *              renderer draws with (the {@code _pawheld} variant when one exists),
     *              or the tips describe a different drawing than what's on screen.
     */
    public static List<Vector3f> getTips(ItemStack stack, BakedModel model) {
        if (stack.isEmpty()) return List.of();
        return CACHE.computeIfAbsent(stack.getItem(), ignored -> {
            List<Vector3f> tips = scanTips(model);
            Cataclysm.LOGGER.debug("[trail] tips for {}: {}{}", stack.getItem(), tips,
                    tips == FALLBACK_TIPS ? " (fallback — texture unreadable)" : " (from texture pixels)");
            return tips;
        });
    }

    private static List<Vector3f> scanTips(BakedModel model) {
        Sprite sprite = findSprite(model);
        if (sprite == null) return FALLBACK_TIPS;

        NativeImage image;
        try {
            image = ((SpriteContentsAccessor) (Object) sprite.getContents()).cataclysm$getImage();
        } catch (Exception ignored) {
            return FALLBACK_TIPS;
        }
        if (image == null) return FALLBACK_TIPS;

        // These are the FRAME dimensions (SpriteContents copies them from
        // SpriteDimensions), while the NativeImage is the whole texture. For an
        // animated sprite — several Arsenal scythes are 32x128 strips of 32x32
        // frames — that means the scan below covers only the first frame, which is
        // what we want: the item model maps one frame onto the quad, so scanning
        // the full strip would put the low tip in the wrong place entirely.
        int width = sprite.getContents().getWidth();
        int height = sprite.getContents().getHeight();
        if (width <= 0 || height <= 0) return FALLBACK_TIPS;

        // Outermost rows that actually contain artwork. If the sprite doesn't reach
        // the top or bottom of its texture, these are simply the first/last rows
        // that do — the anchor follows the pixels, not the texture bounds.
        int topRow = -1;
        int bottomRow = -1;
        for (int y = 0; y < height; y++) {
            if (!rowHasOpaque(image, y, width)) continue;
            if (topRow < 0) topRow = y;
            bottomRow = y;
        }
        if (topRow < 0) return FALLBACK_TIPS;

        List<Vector3f> tips = new ArrayList<>(2);
        Vector3f high = rowMidpoint(image, topRow, width, height);
        tips.add(high);

        if (bottomRow != topRow) {
            Vector3f low = rowMidpoint(image, bottomRow, width, height);
            if (high.distance(low) >= MIN_TIP_SEPARATION) {
                tips.add(low);
            }
        }
        return List.copyOf(tips);
    }

    /**
     * The middle of a row's opaque span, snapped to the nearest opaque pixel.
     *
     * <p>Snapping matters when the row isn't a single solid run — e.g. a blade and
     * a haft at the same height leave a gap in the middle, and an unsnapped midpoint
     * would anchor the trail in the empty space between them.</p>
     */
    private static Vector3f rowMidpoint(NativeImage image, int y, int width, int height) {
        int minX = -1;
        int maxX = -1;
        for (int x = 0; x < width; x++) {
            if (!isOpaque(image, x, y)) continue;
            if (minX < 0) minX = x;
            maxX = x;
        }

        double middle = (minX + maxX) / 2.0D;
        int bestX = minX;
        double bestDistance = Double.MAX_VALUE;
        for (int x = minX; x <= maxX; x++) {
            if (!isOpaque(image, x, y)) continue;
            double distance = Math.abs(x - middle);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestX = x;
            }
        }
        return toModelSpace(bestX, y, width, height);
    }

    private static boolean rowHasOpaque(NativeImage image, int y, int width) {
        for (int x = 0; x < width; x++) {
            if (isOpaque(image, x, y)) return true;
        }
        return false;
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

    private static Sprite findSprite(BakedModel model) {
        try {
            return model == null ? null : model.getParticleSprite();
        } catch (Exception ignored) {
            return null;
        }
    }
}
