package parzival.cataclysm.morph.client.screen;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.MinecraftClient;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import parzival.cataclysm.character.ability.ShapeshiftSelection;
import parzival.cataclysm.morph.MorphPlayerRoster;
import parzival.cataclysm.morph.client.MorphSkins;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphVariants;

/**
 * The form picker — what the first shapeshift key opens.
 *
 * <p>Two tabs, a search box and a grid. Picking sends the choice to the server and closes; wearing
 * it is the <em>second</em> key's job, which is the whole reason this power has two. Keeping them
 * apart means a form can be lined up while safely human and changed into at the moment it will
 * actually startle somebody, rather than appearing as a creeper in the middle of a menu.</p>
 *
 * <h2>Nothing here is trusted</h2>
 * <p>This screen decides what to <em>show</em>; the server decides what is allowed, in
 * {@link ShapeshiftSelection}. The two use the same rule so they agree, but the check that matters
 * is the one on the far side of the wire.</p>
 */
public final class FormPickerScreen extends Screen {

    private enum Tab { MOBS, BLOCKS, PLAYERS }

    private static final int COLUMNS = 9;
    private static final int ROWS = 5;
    private static final int CELL = 26;

    private static final int GRID_W = COLUMNS * CELL;
    private static final int GRID_H = ROWS * CELL;

    private static final int SCROLLBAR_W = 6;
    private static final int PADDING = 8;
    private static final int PANEL_W = GRID_W + SCROLLBAR_W + 4 + PADDING * 2;
    private static final int PANEL_H = 72 + GRID_H + 6 + 12 + PADDING;

    /**
     * Neutral for now. When powers get per-character colours this becomes a field set from the
     * power that opened the menu, and {@link PickerTheme#withAccent} is the only call needed.
     */
    private final PickerTheme theme = PickerTheme.NEUTRAL;

    private static final int TAB_H = 18;
    private static final int TAB_W = 60;

    /** Widest a variant popup gets before it wraps; villagers and tropical fish both overflow it. */
    private static final int VARIANT_COLUMNS = 8;

    /**
     * Comfortably past the z=50 that {@code InventoryScreen.drawEntity} uses, and short of the 400
     * vanilla reserves for tooltips — so the popup covers the grid and the tooltip still covers it.
     */
    private static final float POPUP_Z = 200.0F;

    private static final int SPINNER_DOTS = 8;
    private static final int SPINNER_RADIUS = 6;
    private static final int SPINNER_RGB = 0xB46BFF;

    /** Half a second of not typing before a name is looked up. */
    private static final int LOOKUP_DELAY_TICKS = 10;

    /** How far the mouse wheel moves the grid, in pixels. Two thirds of a row reads as a nudge. */
    private static final double SCROLL_STEP = CELL * 0.66D;

    private final MorphState alreadySelected;

    /**
     * Everyone this world has a player file for, sent with the menu.
     *
     * <p>Held rather than fetched so the Players tab is populated the instant it opens; asking
     * afterwards would leave it empty for a round trip every single time.</p>
     */
    private final java.util.List<MorphPlayerRoster.Entry> roster;

    private Tab tab = Tab.MOBS;
    private TextFieldWidget search;

    private final List<FormCatalog.Entry> visible = new ArrayList<>();
    private String query = "";
    private double scrollPx = 0.0D;

    /**
     * Client ticks since the query last changed, so a name is looked up once you have stopped
     * typing rather than five times on the way to spelling it.
     */
    private int sinceTyped = 0;

    /** Index into {@link #visible} for keyboard navigation, or -1 when the pointer is in charge. */
    private int cursor = -1;

    /** True while the scrollbar thumb is being dragged, so motion keeps steering the grid. */
    private boolean draggingScrollbar = false;

    /** The cell whose variants are on show, or null when no popup is open. */
    private FormCatalog.Entry variantSource;
    private List<MorphVariants.Variant> variants = List.of();
    private int popupX;
    private int popupY;
    private int popupW;
    private int popupH;
    private int popupColumns;

    private int left;
    private int top;
    private int gridX;
    private int gridY;

    public FormPickerScreen(MorphState alreadySelected, java.util.List<MorphPlayerRoster.Entry> roster) {
        super(Text.translatable("screen.cataclysm.form_picker.title"));
        this.alreadySelected = alreadySelected;
        this.roster = roster;
    }

    /**
     * Decodes the S2C payload. Runs on the network thread, so it does no more than read the buffer —
     * the catalogue is built in {@link #init()}, which the client runs on its own thread.
     */
    public static Screen fromPayload(PacketByteBuf payload) {
        return new FormPickerScreen(MorphState.read(payload), MorphPlayerRoster.read(payload));
    }

