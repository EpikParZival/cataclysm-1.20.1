package parzival.cataclysm.morph.client.render;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import parzival.cataclysm.Cataclysm;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.compat.ArsenalBackSlotCompat;
import parzival.cataclysm.morph.MorphLoadout;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.EquipmentSlot;
import parzival.cataclysm.compat.EtfRenderContextCompat;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTransition;
import parzival.cataclysm.morph.client.ClientMorphs;
import parzival.cataclysm.morph.client.MorphSkins;

/**
 * Draws the transformation band — the light that travels over a body as it changes form.
 *
 * <h2>The band is the body, drawn again</h2>
 * <p>The first version was a cylinder around the player and it was wrong in every way that
 * mattered: it floated off the body instead of hugging it, it was round where the game is square,
 * and being its own geometry it could only ever be a ring rather than a line following a shape. It
 * looked like a prop standing near somebody, which is precisely what it was.</p>
 *
 * <p>The form's <b>own model</b> is now rendered a second time into an additive layer, through
 * {@link BandVertexConsumer}, which keeps every vertex position and replaces every colour. So the
 * glow is exactly the silhouette of whatever is being worn, and a horizontal slice of it lights up
 * — a line travelling over the body rather than a hoop travelling past it.</p>
 *
 * <p>Going back through {@code EntityRenderDispatcher.render} is what makes this work for every
 * kind of morph without knowing anything about models: the morph mixin substitutes the form on the
 * way through exactly as it does for the real pass, so a mob form bands as its mob, a player form
 * as that player, and a block form as its block. {@link MorphBandContext} stops the second pass
 * starting a third.</p>
 *
 * <h2>Why our own geometry was abandoned rather than the texture route resumed</h2>
 * <p>Dissolving the form's own <em>texture</em> was the original plan and remains rejected: ETF
 * replaces mob textures at the {@code RenderLayer} factory rather than at {@code getTexture}, so a
 * dissolve built there fades artwork that is not on screen. Re-rendering the model sidesteps that
 * entirely — it never touches a texture identifier, and the flat white square the layer carries is
 * sampled at one texel regardless of what ETF did.</p>
 *
 * <p>Grayscale on purpose. Colour belongs to the character, exactly as it does for the picker's
 * {@code PickerTheme}, and arrives the same way when a second god carries the power.</p>
 */
public final class MorphTransitionRenderer {

    /** How far past the body the rims travel by the end, as a fraction of its height. */
    private static final float OVERSHOOT = 0.12F;

    private static final float PEAK_INTENSITY = 1.0F;

    /** Fraction of the transformation spent fading the rim in, and again fading it out. */
    private static final float FADE_FRACTION = 0.15F;

    /**
     * Neutral, and the single place colour enters. When powers take their character's accent this
     * becomes a parameter and nothing else in this file changes.
     */
    private static final float[] COLOUR = {1.0F, 1.0F, 1.0F};

    private MorphTransitionRenderer() {
    }

    /**
     * Draws every running transformation. Registered on {@code WorldRenderEvents.AFTER_ENTITIES} so
     * the band lands over the bodies it belongs to rather than being buried under them.
     */
    public static void render(MatrixStack matrices, Camera camera, VertexConsumerProvider consumers,
                              float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || MorphBandContext.isDrawingBand()) return;

