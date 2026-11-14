package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.entity.EquipmentSlot;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * What the renderer is in the middle of drawing, for the hooks that have to answer differently there.
 *
 * <p>Each scope is pushed and popped around one kind of draw by whoever knows it is happening, and read
 * by whoever needs to know. Most are counters rather than booleans: a transformation draws a body up to
 * three times, a morph's proxy is drawn from inside another draw, and a GUI draws dozens of entities a
 * frame, so these nest, and a plain flag would be cleared by the first draw to unwind. Client-render
 * only, so plain statics.</p>
 */
public final class MorphRenderScopes {

    private MorphRenderScopes() {
    }

    // -------------------------------------------------------------------------------------------------
    // Which form is drawn
    // -------------------------------------------------------------------------------------------------

    /**
     * Which form the current draw should render, overriding the one the player is actually wearing.
     *
     * <p>A transformation shows <b>two</b> bodies at once — the form being left and the form being
     * taken — and both are drawn by re-entering {@code EntityRenderDispatcher.render} on the same
     * player. The morph mixin decides what to draw from the player's own state, which is a single
     * value, so the second body has to be asked for some other way. Setting it here rather than passing
     * it down is the smaller change: every renderer and feature layer between here and the model would
     * otherwise carry an argument that means nothing to any of them.</p>
     *
     * <p>Being non-null is also the re-entrancy guard: the crossfade branch checks it and steps aside,
     * so a form's own draw cannot start another crossfade.</p>
     */
    @Nullable
    private static MorphState formOverride;

    @Nullable
    public static MorphState formOverride() {
        return formOverride;
    }

    public static boolean isFormOverridden() {
        return formOverride != null;
    }

    public static void setFormOverride(@Nullable MorphState state) {
        formOverride = state;
    }

    public static void clearFormOverride() {
        formOverride = null;
    }

    // -------------------------------------------------------------------------------------------------
    // The transformation band
    // -------------------------------------------------------------------------------------------------

    /**
     * Whether the transformation band is being drawn rather than a body.
     *
     * <p>The band is the entity's <b>own model</b>, drawn a second time into an additive layer, so the
     * band pass goes back through {@code EntityRenderDispatcher.render} and straight through the morph
     * mixin that decides which form to draw. Without this, that second pass would start a third, and so
     * on. It also answers "should this draw a nameplate", which the band pass must not: drawn twice,
     * the label gets a second, additive copy over the first.</p>
     */
    private static int band;

    public static void pushBand() {
        band++;
    }

    public static void popBand() {
        if (band > 0) band--;
    }

    public static boolean isDrawingBand() {
        return band > 0;
    }

    // -------------------------------------------------------------------------------------------------
    // A player's body
    // -------------------------------------------------------------------------------------------------

    /**
     * Whether a player's body is being drawn.
     *
     * <p>A borrowed appearance must only ever answer "what should I <b>draw</b> in this slot". Asked
     * outside a render, the same question is what the HUD uses to decide whether to show an off-hand
     * slot, and what Spell Engine uses to work out what is equipped, so an unscoped answer stops being
     * an illusion and starts rearranging the wearer's own interface.</p>
     *
     * <p>Bracketed around {@code PlayerEntityRenderer.render}, where every player body is drawn and
     * which the morph system never cancels, so the pop always runs. The first-person arm is drawn
     * elsewhere and bracketed separately ({@code HeldItemRendererMorphMixin}); without that a disguised
     * arm wore the wearer's own gloves as well as the borrowed ones.</p>
     */
    private static int render;

    public static void pushRender() {
        render++;
    }

    public static void popRender() {
        if (render > 0) render--;
    }

    public static boolean isRendering() {
        return render > 0;
    }

    // -------------------------------------------------------------------------------------------------
    // Into a GUI
    // -------------------------------------------------------------------------------------------------

    /**
     * Whether the renderer is drawing into a GUI rather than into the world.
     *
     * <p>{@code InventoryScreen.drawEntity} is static and can be reached more than once before it
     * unwinds (the picker's own grid draws dozens of entities a frame).</p>
     */
    private static int gui;

    public static void pushGui() {
        gui++;
    }

    public static void popGui() {
        if (gui > 0) gui--;
    }

    public static boolean isDrawingIntoGui() {
        return gui > 0;
    }

    // -------------------------------------------------------------------------------------------------
    // A feature, not the body
    // -------------------------------------------------------------------------------------------------

    /**
     * Whether a feature renderer is drawing, as opposed to the body itself.
     *
     * <p>The transformation band belongs on a body and nowhere else, and deciding which was which by
     * texture path failed three times running: held items, then untextured overlays, then armour were
     * excluded, then Essential's cosmetics arrived with an ordinary texture and passed every test; a
     * whitelist of body-looking paths held until ETF replaced a skin with {@code etf_skin:<uuid>.png}.
     * The structural answer: {@code LivingEntityRenderer} draws the model, then walks its feature
     * renderers. <b>The body is what is drawn outside that loop.</b> Everything attached to an entity
     * is a feature by construction, so no texture, namespace or path is consulted.</p>
     */
    private static int feature;