    @Override
    protected void init() {
        FormCatalog.ensureBuilt(this.client == null ? null : this.client.world);

        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        this.gridX = this.left + PADDING;
        this.gridY = this.top + 72;

        this.search = this.addDrawableChild(new TextFieldWidget(this.textRenderer,
                this.left + PADDING, this.top + 48, PANEL_W - PADDING * 2, 16,
                Text.translatable("screen.cataclysm.form_picker.search")));
        this.search.setPlaceholder(Text.translatable("screen.cataclysm.form_picker.search")
                .formatted(Formatting.DARK_GRAY));
        this.search.setChangedListener(text -> {
            this.query = text.toLowerCase(Locale.ROOT);
            this.sinceTyped = 0;
            this.cursor = text.isEmpty() ? -1 : 0;
            refilter();
        });

        // The search box takes typing immediately: the player pressed a key to get here and the
        // next thing they want is to name a mob, not to click a box first.
        this.setInitialFocus(this.search);

        refilter();
    }

    private static final int TAB_GAP = 2;

    private int tabX(Tab tab) {
        int strip = Tab.values().length * TAB_W + (Tab.values().length - 1) * TAB_GAP;
        return this.left + (PANEL_W - strip) / 2 + tab.ordinal() * (TAB_W + TAB_GAP);
    }

    private int tabY() {
        return this.top + 20;
    }

    private Tab tabAt(int mouseX, int mouseY) {
        if (mouseY < tabY() || mouseY >= tabY() + TAB_H) return null;

        for (Tab candidate : Tab.values()) {
            int x = tabX(candidate);
            if (mouseX >= x && mouseX < x + TAB_W) return candidate;
        }

        return null;
    }

    /**
     * Asks the server what the typed name looks like, a short pause after typing stops.
     *
     * <p>The pause is the whole point: without it, reaching "notch" would fire five lookups, four
     * of them for names nobody meant to type.</p>
     */
    @Override
    public void tick() {
        super.tick();

        if (this.tab != Tab.PLAYERS || this.query.isEmpty()) return;

        this.sinceTyped++;
        if (this.sinceTyped == LOOKUP_DELAY_TICKS) {
            PlayerFormPreview.request(this.search.getText().trim());
        }
    }

    private void switchTab(Tab to) {
        if (this.tab == to) return;
        this.tab = to;
        this.scrollPx = 0.0D;
        this.cursor = -1;
        refilter();
    }

    private static Text tabLabel(Tab tab) {
        return switch (tab) {
            case MOBS -> Text.translatable("screen.cataclysm.form_picker.mobs");
            case BLOCKS -> Text.translatable("screen.cataclysm.form_picker.blocks");
            case PLAYERS -> Text.translatable("screen.cataclysm.form_picker.players");
        };
    }

    /**
     * Tabs drawn rather than built from buttons.
     *
     * <p>A vanilla button has no selected state, so the previous version spelled out which tab was
     * active by underlining its text. Legible, but nothing else in the game says "you are here"
     * that way. Here the active tab is a <b>raised</b> surface with an accent bar along its top,
     * and the inactive ones are <b>recessed</b> — the same light-from-the-top-left trick the rest
     * of the panel uses, so which one is live is readable without reading anything.</p>
     */
    private void renderTabs(DrawContext context, int mouseX, int mouseY) {
        for (Tab candidate : Tab.values()) {
            boolean active = candidate == this.tab;
            boolean hovered = candidate == tabAt(mouseX, mouseY);

            int x = tabX(candidate);
            int y = tabY();

            if (active) {
                this.theme.raised(context, x, y, TAB_W, TAB_H);
                context.fill(x + 2, y + 1, x + TAB_W - 2, y + 2, this.theme.accent());
            } else {
                this.theme.inset(context, x, y, TAB_W, TAB_H,
                        hovered ? this.theme.socketHover() : this.theme.socket());
            }

            int colour = active ? this.theme.title() : (hovered ? this.theme.label() : this.theme.muted());
            context.drawCenteredTextWithShadow(this.textRenderer, tabLabel(candidate),
                    x + TAB_W / 2, y + 5, colour);
        }
    }

