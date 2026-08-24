package parzival.cataclysm.morph.client.render;

/**
 * Whether the renderer is currently drawing something mounted on the <b>back</b>.
 *
 * <p>Needed because a back-slot weapon and a held weapon are the same kind of thing to every test
 * available at the layer: both are item models drawn from the block atlas, with no texture, format
 * or path to tell them apart. They move for entirely different reasons, though — a held item
 * follows the arm, and a back-slot one is nudged clear when the wearer has a cape — so the
 * transformation has to know which it is looking at.</p>
 *
 * <p>Marked at the one place that knows: Arsenal's own feature renderer, which this pack already
 * mixes into. The elytra and the cape are identifiable by texture and do not need the flag.</p>
 *
 * <p>A counter rather than a boolean, matching {@code MorphGuiContext} and {@code MorphBandContext},
 * because the transformation renders a body up to three times and these can legitimately nest.</p>
 */
public final class MorphGearContext {

    private static int backMounted = 0;

    private MorphGearContext() {
    }

    public static void pushBackMounted() {
        backMounted++;
    }

    public static void popBackMounted() {
        if (backMounted > 0) {
            backMounted--;
        }
    }

    public static boolean isBackMounted() {
        return backMounted > 0;
    }

    /**
     * Trinkets and artifacts, which are their own mounting again.
     *
     * <p>They hang off the body rather than the back, so a cape does not move them — but they are not
     * an {@code EquipmentSlot} either, so the per-slot comparison cannot see them and they fell through
     * to the arm question alone. A borrowed artifact appearing out of nowhere is exactly the kind of
     * change the band exists to announce, and it was going past unlit.</p>
     */
    private static int trinket = 0;

    public static void pushTrinket() {
        trinket++;
    }

    public static void popTrinket() {
        if (trinket > 0) {
            trinket--;
        }
    }

    public static boolean isTrinket() {
        return trinket > 0;
    }
}