    public static void pushFeature() {
        feature++;
    }

    public static void popFeature() {
        if (feature > 0) feature--;
    }

    /** True while a feature renderer is drawing; false means this is the body. */
    public static boolean isFeature() {
        return feature > 0;
    }

    // -------------------------------------------------------------------------------------------------
    // Which piece of gear
    // -------------------------------------------------------------------------------------------------

    /**
     * Whether something mounted on the <b>back</b> is being drawn.
     *
     * <p>A back-slot weapon and a held weapon look the same at the layer (both item models from the
     * block atlas), but move for different reasons: a held item follows the arm, a back-slot one is
     * nudged clear of a cape. Marked by Arsenal's own feature renderer, the one place that knows. The
     * elytra and the cape are identified by texture and need no flag.</p>
     */
    private static int backMounted;

    public static void pushBackMounted() {
        backMounted++;
    }

    public static void popBackMounted() {
        if (backMounted > 0) backMounted--;
    }

    public static boolean isBackMounted() {
        return backMounted > 0;
    }

    /**
     * Whether a trinket or artifact is being drawn. They hang off the body rather than the back, so a
     * cape does not move them, but they are no {@code EquipmentSlot} either, so the per-slot comparison
     * could not see them: a borrowed artifact appearing out of nowhere went past the band unlit.
     */
    private static int trinket;

    public static void pushTrinket() {
        trinket++;
    }

    public static void popTrinket() {
        if (trinket > 0) trinket--;
    }

    public static boolean isTrinket() {
        return trinket > 0;
    }

    /**
     * Which equipment slot is being drawn, so a transformation rims a piece of gear only when what is
     * drawn there changes. Per slot because a chestplate may be identical on both sides while the boots
     * are not, and the layer cannot say: every outer armour piece shares one texture. Pushed by the
     * vanilla feature renderers that have the slot in hand ({@code renderArmor}'s slot,
     * {@code renderItem}'s arm against the entity's handedness). Anything nobody marks answers null,
     * which the band reads as "no reason to think this changed" rather than rimming on a guess.
     */
    @Nullable
    private static EquipmentSlot gearSlot;
    private static int gearSlotDepth;

    public static void pushGearSlot(EquipmentSlot slot) {
        gearSlot = slot;
        gearSlotDepth++;
    }

    public static void popGearSlot() {
        if (gearSlotDepth > 0 && --gearSlotDepth == 0) gearSlot = null;
    }

    /** The slot being drawn, or null when nothing has claimed one. */
    @Nullable
    public static EquipmentSlot gearSlot() {
        return gearSlotDepth > 0 ? gearSlot : null;
    }

    /**
     * Which trinket slot is being drawn, the armour slot's equivalent. Trinkets draws every accessory
     * from inside one feature renderer, in a lambda, so the slot is claimed where we already stand in
     * that loop: {@link BorrowedTrinketComponent#forEach}, which hands Trinkets each stack one at a
     * time. Only set while a disguise is drawn, since that wrapper is only installed then.
     */
    @Nullable
    private static String trinketSlot;
    private static int trinketSlotDepth;

    public static void pushTrinketSlot(String slotKey) {
        trinketSlot = slotKey;
        trinketSlotDepth++;
    }

    public static void popTrinketSlot() {
        if (trinketSlotDepth > 0 && --trinketSlotDepth == 0) trinketSlot = null;
    }

    /** The slot key ({@code group/slot/index}), or null when nothing claimed this draw. */
    @Nullable
    public static String trinketSlot() {
        return trinketSlotDepth > 0 ? trinketSlot : null;
    }

    // -------------------------------------------------------------------------------------------------
    // One label per transformation
    // -------------------------------------------------------------------------------------------------

    /**
     * Lets a transformation draw its label exactly once, however many bodies it draws.
     *
     * <p>Three passes each draw a full entity with its own label; the text lands in one place, but the
     * label's background is translucent and three stacked read as a darker box. A fixed pass cannot be
     * nominated: a mob or block form cancels its draw before the label, so changing into one leaves only
     * the departing pass able to draw it. So it is first come: whichever pass reaches the label first
     * draws it. Reset at the top of each crossfade, so once per frame.</p>
     */
    private static boolean labelDrawn;

    /** Called at the start of a crossfade, before any of its bodies are drawn. */
    public static void beginLabelFrame() {
        labelDrawn = false;
    }

    /** Whether this label draw is the one that gets through; the first caller in a frame claims it. */
    public static boolean claimLabel() {
        if (labelDrawn) return false;
        labelDrawn = true;
        return true;
    }
}