    private void refilter() {
        this.visible.clear();

        List<FormCatalog.Entry> source = switch (this.tab) {
            case MOBS -> FormCatalog.mobs();
            case BLOCKS -> FormCatalog.blocks();
            case PLAYERS -> FormCatalog.knownPlayers(this.roster);
        };

        for (FormCatalog.Entry entry : source) {
            if (entry.matches(this.query)) {
                this.visible.add(entry);
            }
        }

        // Ranked, not just filtered. A plain substring match buries the thing you typed: searching
        // "cow" listed it below anything alphabetically earlier that merely contained the letters.
        // Exact name first, then names starting with it, then a word inside the name, then the rest.
        if (!this.query.isEmpty()) {
            this.visible.sort(Comparator
                    .comparingInt((FormCatalog.Entry entry) -> rank(entry, this.query))
                    .thenComparing(entry -> entry.name().getString(), String.CASE_INSENSITIVE_ORDER));
        }

        // On the Players tab the search box doubles as the name field. Anything typed that is not
        // already somebody online is offered as its own entry, so a name nobody on this server has
        // ever heard of is one click rather than a command. It goes first because if you typed it,
        // it is what you meant.
        if (this.tab == Tab.PLAYERS && !this.query.isEmpty() && !matchesOnlineExactly()) {
            String typed = this.search.getText().trim();

            // Default skin until the lookup lands, then their real face. Refiltering happens on
            // every keystroke, so the row picks the answer up on its own once it arrives.
            Identifier resolved = PlayerFormPreview.skinFor(typed);
            // A typed name has no uuid yet — the server's lookup is what supplies one — so this is
            // the single case that still waits on PlayerFormPreview.
            this.visible.add(0, FormCatalog.Entry.player(typed,
                    resolved != null ? resolved : DefaultSkinHelper.getTexture(), null));
        }

        this.scrollPx = MathHelper.clamp(this.scrollPx, 0.0D, maxScroll());
    }

    /** Lower is a better match. */
    private static int rank(FormCatalog.Entry entry, String query) {
        String name = entry.name().getString().toLowerCase(Locale.ROOT);

        if (name.equals(query)) return 0;
        if (name.startsWith(query)) return 1;
        if (name.contains(" " + query)) return 2;
        if (name.contains(query)) return 3;

        // Matched on the registry id rather than the display name — still a hit, just a weaker one.
        return 4;
    }

    private boolean matchesOnlineExactly() {
        for (FormCatalog.Entry entry : this.visible) {
            if (entry.playerName() != null && entry.playerName().equalsIgnoreCase(this.query)) {
                return true;
            }
        }
        return false;
    }

    private int rowCount() {
        return (this.visible.size() + COLUMNS - 1) / COLUMNS;
    }

    private double maxScroll() {
        return Math.max(0, rowCount() * CELL - GRID_H);
    }

