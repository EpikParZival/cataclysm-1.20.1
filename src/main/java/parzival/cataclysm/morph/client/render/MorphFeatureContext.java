package parzival.cataclysm.morph.client.render;

/**
 * Whether a feature renderer is drawing right now, as opposed to the body itself.
 *
 * <h2>The signal that texture paths could not give</h2>
 * <p>The transformation band belongs on a body and nowhere else, and deciding which was which by
 * texture path failed three times running. Held items were excluded, then untextured overlays, then
 * armour; then Essential's cosmetics arrived carrying an ordinary texture and the entity vertex
 * format and passed every test. Switching to a whitelist of body-looking paths held until ETF
 * replaced a player's skin with {@code etf_skin:<uuid>.png} — a body under a namespace built at
 * runtime, matching nothing — and the band silently stopped drawing on that client while working
 * on the one beside it.</p>
 *
 * <p>There is a structural answer underneath all of that: {@code LivingEntityRenderer} draws the
 * model, then walks its feature renderers. <b>The body is what is drawn outside that loop.</b>
 * Armour, elytra, capes, held items, trinkets, artifacts and every cosmetic a modpack adds are
 * features by construction, because that is the only way to attach anything to an entity. No
 * texture, namespace or path is consulted, so nothing has to be kept in step with a mod list.</p>
 *
 * <p>A counter rather than a boolean, matching the other contexts here: a transformation draws a
 * body up to three times and features can nest inside one another.</p>
 */
public final class MorphFeatureContext {

    private static int depth = 0;

    private MorphFeatureContext() {
    }

    public static void push() {
        depth++;
    }

    public static void pop() {
        if (depth > 0) {
            depth--;
        }
    }

    /** True while a feature renderer is drawing; false means this is the body. */
    public static boolean isFeature() {
        return depth > 0;
    }
}
