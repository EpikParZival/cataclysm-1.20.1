package parzival.cataclysm.mixin.client;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.PlayerSkinTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Rescues skin pixels that are too faint to draw and were never meant to be faint.
 *
 * <h2>The conflict this exists for</h2>
 * <p>Vanilla forces the alpha channel opaque over three rectangles of every skin before it is uploaded
 * — {@code (0,0)-(32,16)}, {@code (0,16)-(64,32)} and {@code (16,48)-(48,64)} — so the base layer can
 * never be see-through. <b>ETF cancels that</b> ({@code MixinPlayerSkinTexture.etf$cancelling}) and
 * re-applies it over nine narrower rectangles covering only the officially-used areas, deliberately
 * leaving the unused "extra pixels" able to hold real transparency. That is a feature: it is how ETF
 * supports genuinely see-through skins.</p>
 *
 * <p><b>Fresh Moves keeps its eye artwork in exactly those extra pixels</b>, at {@code (24-27, 0-4)},
 * which vanilla's first rectangle covers and none of ETF's nine do. On the skin that exposed this, the
 * entire 64x64 image held four alpha values — 0, 12, 15 and 255 — and the only two partial ones were
 * {@code (25,0)} and {@code (26,0)}, the eye's top row. Vanilla forced them opaque and they drew; ETF
 * left them at 12 and 15, the entity cutout shader discards anything below {@code 0.1}, and the eye lost
 * its top row. Two pixels.</p>
 *
 * <h2>Why repair the pixels rather than the setting</h2>
 * <p>Setting ETF's {@code skinTransparencyMode} to {@code VANILLA} also fixes it, but it is per-client —
 * every player on the server would have to change a config — and it throws away transparent skins
 * wholesale to solve a two-pixel problem. This mod is already on every client, so it can fix it once.</p>
 *
 * <p><b>Only the dead zone is touched.</b> Within the rectangles vanilla itself guaranteed opaque, a
 * pixel with alpha between 1 and 25 cannot render: the cutout shader discards it, and under a translucent
 * layer it is under 10% and invisible in practice. Nothing can be intending that. So those are snapped to
 * opaque and <em>nothing else is</em> — alpha 0 stays a real hole, and anything from 26 upward is left
 * exactly as the skin author wrote it. ETF's transparency feature keeps working; only pixels that were
 * already invisible change.</p>
 *
 * <h2>Ordering does not matter</h2>
 * <p>ETF injects at the return of this same method and calls {@code setReturnValue}, which invites a
 * priority fight. There is no fight to have: both mods hand back the <b>same</b> {@link NativeImage}
 * instance, and ETF's pass only ever raises alpha to 255 in its own rectangles — it never lowers one. So
 * this repair survives whichever order the two injections run in, which is the reason it is done here
 * rather than by trying to sit after ETF.</p>
 */
@Mixin(PlayerSkinTexture.class)
public abstract class SkinInvisibleAlphaRepairMixin {

    /**
     * Vanilla's own opaque-base rectangles, as {@code x1, y1, x2, y2} with the upper bounds exclusive.
     * Deliberately the same three {@code PlayerSkinTexture.remapTexture} uses — this restores a
     * guarantee that already existed rather than inventing a new one.
     */
    private static final int[][] CATACLYSM$OPAQUE_REGIONS = {
            {0, 0, 32, 16},
            {0, 16, 64, 32},
            {16, 48, 48, 64},
    };

    /**
     * The entity shaders discard at {@code color.a < 0.1}, so 25 is the last alpha that cannot draw.
     * Anything at or above 26 is visible and is left alone.
     */
    private static final int CATACLYSM$INVISIBLE_ALPHA_LIMIT = 26;

    @Inject(method = "remapTexture", at = @At("RETURN"))
    private void cataclysm$repairInvisiblePixels(NativeImage original, CallbackInfoReturnable<NativeImage> cir) {
        NativeImage image = cir.getReturnValue();
        if (image == null) return;

        int width = image.getWidth();
        int height = image.getHeight();

        for (int[] region : CATACLYSM$OPAQUE_REGIONS) {
            int x2 = Math.min(region[2], width);
            int y2 = Math.min(region[3], height);

            for (int x = region[0]; x < x2; x++) {
                for (int y = region[1]; y < y2; y++) {
                    int colour = image.getColor(x, y);
                    int alpha = (colour >> 24) & 0xFF;

                    // Zero is a hole the author asked for. Everything up to the discard threshold is a
                    // pixel that cannot be seen either way, so it can only be an accident.
                    if (alpha > 0 && alpha < CATACLYSM$INVISIBLE_ALPHA_LIMIT) {
                        image.setColor(x, y, colour | 0xFF000000);
                    }
                }
            }
        }
    }
}