    // -------------------------------------------------------------------------
    // Drawing
    // -------------------------------------------------------------------------

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);

        this.theme.raised(context, this.left, this.top, PANEL_W, PANEL_H);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title,
                this.left + PANEL_W / 2, this.top + 6, this.theme.title());

        renderTabs(context, mouseX, mouseY);

        // The grid sits in a hollow, so the cells read as sitting inside the panel rather than on it.
        this.theme.inset(context, this.gridX - 2, this.gridY - 2, GRID_W + 4, GRID_H + 4,
                this.theme.bevelDark());

        super.render(context, mouseX, mouseY, delta);

        renderGrid(context, mouseX, mouseY);
        renderScrollbar(context);
        renderFooter(context);

        // Tracked and drawn after the grid so the popup escapes the grid's scissor box — it
        // deliberately hangs outside the panel.
        updateVariantPopup(mouseX, mouseY);
        renderVariantPopup(context, mouseX, mouseY);

        renderHoverTooltip(context, mouseX, mouseY);
    }

    private void renderGrid(DrawContext context, int mouseX, int mouseY) {
        // Scissor rather than arithmetic: entity previews are drawn with real geometry, and a mob
        // taller than its cell would otherwise spill over the search box above it.
        context.enableScissor(this.gridX, this.gridY, this.gridX + GRID_W, this.gridY + GRID_H);

        int firstRow = (int) (this.scrollPx / CELL);
        int offset = (int) (this.scrollPx % CELL);

        for (int row = firstRow; row <= firstRow + ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int index = row * COLUMNS + column;
                if (index >= this.visible.size()) break;

                int cellX = this.gridX + column * CELL;
                int cellY = this.gridY + (row - firstRow) * CELL - offset;

                drawCell(context, this.visible.get(index), cellX, cellY, mouseX, mouseY);
            }
        }

        context.disableScissor();
    }

    private void drawCell(DrawContext context, FormCatalog.Entry entry, int cellX, int cellY,
                          int mouseX, int mouseY) {
        boolean hovered = isInGrid(mouseX, mouseY)
                && mouseX >= cellX && mouseX < cellX + CELL
                && mouseY >= cellY && mouseY < cellY + CELL;
        boolean selected = entry.form().equals(this.alreadySelected);

        boolean underCursor = this.cursor >= 0 && this.cursor < this.visible.size()
                && this.visible.get(this.cursor) == entry;

        this.theme.inset(context, cellX + 1, cellY + 1, CELL - 2, CELL - 2,
                hovered || underCursor ? this.theme.socketHover() : this.theme.socket());

        if (selected || underCursor) {
            this.theme.mark(context, cellX, cellY, CELL, CELL);
        }

        if (entry.preview() != null) {
            drawMobPreview(context, entry.preview(), cellX, cellY, mouseX, mouseY);
        } else if (entry.skin() != null) {
            drawPlayerFace(context, entry, cellX, cellY);
        } else {
            context.drawItem(entry.icon(), cellX + (CELL - 16) / 2, cellY + (CELL - 16) / 2);
        }
    }

    /**
     * Draws the mob at whatever scale fits the cell.
     *
     * <p>{@code drawEntity}'s size argument is roughly pixels-per-block, so it has to be divided by
     * the form's own extent or a ghast fills the screen and a bee is a dot. The floor on the divisor
     * stops a very small mob being scaled up until it bursts out of its square.</p>
     */
    private void drawMobPreview(DrawContext context, LivingEntity preview, int cellX, int cellY,
                                int mouseX, int mouseY) {
        float extent = Math.max(preview.getWidth(), preview.getHeight());
        int size = Math.max(1, (int) (20.0F / Math.max(extent, 0.9F)));

        int anchorX = cellX + CELL / 2;
        int anchorY = cellY + CELL - 3;

        // Clipped to its own socket. Scaling is driven by the hitbox, and plenty of models are far
        // bigger than theirs — a dolphin's box is under a block long while its model is three — so
        // without this a few mobs sprawl across their neighbours. Scissors nest by intersection, so
        // this cooperates with the grid's own clip rather than replacing it.
        context.enableScissor(cellX + 1, cellY + 1, cellX + CELL - 1, cellY + CELL - 1);

        try {
            // The mouse arguments make each preview glance toward the cursor, exactly as the player
            // model does in the inventory. It costs one line and makes the grid feel inhabited.
            InventoryScreen.drawEntity(context, anchorX, anchorY, size,
                    (float) anchorX - mouseX, (float) (anchorY - size) - mouseY, preview);
        } catch (Throwable failed) {
            // A renderer that cannot draw its mob outside a world should not take the menu with it.
            // One ugly frame is the cost; the entry still picks and morphs correctly.
            context.drawCenteredTextWithShadow(this.textRenderer, "?", anchorX, cellY + 9,
                    this.theme.muted());
        } finally {
            context.disableScissor();
        }
    }

    /**
     * The 8x8 face out of the 64x64 skin, drawn at 16x16, with the hat layer over it.
     *
     * <p>A face rather than a whole body: the cell is 26 pixels and a player model at that size is
     * a smudge, while a head is instantly recognisable — the same reason vanilla uses heads for the
     * tab list and for skulls.</p>
     */
    private void drawPlayerFace(DrawContext context, FormCatalog.Entry entry, int cellX, int cellY) {
        int x = cellX + (CELL - 16) / 2;
        int y = cellY + (CELL - 16) / 2;

        // Resolved per frame, not per entry. A skin texture is loaded asynchronously, so the very
        // first getSkinTexture() for a face answers with the default and only becomes the real one
        // once the download lands. Entries are rebuilt on keystrokes, and the lookup finishes after
        // the last one — so a texture captured when the row was built is guaranteed to be the
        // placeholder, and stays that way forever. Asking every frame lets it swap itself in.
        Identifier skin = entry.skin();
        if (entry.playerName() != null) {
            // A uuid is all the face needs, so anyone online or in the world's roster is fetched
            // directly. Only a name typed at the search box has no uuid yet, and that is the one
            // case worth waiting on the server for.
            // A known uuid always has an answer, placeholder or real. Only a typed name can still
            // be pending, because only there is it unknown whether the account exists.
            if (entry.playerId() != null) {
                skin = knownFace(entry.playerId(), entry.playerName());
                context.drawTexture(skin, x, y, 16, 16, 8.0F, 8.0F, 8, 8, 64, 64);
                context.drawTexture(skin, x, y, 16, 16, 40.0F, 8.0F, 8, 8, 64, 64);
                return;
            }

            Identifier live = PlayerFormPreview.skinFor(entry.playerName());
            if (live == null) {
                // Deliberately NOT the default skin. Steve is a real face, so showing him while a
                // lookup is in flight says "this is who that is" and then quietly changes its mind
                // — which reads as a wrong answer rather than as a pending one.
                drawSpinner(context, cellX, cellY);
                return;
            }
            skin = live;
        }

        context.drawTexture(skin, x, y, 16, 16, 8.0F, 8.0F, 8, 8, 64, 64);
        context.drawTexture(skin, x, y, 16, 16, 40.0F, 8.0F, 8, 8, 64, 64);
    }

    /**
     * Eight dots in a ring with a bright head running round them, off the wall clock.
     *
     * <p>Drawn with fills rather than a texture so it needs no asset, and off {@code
     * System.currentTimeMillis} rather than a tick counter so it turns smoothly regardless of
     * framerate.</p>
     */
    /**
     * The face for a player we already know the uuid of.
     *
     * <p>Two sources, and using the wrong one is what left every listed player spinning. A profile
     * built as {@code new GameProfile(uuid, name)} carries <b>no texture properties</b>, so asking
     * the session service for its skin means a full round trip to Mojang — even for somebody
     * standing in front of you whose skin this client loaded minutes ago. The tab list already
     * holds a complete profile for anyone online, so that is asked first.</p>
     *
     * <p>Offline players fall back to {@code MorphSkins}, which answers with the default face until
     * the real one lands and then swaps itself in. <b>Not a spinner</b>: a roster entry is somebody
     * this world genuinely has, so a placeholder is a slow answer rather than a wrong one. The
     * spinner is kept for typed names, where the question is whether the account exists at all.</p>
     */
    private static Identifier knownFace(java.util.UUID id, String name) {
        ClientPlayNetworkHandler network = MinecraftClient.getInstance().getNetworkHandler();
        if (network != null) {
            PlayerListEntry listed = network.getPlayerListEntry(id);
            if (listed != null) return listed.getSkinTexture();
        }

        return MorphSkins.of(new com.mojang.authlib.GameProfile(id, name)).skin(id);
    }

    private void drawSpinner(DrawContext context, int cellX, int cellY) {
        int centreX = cellX + CELL / 2;
        int centreY = cellY + CELL / 2;
        int head = (int) ((System.currentTimeMillis() / 90L) % SPINNER_DOTS);

        for (int i = 0; i < SPINNER_DOTS; i++) {
            double angle = (Math.PI * 2.0D * i) / SPINNER_DOTS;
            int dotX = centreX + (int) Math.round(Math.cos(angle) * SPINNER_RADIUS);
            int dotY = centreY + (int) Math.round(Math.sin(angle) * SPINNER_RADIUS);

            // Distance behind the head, so the ring fades away round the circle like a comet tail.
            int behind = Math.floorMod(head - i, SPINNER_DOTS);
            int alpha = Math.max(40, 255 - behind * 34);

            context.fill(dotX - 1, dotY - 1, dotX + 1, dotY + 1,
                    (alpha << 24) | (this.theme.accent() & 0x00FFFFFF));
        }
    }

    /**
     * Decides whether a variant popup should be showing, and where.
     *
     * <p>The popup stays open while the pointer is over <b>either</b> the cell that opened it or
     * the popup itself. A popup that closes the instant the pointer leaves the cell is unusable,
     * because reaching the thing you wanted to click means leaving the cell.</p>
     */
    private void updateVariantPopup(int mouseX, int mouseY) {
        if (this.client == null || this.client.world == null) return;

        // While the pointer is over the popup, the grid underneath is none of its business. Without
        // this, hovering a variant asks the cell hidden behind it what its variants are — and if
        // that mob happens to have some, the popup swaps to a mob you cannot even see.
        if (inPopup(mouseX, mouseY)) return;

        FormCatalog.Entry hovered = entryAt(mouseX, mouseY);

        if (hovered != null && hovered.form().kind() == MorphState.Kind.ENTITY) {
            List<MorphVariants.Variant> options =
                    MorphVariants.of(hovered.form().entityType(), this.client.world);

            if (!options.isEmpty()) {
                if (hovered != this.variantSource) {
                    this.variantSource = hovered;
                    this.popupColumns = columnsFor(options.size());
                    this.variants = centreDefault(options, this.popupColumns);
                    layOutPopup(hovered);
                }
                return;
            }
        }

        // Hovering something else closes it, but only once the pointer has also left the popup.
        if (this.variantSource != null && !inPopup(mouseX, mouseY) && hovered != this.variantSource) {
            this.variantSource = null;
            this.variants = List.of();
        }
    }

    /**
     * Puts the form's default variant in the middle of the spread.
     *
     * <p>So a sheep's white one stays where the white sheep already was, and the other fifteen open
     * out around it. The alternative — first variant top-left — makes the mob you were pointing at
     * jump to a corner the instant the popup appears.</p>
     */
    private List<MorphVariants.Variant> centreDefault(List<MorphVariants.Variant> options, int columns) {
        int rows = rowsFor(options.size(), columns);
        int middle = Math.min(centreIndex(columns, rows), options.size() - 1);

        List<MorphVariants.Variant> ordered = new ArrayList<>(options);
        ordered.set(0, options.get(middle));
        ordered.set(middle, options.get(0));
        return ordered;
    }

    /**
     * As near a square as the count allows, rather than a fixed-width strip.
     *
     * <p>Sixteen sheep across eight columns is a two-row band that reads as a toolbar; across four
     * it is a block centred on the mob, which is what "around it" means. The cap still applies, so
     * a mob with a great many variants degrades to a wide grid rather than a tall one.</p>
     */
    private static int columnsFor(int count) {
        return Math.min(VARIANT_COLUMNS, Math.max(1, (int) Math.ceil(Math.sqrt(count))));
    }

    private static int rowsFor(int count, int columns) {
        return (count + columns - 1) / columns;
    }

    private static int centreIndex(int columns, int rows) {
        return (rows / 2) * columns + columns / 2;
    }

    /**
     * Centres the popup on the <b>cell</b>, not on the pointer.
     *
     * <p>Anchoring to the pointer meant the spread landed differently depending on which edge of
     * the cell you came in from, and drifted as you moved within it. The cell does not move, so the
     * popup does not either — you can approach a mob from any direction and the variants appear in
     * the same place every time.</p>
     */
    private void layOutPopup(FormCatalog.Entry source) {
        int rows = rowsFor(this.variants.size(), this.popupColumns);

        this.popupW = this.popupColumns * CELL + PADDING;
        this.popupH = rows * CELL + PADDING;

        int index = this.visible.indexOf(source);
        int cellX = this.gridX + (index % COLUMNS) * CELL;
        int cellY = this.gridY + (int) ((index / COLUMNS) * CELL - this.scrollPx);

        // The centre cell is laid directly over the cell being hovered, and every other cell is a
        // whole CELL from it — so the spread lines up with the grid underneath instead of sitting
        // at a half-cell offset. Nudging it back on screen is done in whole cells for the same
        // reason: clamping to a pixel would knock the alignment out again.
        int firstCellX = cellX - (this.popupColumns / 2) * CELL;
        int firstCellY = cellY - (rows / 2) * CELL;

        firstCellX += CELL * cellsToFit(firstCellX - PADDING / 2, this.popupW, this.width);
        firstCellY += CELL * cellsToFit(firstCellY - PADDING / 2, this.popupH, this.height);

        this.popupX = firstCellX - PADDING / 2;
        this.popupY = firstCellY - PADDING / 2;
    }

    /** How many whole cells to shift a popup by so it lands on screen; 0 when it already does. */
    private static int cellsToFit(int start, int size, int limit) {
        if (start < 2) {
            return (int) Math.ceil((2 - start) / (double) CELL);
        }
        if (start + size > limit - 2) {
            return -(int) Math.ceil((start + size - (limit - 2)) / (double) CELL);
        }
        return 0;
    }

    /** Top-left of one variant cell, with short rows centred so the block stays symmetrical. */
    private int[] variantCell(int index) {
        int row = index / this.popupColumns;
        int inRow = Math.min(this.popupColumns, this.variants.size() - row * this.popupColumns);
        // Whole cells, not half: an odd shortfall would offset the row by 13 pixels and take it
        // off the grid, which is exactly what made the block look almost-but-not-quite aligned.
        int indent = ((this.popupColumns - inRow) / 2) * CELL;

        return new int[] {
                this.popupX + PADDING / 2 + indent + (index % this.popupColumns) * CELL,
                this.popupY + PADDING / 2 + row * CELL
        };
    }

    private boolean inPopup(int mouseX, int mouseY) {
        return this.variantSource != null
                && mouseX >= this.popupX && mouseX < this.popupX + this.popupW
                && mouseY >= this.popupY && mouseY < this.popupY + this.popupH;
    }

    /** The variant under the pointer, or null. */
    private MorphVariants.Variant variantAt(int mouseX, int mouseY) {
        if (!inPopup(mouseX, mouseY)) return null;

        // Walked rather than computed, because rows are individually centred — a short last row
        // has no fixed relationship between an x offset and a column.
        for (int i = 0; i < this.variants.size(); i++) {
            int[] cell = variantCell(i);
            if (mouseX >= cell[0] && mouseX < cell[0] + CELL
                    && mouseY >= cell[1] && mouseY < cell[1] + CELL) {
                return this.variants.get(i);
            }
        }

        return null;
    }

    private void renderVariantPopup(DrawContext context, int mouseX, int mouseY) {
        if (this.variantSource == null || this.client == null || this.client.world == null) return;

        // Lifted above the grid. InventoryScreen.drawEntity translates by z=50 before drawing, so
        // every mob in the grid sits well in front of anything fill() puts down — draw order alone
        // does not decide what covers what, and the grid's mobs were showing through the panel.
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, POPUP_Z);

        this.theme.raised(context, this.popupX, this.popupY, this.popupW, this.popupH);

        for (int i = 0; i < this.variants.size(); i++) {
            MorphVariants.Variant variant = this.variants.get(i);

            int[] cell = variantCell(i);
            int cellX = cell[0];
            int cellY = cell[1];

            boolean hovered = mouseX >= cellX && mouseX < cellX + CELL
                    && mouseY >= cellY && mouseY < cellY + CELL;
            // Highlighted only when the standing selection is this exact mob in this exact
            // variant — the mob alone matching would light up all sixteen sheep.
            boolean chosen = this.alreadySelected.kind() == MorphState.Kind.ENTITY
                    && this.alreadySelected.entityType() == this.variantSource.form().entityType()
                    && variant.key().equals(this.alreadySelected.variant());

            this.theme.inset(context, cellX + 1, cellY + 1, CELL - 2, CELL - 2,
                    hovered ? this.theme.socketHover() : this.theme.socket());
            if (chosen) {
                this.theme.mark(context, cellX, cellY, CELL, CELL);
            }

            LivingEntity preview = FormCatalog.variantPreview(
                    this.variantSource.form().entityType(), variant, this.client.world);
            if (preview != null) {
                drawMobPreview(context, preview, cellX, cellY, mouseX, mouseY);
            }
        }

        context.getMatrices().pop();
    }

    private int scrollbarX() {
        return this.gridX + GRID_W + 4;
    }

    private boolean inScrollbar(int mouseX, int mouseY) {
        int barX = scrollbarX();
        return mouseX >= barX && mouseX < barX + SCROLLBAR_W
                && mouseY >= this.gridY && mouseY < this.gridY + GRID_H;
    }

    /** Maps a pointer position on the track to a scroll offset, centring the thumb on the pointer. */
    private void scrollToPointer(double mouseY) {
        double max = maxScroll();
        if (max <= 0) return;

        int thumbHeight = thumbHeight();
        double travel = GRID_H - thumbHeight;
        if (travel <= 0) return;

        double position = (mouseY - this.gridY - thumbHeight / 2.0D) / travel;
        this.scrollPx = MathHelper.clamp(position * max, 0.0D, max);
    }

    private int thumbHeight() {
        return Math.max(16, (int) ((double) GRID_H * GRID_H / Math.max(1, rowCount() * CELL)));
    }

    private void renderScrollbar(DrawContext context) {
        int barX = scrollbarX();
        this.theme.inset(context, barX, this.gridY, SCROLLBAR_W, GRID_H, this.theme.bevelDark());

        double max = maxScroll();
        if (max <= 0) return;

        int thumb = thumbHeight();
        int thumbY = this.gridY + (int) ((GRID_H - thumb) * (this.scrollPx / max));
        this.theme.raised(context, barX, thumbY, SCROLLBAR_W, thumb);
    }

    private void renderFooter(DrawContext context) {
        Text hint = this.visible.isEmpty()
                ? Text.translatable("screen.cataclysm.form_picker.empty")
                : Text.translatable("screen.cataclysm.form_picker.hint", this.visible.size());

        context.drawCenteredTextWithShadow(this.textRenderer, hint,
                this.left + PANEL_W / 2, this.gridY + GRID_H + 8, this.theme.muted());
    }

    private void renderHoverTooltip(DrawContext context, int mouseX, int mouseY) {
        // Inside the popup the useful label is the variant's, not the mob's.
        MorphVariants.Variant variant = variantAt(mouseX, mouseY);
        if (variant != null) {
            context.drawTooltip(this.textRenderer, List.of(Text.literal(variant.name())), mouseX, mouseY);
            return;
        }

        FormCatalog.Entry hovered = entryAt(mouseX, mouseY);
        if (hovered == null) return;

        Text detail = hovered.playerName() != null
                ? Text.translatable("screen.cataclysm.form_picker.player_hint").formatted(Formatting.DARK_GRAY)
                : Text.literal(hovered.form().toString()).formatted(Formatting.DARK_GRAY);

        context.drawTooltip(this.textRenderer, List.of(hovered.name(), detail), mouseX, mouseY);
    }

    // -------------------------------------------------------------------------
    // Input
    // -------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            Tab clickedTab = tabAt((int) mouseX, (int) mouseY);
            if (clickedTab != null) {
                switchTab(clickedTab);
                return true;
            }

            // The popup is drawn over the grid, so it gets first refusal on the click.
            MorphVariants.Variant variant = variantAt((int) mouseX, (int) mouseY);
            if (variant != null && this.variantSource != null) {
                pickForm(MorphState.ofEntity(this.variantSource.form().entityType(), variant.key()),
                        Text.literal(variant.name() + " " + this.variantSource.name().getString()));
                return true;
            }

            if (inScrollbar((int) mouseX, (int) mouseY)) {
                this.draggingScrollbar = true;
                scrollToPointer(mouseY);
                return true;
            }

            FormCatalog.Entry clicked = entryAt((int) mouseX, (int) mouseY);
            if (clicked != null) {
                pick(clicked);
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * Arrow keys walk the grid, Enter picks, Tab cycles tabs.
     *
     * <p>Worth having because the search box already owns the keyboard: you type a name, and
     * without this you must then let go of the keyboard and find the mouse to act on what you
     * typed. The cursor starts at the first result, which is the one ranking just put there.</p>
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            Tab[] tabs = Tab.values();
            switchTab(tabs[(this.tab.ordinal() + 1) % tabs.length]);
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            int index = this.cursor >= 0 ? this.cursor : 0;
            if (index < this.visible.size()) {
                pick(this.visible.get(index));
                return true;
            }
        }

        int step = switch (keyCode) {
            case GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_DOWN -> COLUMNS;
            case GLFW.GLFW_KEY_UP -> -COLUMNS;
            default -> 0;
        };

        if (step != 0 && !this.visible.isEmpty()) {
            this.cursor = MathHelper.clamp(
                    (this.cursor < 0 ? 0 : this.cursor + step), 0, this.visible.size() - 1);
            scrollToCursor();
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Keeps the keyboard cursor on screen, moving by whole rows so the grid never half-scrolls. */
    private void scrollToCursor() {
        int row = this.cursor / COLUMNS;
        double top = row * (double) CELL;
        double bottom = top + CELL;

        if (top < this.scrollPx) {
            this.scrollPx = top;
        } else if (bottom > this.scrollPx + GRID_H) {
            this.scrollPx = bottom - GRID_H;
        }

        this.scrollPx = MathHelper.clamp(this.scrollPx, 0.0D, maxScroll());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (this.draggingScrollbar) {
            scrollToPointer(mouseY);
            this.cursor = -1;
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (isInGrid((int) mouseX, (int) mouseY)) {
            this.scrollPx = MathHelper.clamp(this.scrollPx - amount * SCROLL_STEP, 0.0D, maxScroll());
            // Scrolling means the pointer is driving, so the keyboard cursor stops claiming a cell.
            this.cursor = -1;
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    private FormCatalog.Entry entryAt(int mouseX, int mouseY) {
        if (!isInGrid(mouseX, mouseY)) return null;

        int column = (mouseX - this.gridX) / CELL;
        int row = (int) ((mouseY - this.gridY + this.scrollPx) / CELL);
        if (column < 0 || column >= COLUMNS || row < 0) return null;

        int index = row * COLUMNS + column;
        return index < this.visible.size() ? this.visible.get(index) : null;
    }

    private boolean isInGrid(int mouseX, int mouseY) {
        return mouseX >= this.gridX && mouseX < this.gridX + GRID_W
                && mouseY >= this.gridY && mouseY < this.gridY + GRID_H;
    }

    private void pick(FormCatalog.Entry entry) {
        PacketByteBuf buf = PacketByteBufs.create();

        if (entry.playerName() != null) {
            // A name, not a form: the server resolves it to a profile. See that packet's javadoc
            // for why the client is not allowed to decide the name-to-uuid pairing.
            buf.writeString(entry.playerName());
            ClientPlayNetworking.send(ShapeshiftSelection.SHAPESHIFT_SELECT_PLAYER, buf);
        } else {
            entry.form().write(buf);
            ClientPlayNetworking.send(ShapeshiftSelection.SHAPESHIFT_SELECT, buf);
        }

        if (this.client != null) {
            this.client.getSoundManager().play(
                    PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));

            // Said on the client because the client already knows: a round trip to be told what was
            // just sent would only add latency to a confirmation.
            // Only for forms the client already knows it got right. A player pick is confirmed by
            // the server once the name resolves, because until then nobody knows that it will.
            if (this.client.player != null && entry.playerName() == null) {
                this.client.player.sendMessage(
                        Text.translatable("message.cataclysm.shapeshift.selected", entry.name())
                                .formatted(Formatting.LIGHT_PURPLE), true);
            }
        }

        this.close();
    }

    /** Sends one chosen form, for the paths that already know exactly what they picked. */
    private void pickForm(MorphState form, Text name) {
        PacketByteBuf buf = PacketByteBufs.create();
        form.write(buf);
        ClientPlayNetworking.send(ShapeshiftSelection.SHAPESHIFT_SELECT, buf);

        if (this.client != null) {
            this.client.getSoundManager().play(
                    PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));

            if (this.client.player != null) {
                this.client.player.sendMessage(
                        Text.translatable("message.cataclysm.shapeshift.selected", name)
                                .formatted(Formatting.LIGHT_PURPLE), true);
            }
        }

        this.close();
    }

    /** The world keeps running behind the menu — this is a disguise being chosen in the field. */
    @Override
    public boolean shouldPause() {
        return false;
    }
}