        for (PlayerEntity player : client.world.getPlayers()) {
            if (!(player instanceof MorphHolder holder)) continue;

            MorphTransition transition = holder.cataclysm$getTransition();
            if (!transition.isRunning()) continue;

            // Never for your own body in first person. Vanilla does not draw it there either, and
            // the camera sits inside the model — with culling off the interior faces face the lens,
            // and an additive layer then blows the entire screen to white. Third person and every
            // other viewer still see the band normally.
            if (player == client.player && client.options.getPerspective().isFirstPerson()) continue;

            drawBand(client, matrices, camera, consumers, player, transition, tickDelta);
        }
    }

    private static void drawBand(MinecraftClient client, MatrixStack matrices, Camera camera,
                                 VertexConsumerProvider consumers, PlayerEntity player,
                                 MorphTransition transition, float tickDelta) {
        float progress = transition.progress(tickDelta);

        float intensity = envelopeAt(progress) * PEAK_INTENSITY;
        if (intensity <= 0.02F) return;

        // Everything below is in the body's own space: zero at the feet, measured in blocks. The
        // band belongs to the body, so it should sit at the same point on a mob whether it is
        // standing in a valley or on a mountain — and the camera's space cannot express that.
        // Snapped to texel increments inside spanFor, so the band advances in pixel-sized jumps up
        // the body rather than gliding. The texture already gives the rim a hard edge; this keeps
        // its *motion* pixel-aligned too, so it steps from one row of the model to the next.
        float waist = MorphTransition.waistOf(transition.from());
        float span = quantise(transition.spanBlocks(tickDelta));

        float lowerRim = waist - span;
        float upperRim = waist + span;

        double x = MathHelper.lerp(tickDelta, player.prevX, player.getX()) - camera.getPos().x;
        double y = MathHelper.lerp(tickDelta, player.prevY, player.getY()) - camera.getPos().y;
        double z = MathHelper.lerp(tickDelta, player.prevZ, player.getZ()) - camera.getPos().z;

        // The transform that will be current at the entity's origin, inverted. Cancelling it takes
        // a vertex from view space back to an offset from the body's feet.
        Matrix4f toEntitySpace = new Matrix4f(matrices.peek().getPositionMatrix())
                .translate((float) x, (float) y, (float) z)
                .invert();

        EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
        // Body yaw rather than the interpolated head yaw, matching what the real pass is given.
        float bodyYaw = MathHelper.lerp(tickDelta, player.prevBodyYaw, player.bodyYaw);

        MorphBandContext.push();
        // ETF keeps its render state in static single-slot fields, so a nested render overwrites the
        // one already in progress and then clears it. EMF resolves its custom models through that
        // state, which is why a corrupted slot cost the Fresh Animations eye parts for the duration
        // of a transformation. Captured here and put back below.
        EtfRenderContextCompat.Snapshot etfState = EtfRenderContextCompat.capture();
        // A second shadow stacked on the real one would double its darkness. There is no getter for
        // the flag — only setRenderShadows — so it is restored to true, which is the dispatcher's
        // resting state and what the world pass sets it back to every frame anyway. Carry On's
        // loose-entity render does the same bracket for the same reason.
        dispatcher.setRenderShadows(false);
        try {
            // One pass per rim: a single pass would have to encode "distance to the nearer rim",
            // which has a kink in it, and interpolating across a kink lights up whole faces early
            // in the transformation while both rims are still near the waist.
            float window = windowFor(transition);
            GearMotion gear = gearMotion(transition, player);
            java.util.Set<Identifier> bodyTextures = bodyTexturesOf(dispatcher, player, transition);

            drawRim(dispatcher, matrices, consumers, player, bodyYaw, tickDelta,
                    x, y, z, toEntitySpace, lowerRim, window, intensity, gear, bodyTextures);
            drawRim(dispatcher, matrices, consumers, player, bodyYaw, tickDelta,
                    x, y, z, toEntitySpace, upperRim, window, intensity, gear, bodyTextures);
        } finally {
            dispatcher.setRenderShadows(true);
            EtfRenderContextCompat.restore(etfState);
            MorphBandContext.pop();
        }
    }

    private static void drawRim(EntityRenderDispatcher dispatcher, MatrixStack matrices,
                                VertexConsumerProvider consumers, PlayerEntity player,
                                float bodyYaw, float tickDelta,
                                double x, double y, double z,
                                Matrix4f toEntitySpace, float rim, float window, float intensity,
                                GearMotion gear, java.util.Set<Identifier> bodyTextures) {
        VertexConsumer buffer = consumers.getBuffer(MorphTransitionRenderTypes.BAND);

        // The envelope rides on the vertex colour, which additive blending multiplies into the
        // texture — so the band fades in and out without the texture's own edge ever softening.
        BandProvider provider = new BandProvider(
                new BandVertexConsumer(buffer, toEntitySpace, rim, window,
                        COLOUR[0] * intensity, COLOUR[1] * intensity, COLOUR[2] * intensity),
                NullConsumer.INSTANCE, gear, bodyTextures);

        dispatcher.render(player, x, y, z, bodyYaw, tickDelta, matrices, provider, 0xF000F0);
    }

    /**
     * Draws both forms at once, crossfading between them along the rims.
     *
     * <p>Called from the morph render mixin in place of the single body it would otherwise draw. The
     * form being taken is solid between the rims and the form being left is solid outside them, so
     * as the rims travel apart from the waist the new body grows outward and the old one is pushed
     * off the ends.</p>
     *
     * <p>The new form is drawn <b>first</b>. Both are translucent for the duration, and translucent
     * geometry is blended in submission order rather than sorted — so the body arriving should be
     * laid down before the one departing is blended over the top of it.</p>
     *
     * <p>{@link MorphFormOverride} is what makes one player render as two different things: the
     * mixin reads it in preference to the form the player is actually wearing, and its being set is
     * also what stops each of these draws starting a crossfade of its own.</p>
     */
    public static void renderCrossfade(EntityRenderDispatcher dispatcher, PlayerEntity player,
                                       MorphTransition transition,
                                       double x, double y, double z, float yaw, float tickDelta,
                                       MatrixStack matrices, VertexConsumerProvider consumers,
                                       int light) {
        float progress = transition.progress(tickDelta);
        float waist = MorphTransition.waistOf(transition.from());
        float span = quantise(transition.spanBlocks(tickDelta));

        Matrix4f toEntitySpace = new Matrix4f(matrices.peek().getPositionMatrix())
                .translate((float) x, (float) y, (float) z)
                .invert();

        float lower = waist - span;
        float upper = waist + span;

        // Three bodies, one label. Cleared here rather than per pass so the first pass that can draw a
        // label wins, whichever of them that turns out to be.
        MorphLabelContext.beginFrame();

        // Same reason as the rim pass: three nested renders, and ETF's static render state has to be
        // left exactly as the outer render left it.
        EtfRenderContextCompat.Snapshot etfState = EtfRenderContextCompat.capture();

        // What the OUTER render had before we nested anything. If this is already empty, ETF never
        // set it for this player and the nesting is not what broke it.
        if (FormClipProvider.DIAGNOSE) {
            Cataclysm.LOGGER.info("[MorphClip] BEFORE-NESTING {}", EtfRenderContextCompat.describe());
        }

        try {
            // The form being taken owns the slab between the rims: two half-spaces, one draw.
            // Gear follows whichever form is *mechanically* in force, so its attachment point
            // changes on the swap tick rather than when the transformation ends.
            //
            // It is one frame either way — a held item hangs off the arm it is attached to, and a
            // player's arm and a mob's are not in the same place — but the swap is the moment the
            // rims are mid-body and the glow is brightest, which is the whole reason the body's own
            // change is put there. Leaving it until the end instead snapped the item across in the
            // open with nothing covering it.


            MorphFormOverride.set(transition.to());
            FormClipProvider arriving = new FormClipProvider(consumers, toEntitySpace,
                    new FormClipVertexConsumer.Plane(lower, true),
                    new FormClipVertexConsumer.Plane(upper, false));
            dispatcher.render(player, x, y, z, yaw, tickDelta, matrices, arriving, light);
            arriving.reportPending("arriving");

            // The form being left owns everything outside it — which is two disjoint regions, and
            // therefore two draws. Clipping "outside a slab" in one pass is not expressible: the
            // region is not convex, and Sutherland–Hodgman only cuts convex polygons by half-spaces.
            MorphFormOverride.set(transition.from());
            // Gear rides on exactly one pass — whole and unclipped — because it belongs to the
            // wearer rather than to either form, and drawing it on more than one would stack it on
            // itself. Before the swap that pass is this one.
            FormClipProvider below = new FormClipProvider(consumers, toEntitySpace,
                    new FormClipVertexConsumer.Plane(lower, false));
            dispatcher.render(player, x, y, z, yaw, tickDelta, matrices, below, light);
            below.reportPending("departing-below");

            FormClipProvider above = new FormClipProvider(consumers, toEntitySpace,
                    new FormClipVertexConsumer.Plane(upper, true));
            dispatcher.render(player, x, y, z, yaw, tickDelta, matrices, above, light);
            above.reportPending("departing-above");
        } finally {
            MorphFormOverride.clear();
            EtfRenderContextCompat.restore(etfState);
        }
    }

    /**
     * Rim brightness over the transformation: up quickly, held, down quickly.
     *
     * <p>A half-sine was used first and is wrong for anything long. It peaks at the midpoint and is
     * already dimming through the entire second half, so a transformation into something large —
     * where most of the travel happens late — faded its own rims out while they were still crossing
     * the body. Whatever they had not reached yet then disappeared with no light on it at all.</p>
     *
     * <p>A trapezoid keeps the rim at full strength for the great majority of the sweep, which is
     * what it is for: it has to be visible wherever the cut is happening, not merely near the
     * middle.</p>
     */
    private static float envelopeAt(float progress) {
        float in = Math.min(1.0F, progress / FADE_FRACTION);
        float out = Math.min(1.0F, (1.0F - progress) / FADE_FRACTION);

        return MathHelper.clamp(Math.min(in, out), 0.0F, 1.0F);
    }

    /**
     * How much height the rim texture spans, scaled so the band stays the same visual weight.
     *
     * <p>A giant is drawn by scaling a zombie model by six, so a rim measured in world blocks is six
     * times thinner across its body than across a player's and reads as a hairline. Scaling with the
     * taller of the two forms keeps two texture rows looking like two pixels on whatever is wearing
     * them.</p>
     */
    private static float windowFor(MorphTransition transition) {
        float tallest = Math.max(MorphTransition.heightOf(transition.from()),
                MorphTransition.heightOf(transition.to()));

        return BandVertexConsumer.BASE_WINDOW
                * Math.max(1.0F, tallest / MorphTransition.PLAYER_HEIGHT);
    }

    /**
     * The textures the two forms' bodies are drawn with, straight from their own renderers.
     *
     * <p>Both are collected because a transformation shows both bodies at once, and either may be
     * the one a given layer belongs to.</p>
     *
     * <p>Empty if neither could be resolved — a modded renderer that throws, or a form with no
     * proxy — in which case the band falls back to the path heuristic rather than losing its rim.</p>
     */
    private static java.util.Set<Identifier> bodyTexturesOf(EntityRenderDispatcher dispatcher,
                                                            PlayerEntity player,
                                                            MorphTransition transition) {
        java.util.Set<Identifier> textures = new java.util.HashSet<>();
        addBodyTexture(textures, dispatcher, player, transition.from());
        addBodyTexture(textures, dispatcher, player, transition.to());
        return textures;
    }

    private static void addBodyTexture(java.util.Set<Identifier> into, EntityRenderDispatcher dispatcher,
                                       PlayerEntity player, MorphState state) {
        try {
            net.minecraft.entity.Entity subject = switch (state.kind()) {
                case ENTITY -> ClientMorphs.proxyFor(player, state);
                // A player form is the wearer drawn with a borrowed skin, so the wearer is the
                // subject; a block has no entity renderer and contributes nothing.
                case NONE, PLAYER -> player;
                default -> null;
            };
            if (subject == null) return;

            Identifier texture = dispatcher.getRenderer(subject).getTexture(subject);
            if (texture != null) into.add(texture);
        } catch (Exception ignored) {
            // A modded renderer that cannot answer costs the fallback, not the frame.
        }
    }

    /**
     * Which kinds of worn thing this transformation actually relocates.
     *
     * <p>Gear itself never changes — the same chestplate is on the same body either side — so the
     * only question is whether it ends up somewhere else, and that is answered separately for
     * things on the arms and things on the back. A cape moves the second and not the first.</p>
     */
    private record GearMotion(boolean arms, boolean back,
                             java.util.Set<EquipmentSlot> changed, boolean backChanged,
                             boolean trinketsChanged) {

        /**
         * Whether this piece earns a rim.
         *
         * <p>Two independent reasons, and either is enough. A piece is rimmed if it <b>moves</b> —
         * the arm model differs, or a cape appears and displaces what hangs on the back — or if what
         * is drawn there <b>changes</b>, which is answered per slot.</p>
         *
         * <p>Position alone was the original rule and it was half of one: swapping a diamond
         * chestplate for a netherite one is the most visible thing a transformation can do to gear,
         * and it went past with no light on it because neither arm had moved. The reverse is just as
         * wrong in the other direction — rimming a chestplate that is the same on both sides is a
         * flash of light announcing that nothing happened.</p>
         *
         * <p>A slot nobody claimed answers null, and falls back to the movement question alone rather
         * than guessing.</p>
         */
        boolean rims(boolean backMounted, @Nullable EquipmentSlot slot) {
            // Trinkets and artifacts hang off the body, so a cape does not move them, but they are not
            // an equipment slot either — they get their own question.
            if (MorphGearContext.isTrinket()) return arms || trinketsChanged;
            if (backMounted) return back || backChanged;
            if (slot != null) return arms || changed.contains(slot);
            return arms;
        }
    }

    private static GearMotion gearMotion(MorphTransition transition, PlayerEntity player) {
        GameProfile before = profileOf(transition.from(), player);
        GameProfile after = profileOf(transition.to(), player);

        // No comparable rig on one side means a mob or a block is involved, and then everything
        // moves — there is nothing to line either up against.
        if (before == null || after == null) {
            // A mob or a block on one side means every piece is somewhere else afterwards, and there
            // is nothing to line either up against — so everything is rimmed.
            return new GearMotion(true, true, java.util.EnumSet.allOf(EquipmentSlot.class), true, true);
        }

        MorphSkins.Look a = MorphSkins.of(before);
        MorphSkins.Look b = MorphSkins.of(after);

        // Slim arms are a pixel narrower and set a pixel further in, which shifts anything held.
        boolean arms = !a.model().equals(b.model());

        // Arsenal nudges its back-slot weapon clear when a cape is present, and the elytra is
        // displaced for the same reason.
        boolean back = (a.cape() != null) != (b.cape() != null);

        // Movement is only half the question. What is drawn in a slot can change without the slot
        // moving at all — a different chestplate, or the same one with an enchantment on it — and
        // that is the more visible of the two.
        java.util.Set<EquipmentSlot> changed = changedSlots(transition, player);
        boolean backChanged = !ItemStack.areEqual(
                backOf(transition.from(), player), backOf(transition.to(), player));
        boolean trinketsChanged = !trinketsMatch(
                trinketsOf(transition.from(), player), trinketsOf(transition.to(), player));

        if (FormClipProvider.DIAGNOSE) {
            Cataclysm.LOGGER.info(
                    "[MorphClip] gearMotion arms={} back={} trinkets={} changed={} | from={} model={} cape={} loaded={}"
                            + " | to={} model={} cape={} loaded={}",
                    arms, back, trinketsChanged, changed,
                    before.getName(), a.model(), a.cape() != null, a.loaded(),
                    after.getName(), b.model(), b.cape() != null, b.loaded());
        }

        return new GearMotion(arms, back, changed, backChanged, trinketsChanged);
    }

    /**
     * The slots whose contents differ between the two forms.
     *
     * <p>Compared with {@link ItemStack#areEqual}, which weighs item, count <b>and NBT</b> — so an
     * unenchanted sword and the same sword with Sharpness on it are correctly different, and two
     * identical pieces are correctly the same. That is the distinction that matters here: the glint
     * appearing is a change worth lighting, and a chestplate that was already being worn is not.</p>
     */
    private static java.util.Set<EquipmentSlot> changedSlots(MorphTransition transition, PlayerEntity player) {
        java.util.Set<EquipmentSlot> changed = java.util.EnumSet.noneOf(EquipmentSlot.class);

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!ItemStack.areEqual(stackFor(transition.from(), player, slot),
                    stackFor(transition.to(), player, slot))) {
                changed.add(slot);
            }
        }

        return changed;
    }

    /**
     * What a form shows in one slot.
     *
     * <p><b>Never {@code getEquippedStack}.</b> That used to be safe, when the equipment override was
     * scoped to drawing and answered with the wearer's own kit everywhere else. The override is common
     * and unscoped now — the borrowed gear is real — so asking it while a disguise is worn returns the
     * <em>borrowed</em> stack for both sides of the comparison, every slot compares equal, and no piece
     * is ever rimmed. Reading the inventory underneath is the only way to get the wearer's own answer
     * once their equipment genuinely is somebody else's.</p>
     */
    private static ItemStack stackFor(MorphState state, PlayerEntity player, EquipmentSlot slot) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.covers(slot)) return loadout.get(slot);
        }

        return ownStack(player, slot);
    }

    /** Straight out of the inventory, underneath any disguise. */
    private static ItemStack ownStack(PlayerEntity player, EquipmentSlot slot) {
        return switch (slot.getType()) {
            case ARMOR -> player.getInventory().armor.get(slot.getEntitySlotId());
            case HAND -> slot == EquipmentSlot.MAINHAND
                    ? player.getInventory().getMainHandStack()
                    : player.getInventory().offHand.get(0);
        };
    }

    /** What a form wears in its trinket slots, keyed the way the renderer matches them. */
    private static java.util.Map<String, ItemStack> trinketsOf(MorphState state, PlayerEntity player) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.coversTrinkets()) return loadout.trinkets();
        }

        return parzival.cataclysm.compat.TrinketsCompat.ofLive(player);
    }

    /** Whether two sets of trinkets are the same down to their NBT, so a new enchantment counts. */
    private static boolean trinketsMatch(java.util.Map<String, ItemStack> a,
                                         java.util.Map<String, ItemStack> b) {
        if (!a.keySet().equals(b.keySet())) return false;

        for (java.util.Map.Entry<String, ItemStack> entry : a.entrySet()) {
            if (!ItemStack.areEqual(entry.getValue(), b.get(entry.getKey()))) return false;
        }

        return true;
    }

    /** The same question for Arsenal's back slot, which is not an equipment slot. */
    private static ItemStack backOf(MorphState state, PlayerEntity player) {
        if (state.kind() == MorphState.Kind.PLAYER && state.profile() != null) {
            MorphLoadout loadout = ClientMorphs.loadoutFor(state.profile().getId());
            if (loadout.coversBack()) return loadout.backOrEmpty();
        }

        ItemStack own = ArsenalBackSlotCompat.ofLive(player);
        return own == null ? ItemStack.EMPTY : own;
    }

    private static GameProfile profileOf(MorphState state, PlayerEntity player) {
        return switch (state.kind()) {
            case NONE -> player.getGameProfile();
            case PLAYER -> state.profile();
            default -> null;
        };
    }

    /** Snaps a height to texel increments — a sixteenth of a block. */
    private static float quantise(float worldY) {
        return Math.round(worldY / BandVertexConsumer.TEXEL) * BandVertexConsumer.TEXEL;
    }

    /**
     * Hands every layer the renderer asks for back as the band.
     *
     * <p>A renderer requests whichever layer its texture and render type call for, and its feature
     * layers request more — armour, eyes, elytra, held items. All of them are answered with the one
     * band consumer, so the entire silhouette lights up together instead of only the parts whose
     * layer happened to be recognised.</p>
     */
    /**
     * Every distinct layer the band pass has been offered, logged once each.
     *
     * <p>Present because a white rectangle kept appearing on the body and two rounds of reasoning
     * about which layer it was came out wrong. The band draws on whatever it is handed, so the only
     * reliable way to know what it is painting is to have it say so.</p>
     */
    private static final java.util.Set<String> SEEN_LAYERS = new java.util.HashSet<>();

    private record BandProvider(VertexConsumer band, VertexConsumer passThrough, GearMotion gear,
                                java.util.Set<Identifier> bodyTextures)
            implements VertexConsumerProvider {

        @Override
        public VertexConsumer getBuffer(net.minecraft.client.render.RenderLayer layer) {
            // The band draws on body geometry and nothing else, and the vertex format is what says
            // so. Matching on texture paths was not enough: a nameplate's *background* is an
            // untextured coloured quad, so every path test answered "not an atlas" and it was
            // handed the band consumer — which painted it as a solid white bar floating over the
            // head. Vanilla's own label is suppressed during this pass, but a mod drawing its own
            // nameplate is not, and there is no list of those worth maintaining.
            //
            // Text, text backgrounds and every other overlay use formats of their own, so requiring
            // the entity format excludes all of them at once, including ones not yet written.
            report(layer);

            if (layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL) {
                return passThrough;
            }

            // Items and blocks are drawn from a stitched atlas, and their models are a
            // mostly-transparent quad with the artwork living in the texture's alpha. The band's
            // rim-lookup replaces every UV, which throws that alpha away -- so on a held scythe or
            // a back-slot weapon it painted the whole rectangle rather than the shape.
            //
            // Gear therefore takes a different route to the same look: keep the item's own UVs,
            // swap the texture for a white copy of the same atlas so the colour is ours while the
            // silhouette stays the item's, and get the hard edge by clipping the geometry to a thin
            // slab instead of by a texture row.
            // Bodies and items, and nothing else.
            //
            // An item's model is a mostly-transparent quad with the artwork living in the texture's
            // alpha, and the band replaces every UV with its own lookup — so the rim crosses the
            // whole bounding quad rather than the shape drawn on it. That is a known and accepted
            // limitation: a bar across a held weapon reads as the effect passing over it, and the
            // alternative was a white copy of an 8192x4096 atlas, which was built, tried and cut.
            //
            // Everything else is excluded by asking what the band *should* paint rather than
            // listing what it should not. That direction is the only one that holds: Essential's
            // cosmetics arrive with the entity format and an ordinary texture, and had their whole
            // quad painted solid white by every blacklist tried before this.
            if (isBody()) {
                return band;
            }

            // Everything else is gear, and it is rimmed only when this transformation actually
            // moves *that* piece. Which condition applies depends on where the piece hangs:
            //
            //   back-mounted — the elytra, the cape, Arsenal's back slot — is displaced when the
            //                  wearer has a cape, and does not care what the arms are doing;
            //   everything else — held items, armour, trinkets — follows the arm model.
            //
            // Folding both into one flag was wrong in a way that showed immediately: changing
            // between two skins that differ only by a cape rimmed the held item too, and a cape
            // does not move your hand.
            boolean backMounted = MorphGearContext.isBackMounted()
                    || RenderLayerTextures.isBackMounted(layer);

            return gear.rims(backMounted, MorphGearSlotContext.current()) ? band : passThrough;
        }

        /**
         * Whether this draw is the body itself, asked of the render pass rather than of the texture.
         *
         * <p>Every attempt to answer this from the texture failed, and the last one failed
         * silently: ETF replaces a player's skin with {@code etf_skin:<uuid>.png}, a namespace built
         * at runtime that matches no path rule, so the band stopped drawing on the client that had
         * an ETF skin configured and kept working on the one that did not. That is a very expensive
         * class of bug — it looks like a desync and it is a classification miss.</p>
         *
         * <p>{@code LivingEntityRenderer} draws the model, then walks its feature renderers. The
         * body is simply what is drawn outside that loop, and everything attached to an entity is
         * inside it by construction. No texture is consulted, so nothing here can be defeated by a
         * mod choosing an unusual name.</p>
         */
        private boolean isBody() {
            return !MorphFeatureContext.isFeature();
        }

        /** Names each layer the band is offered, once, so what it paints is a fact rather than a guess. */
        private static void report(net.minecraft.client.render.RenderLayer layer) {
            String texture = RenderLayerTextures.of(layer).map(Identifier::toString).orElse("<none>");
            String line = texture + "  format=" + layer.getVertexFormat();

            if (SEEN_LAYERS.add(line)) {
                Cataclysm.LOGGER.info("[MorphBand] offered layer: {}", line);
            }
        }

    }
}
