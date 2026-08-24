package parzival.cataclysm.morph.client.render;

/**
 * Lets a transformation draw its label exactly once, however many bodies it draws.
 *
 * <h2>Why a counter is not enough here</h2>
 * <p>A transformation draws the body three times — the arriving form clipped to the slab, the departing
 * form above and below it — and every one of those is a full entity render that draws its own label. The
 * text lands in the same place each time so it looks right, but the label's <b>background is
 * translucent</b>, and three of them stacked read as a noticeably darker box than any other nameplate in
 * the world.</p>
 *
 * <p>Nominating a fixed pass would be the obvious fix and it is wrong: which passes draw a label depends
 * on what is being become. A mob or block form cancels its render before reaching the label at all, so
 * changing into one leaves only the <em>departing</em> pass able to draw — and a rule that always
 * nominated the arriving pass would delete the label for exactly the transformations that need it most.</p>
 *
 * <p>So the rule is first-come rather than nominated: whichever pass reaches the label first draws it,
 * and the rest are refused. Reset at the top of each crossfade, so it is once per frame and not once per
 * transformation.</p>
 */
public final class MorphLabelContext {

    private static boolean drawn;

    private MorphLabelContext() {
    }

    /** Called at the start of a crossfade, before any of its bodies are drawn. */
    public static void beginFrame() {
        drawn = false;
    }

    /**
     * Whether this label draw is the one that gets through.
     *
     * <p>Claims the slot as a side effect, so the first caller in a frame is allowed and every caller
     * after it is refused.</p>
     */
    public static boolean claim() {
        if (drawn) return false;

        drawn = true;
        return true;
    }
}
