package parzival.cataclysm.character.build.power.morphing.client.screen;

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
import parzival.cataclysm.character.build.domain.overlay.chaosgod.ChaosMorph;
import parzival.cataclysm.character.build.power.morphing.client.MorphFavourites;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.glfw.GLFW;
import parzival.cataclysm.character.build.power.client.PowerKeybindHandler;
import parzival.cataclysm.character.build.power.morphing.ShapeshiftSelection;
import parzival.cataclysm.character.build.power.morphing.MorphPlayerRoster;
import parzival.cataclysm.character.build.power.morphing.client.MorphSkins;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer;

/**
 * The form picker — what the first shapeshift key opens.
 *
 * <p>Two tabs, a search box and a grid. Picking sends the choice to the server and closes; wearing
 * it is the <em>second</em> key's job, which is the whole reason this power has two. Keeping them
 * apart means a form can be lined up while safely human and changed into at the moment it will
 * actually startle somebody, rather than appearing as a creeper in the middle of a menu.</p>
 *
 * <h2>Choosing many: Kjenta's mode</h2>
 * <p>Opened by {@code ChaosMorph} it chooses rather than picks ({@link Chosen}): a click toggles a form in
 * or out, any mix of mobs, blocks and players. A mob's cell is its default form; each variant is chosen
 * on its own in the popup, or all of them with Ctrl. Select all takes everything the tab shows (what the
 * search leaves of it); deselect all clears every tab. A cell with one of its variants chosen, though not
 * itself, carries a corner mark. What is chosen goes to the server when the picker closes.</p>
 *
 * <h2>Nothing here is trusted</h2>
 * <p>This screen decides what to <em>show</em>; the server decides what is allowed, in
 * {@link ShapeshiftSelection}. The two use the same rule so they agree, but the check that matters
 * is the one on the far side of the wire.</p>
 */
public final class FormPickerScreen extends Screen {

    /** Favourites first, because a shortcut that is not the first thing you see is not a shortcut. */
    private enum Tab { FAVOURITES, MOBS, BLOCKS, PLAYERS }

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

    /** Kjenta's choosing mode: what is chosen so far; null for the ordinary picker. */
    @org.jetbrains.annotations.Nullable
    private final Chosen chosen;

    /**
     * What Kjenta has chosen to turn people into ({@code ChaosMorph}), while the picker is choosing.
     */
    private static final class Chosen {
        final java.util.Set<MorphState> forms = new java.util.LinkedHashSet<>();
        /** Players by lower-cased name, with their uuid, which is what the server checks them by. */
        final java.util.Map<String, MorphPlayerRoster.Entry> players = new java.util.LinkedHashMap<>();
        /** Every mob type and block something is chosen of, for the mark on a cell. */
        final java.util.Set<Object> families = new java.util.HashSet<>();

        /** Comfortably under the 32 KiB a packet from a client may carry. */
        static final int PART_BYTES = 20_000;

        int size() {
            return this.forms.size() + this.players.size();
        }

        boolean has(FormCatalog.Entry entry) {
            return entry.playerName() != null
                    ? this.players.containsKey(entry.playerName().toLowerCase(Locale.ROOT))
                    : this.forms.contains(entry.form());
        }

        /** Something of this cell's mob or block is chosen, though perhaps not the cell's own form. */
        boolean hasSome(FormCatalog.Entry entry) {
            return entry.playerName() == null && this.families.contains(familyOf(entry.form()));
        }

        void set(FormCatalog.Entry entry, boolean on) {
            if (entry.playerName() != null) {
                // A name typed into the search that nobody here knows has no uuid to be checked by.
                if (entry.playerId() == null) return;
                String key = entry.playerName().toLowerCase(Locale.ROOT);
                if (on) {
                    this.players.put(key, new MorphPlayerRoster.Entry(entry.playerId(), entry.playerName()));
                } else {
                    this.players.remove(key);
                }
                return;
            }
            if (!entry.form().isActive()) return;
            if (on) {
                this.forms.add(entry.form());
            } else {
                this.forms.remove(entry.form());
            }
            refamily();
        }

        void clear() {
            this.forms.clear();
            this.players.clear();
            this.families.clear();
        }

        void refamily() {
            this.families.clear();
            for (MorphState form : this.forms) this.families.add(familyOf(form));
        }

        static Object familyOf(MorphState form) {
            return switch (form.kind()) {
                case ENTITY -> form.entityType();
                case BLOCK -> form.blockState().getBlock();
                default -> form;
            };
        }

        /** To the server, in parts small enough for a packet; the last part carries the players. */
        void send() {
            PacketByteBuf part = PacketByteBufs.create();
            int count = 0;
            boolean first = true;
            for (MorphState form : this.forms) {
                form.write(part);
                count++;
                if (part.readableBytes() > PART_BYTES) {
                    sendPart(first, part, count, false);
                    first = false;
                    part = PacketByteBufs.create();
                    count = 0;
                }
            }
            sendPart(first, part, count, true);
        }

        private void sendPart(boolean first, PacketByteBuf forms, int formCount, boolean last) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBoolean(first);
            buf.writeVarInt(formCount);
            buf.writeBytes(forms);
            if (last) {
                buf.writeVarInt(this.players.size());
                this.players.values().forEach(entry -> entry.write(buf));
            } else {
                buf.writeVarInt(0);
            }
            buf.writeBoolean(last);
            ClientPlayNetworking.send(ChaosMorph.CHOOSE, buf);
        }
    }

    /**
     * Everyone this world has a player file for, sent with the menu.
     *
     * <p>Held rather than fetched so the Players tab is populated the instant it opens; asking
     * afterwards would leave it empty for a round trip every single time.</p>
     */
    private final java.util.List<MorphPlayerRoster.Entry> roster;

    /**
     * The characters, sent with the menu beside the roster.
     *
     * <p>Listed before the accounts, and the account behind each is left out of the roster below: a
     * character <em>is</em> how that account is offered, so listing both would offer the same person
     * twice under two names.</p>
     */
    private final java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> characters;

    /**
     * The tab the picker was last left on, so it opens where it was closed.
     *
     * <p>Static because the screen is built fresh every time it is opened — there is no instance to
     * remember anything. Held for the session rather than written to disk: the file beside this one
     * is for favourites, and a tab is not worth widening it into a settings store.</p>
     */
    private static Tab lastTab;

    private Tab tab = openingTab();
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

    /** The open right-click menu, or null when there is none. See {@link #openContext}. */
    private ContextMenu context;

    /**
     * A one-item menu, because there is exactly one thing to say about a form you have right-clicked.
     *
     * <p>Written as a menu rather than as a plain toggle on right-click, which would have been fewer
     * moving parts, for one reason: a right-click that silently changes state gives you nothing to
     * read. The menu names the action before it happens and names it in the tense it will happen in —
     * "Favourite" on something unstarred, "Unfavourite" on something starred — so a misclick is a
     * thing you see coming rather than a thing you undo.</p>
     *
     * @param favourite what would be starred or unstarred
     * @param label     what the one row says
     * @param x         left edge, in screen pixels
     * @param y         top edge
     * @param width     wide enough for the label and its padding
     */
    private record ContextMenu(MorphFavourites.Favourite favourite, Text label,
                               int x, int y, int width) {

        static final int ROW_H = 14;
        static final int PAD = 6;

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < this.x + this.width
                    && mouseY >= this.y && mouseY < this.y + ROW_H;
        }
    }

    /** The cell whose variants are on show, or null when no popup is open. */
    private FormCatalog.Entry variantSource;
    private List<FormCatalog.Entry> variants = List.of();
    /** The scroll offset the open popup was laid out at; see updateVariantPopup. */
    private double popupScroll;
    private int popupX;
    private int popupY;
    private int popupW;
    private int popupH;
    private int popupColumns;

    private int left;
    private int top;
    private int gridX;
    private int gridY;

    public FormPickerScreen(MorphState alreadySelected, java.util.List<MorphPlayerRoster.Entry> roster,
                            java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> characters) {
        this(alreadySelected, roster, characters, null);
    }

    private FormPickerScreen(MorphState alreadySelected, java.util.List<MorphPlayerRoster.Entry> roster,
                             java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> characters,
                             @org.jetbrains.annotations.Nullable Chosen chosen) {
        super(Text.translatable(chosen != null
                ? "screen.cataclysm.chaos_picker.title"
                : "screen.cataclysm.form_picker.title"));
        this.alreadySelected = alreadySelected;
        this.roster = roster;
        this.characters = characters;
        this.chosen = chosen;
    }

    /**
     * Decodes {@code ChaosMorph}'s payload: what is chosen already, then the roster and the characters
     * as the ordinary picker gets them.
     */
    public static Screen chaosFromPayload(PacketByteBuf payload) {
        Chosen chosen = new Chosen();
        int count = payload.readVarInt();
        for (int i = 0; i < count; i++) {
            MorphState form = MorphState.read(payload);
            if (form.kind() == MorphState.Kind.PLAYER && form.profile() != null
                    && form.profile().getName() != null) {
                chosen.players.put(form.profile().getName().toLowerCase(Locale.ROOT),
                        new MorphPlayerRoster.Entry(form.profile().getId(), form.profile().getName()));
            } else if (form.isActive()) {
                chosen.forms.add(form);
            }
        }
        chosen.refamily();

        java.util.List<MorphPlayerRoster.Entry> roster = MorphPlayerRoster.read(payload);
        int characterCount = payload.readVarInt();
        java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> characters =
                new ArrayList<>(characterCount);
        for (int i = 0; i < characterCount; i++) {
            characters.add(parzival.cataclysm.character.CharacterFaces.Listing.read(payload));
        }

        return new FormPickerScreen(MorphState.NONE, roster, characters, chosen);
    }

    /** What is chosen goes to the server as the picker closes, however it closes. */
    @Override
    public void removed() {
        if (this.chosen != null) this.chosen.send();
        super.removed();
    }

    /**
     * Decodes the S2C payload. Runs on the network thread, so it does no more than read the buffer —
     * the catalogue is built in {@link #init()}, which the client runs on its own thread.
     */
    public static Screen fromPayload(PacketByteBuf payload) {
        MorphState selected = MorphState.read(payload);
        java.util.List<MorphPlayerRoster.Entry> roster = MorphPlayerRoster.read(payload);

        int count = payload.readVarInt();
        java.util.List<parzival.cataclysm.character.CharacterFaces.Listing> characters =
                new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            characters.add(parzival.cataclysm.character.CharacterFaces.Listing.read(payload));
        }

        return new FormPickerScreen(selected, roster, characters);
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

        // The search box does **not** take typing immediately, and that was a deliberate reversal.
        // The reasoning for autofocus was that somebody who pressed a key to get here wants to name a
        // mob next — true for a search, and wrong for everything else the menu does. With the box
        // holding the keyboard, every key is a letter: the grid cannot be walked, the tab cannot be
        // cycled, and a menu opened to click two things costs a click to escape the box first.
        applySearchVisibility();
        lastTab = this.tab;

        refilter();
    }

    /**
     * Where the picker opens.
     *
     * <p>Where it was left, and on the first open of a session the favourites if there are any —
     * somebody who has starred a form has already said which ones they reach for. Falls back to the
     * mobs, because an empty tab is a poor first impression of a menu.</p>
     */
    private static Tab openingTab() {
        if (lastTab != null) return lastTab;

        return MorphFavourites.all().isEmpty() ? Tab.MOBS : Tab.FAVOURITES;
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
        lastTab = to;
        this.scrollPx = 0.0D;
        this.cursor = -1;
        this.context = null;
        applySearchVisibility();
        refilter();
    }

    /**
     * The favourites tab has no search box, as asked — and the box is hidden rather than emptied.
     *
     * <p>Emptying it would work and would be wrong in one specific way: the text you typed on the Mobs
     * tab is still what you want when you come back to it, and a tab that quietly wipes your query is
     * a tab you stop trusting. What is typed stays typed; the favourites tab simply does not consult
     * it, and {@link #matches} is given an empty query there rather than the box being cleared.</p>
     */
    private void applySearchVisibility() {
        if (this.search == null) return;

        boolean wanted = this.tab != Tab.FAVOURITES;
        this.search.visible = wanted;

        // Focus is dropped when the box goes away and never granted here. The menu deliberately does
        // not open in typing mode — see init — so a tab switch must not quietly put it there either.
        if (!wanted) this.setFocused(null);
    }

    /** What the grid should filter by: nothing at all on the tab with no box to type in. */
    private String activeQuery() {
        return this.tab == Tab.FAVOURITES ? "" : this.query;
    }

    private static Text tabLabel(Tab tab) {
        return switch (tab) {
            case FAVOURITES -> Text.translatable("screen.cataclysm.form_picker.favourites");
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
            case FAVOURITES -> FormCatalog.favourites(this.client == null ? null : this.client.world);
            case MOBS -> FormCatalog.mobs();
            case BLOCKS -> FormCatalog.blocks();
            case PLAYERS -> FormCatalog.knownPlayers(this.roster, this.characters);
        };

        String query = activeQuery();

        for (FormCatalog.Entry entry : source) {
            if (entry.matches(query)) {
                this.visible.add(entry);
            }
        }

        // Ranked, not just filtered. A plain substring match buries the thing you typed: searching
        // "cow" listed it below anything alphabetically earlier that merely contained the letters.
        // Exact name first, then names starting with it, then a word inside the name, then the rest.
        if (!query.isEmpty()) {
            this.visible.sort(Comparator
                    .comparingInt((FormCatalog.Entry entry) -> rank(entry, query))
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
        renderFooter(context, mouseX, mouseY);

        // Tracked and drawn after the grid so the popup escapes the grid's scissor box — it
        // deliberately hangs outside the panel.
        updateVariantPopup(mouseX, mouseY);
        renderVariantPopup(context, mouseX, mouseY);

        renderHoverTooltip(context, mouseX, mouseY);

        // Last of all, so it covers the variant popup as well as the grid — it was opened on top of
        // whichever of them was clicked, and a menu underneath the thing it belongs to is no menu.
        renderContext(context, mouseX, mouseY);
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
        boolean selected = this.chosen != null
                ? this.chosen.has(entry)
                : entry.form().equals(this.alreadySelected) || FormCatalog.isVariantOf(entry, this.alreadySelected);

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

        // Choosing: one of this mob's variants or this block's versions is chosen, if not the cell's own.
        if (this.chosen != null && !selected && this.chosen.hasSome(entry)) {
            context.getMatrices().push();
            context.getMatrices().translate(0.0F, 0.0F, 150.0F);
            context.fill(cellX + CELL - 7, cellY + 3, cellX + CELL - 3, cellY + 7, 0xFFC878FF);
            context.getMatrices().pop();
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

        // Not on the favourites tab. A starred form is already the exact one that was starred —
        // offering its siblings there would be offering to change the thing you just chose, and a
        // starred snowy wolf sprouting a menu of other wolves reads as the star not having taken.
        if (this.tab == Tab.FAVOURITES) {
            this.variantSource = null;
            this.variants = List.of();
            return;
        }

        // A popup belongs to its cell. Scrolling moves the cell out from under it, so any scroll —
        // wheel, scrollbar, keys, a search narrowing the list — closes it, and the next frame opens
        // the right one for whatever the pointer is over now, laid out against the new scroll.
        // Checked here rather than in each of those paths so none of them can be missed.
        if (this.variantSource != null && this.scrollPx != this.popupScroll) {
            this.variantSource = null;
            this.variants = List.of();
        }

        // While the pointer is over the popup, the grid underneath is none of its business. Without
        // this, hovering a variant asks the cell hidden behind it what its variants are — and if
        // that mob happens to have some, the popup swaps to a mob you cannot even see.
        if (inPopup(mouseX, mouseY)) return;

        FormCatalog.Entry hovered = entryAt(mouseX, mouseY);

        if (hovered != null) {
            // Asked once per cell, not per frame: a mob's variants are built as entries, previews
            // and all, and the answer cannot change while the pointer stays on the same cell.
            List<FormCatalog.Entry> options = hovered == this.variantSource
                    ? this.variants
                    : FormCatalog.variantsOf(hovered, this.client.world);

            if (!options.isEmpty()) {
                if (hovered != this.variantSource) {
                    this.variantSource = hovered;
                    this.popupColumns = columnsFor(options.size());
                    this.variants = centreDefault(options, this.popupColumns);
                    this.popupScroll = this.scrollPx;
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
    private List<FormCatalog.Entry> centreDefault(List<FormCatalog.Entry> options, int columns) {
        int rows = rowsFor(options.size(), columns);
        int middle = Math.min(centreIndex(columns, rows), options.size() - 1);

        List<FormCatalog.Entry> ordered = new ArrayList<>(options);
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
    private FormCatalog.Entry variantAt(int mouseX, int mouseY) {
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
            FormCatalog.Entry variant = this.variants.get(i);

            int[] cell = variantCell(i);
            int cellX = cell[0];
            int cellY = cell[1];

            boolean hovered = mouseX >= cellX && mouseX < cellX + CELL
                    && mouseY >= cellY && mouseY < cellY + CELL;
            // Highlighted only when the standing selection is exactly this one — the mob alone
            // matching would light up all sixteen sheep.
            boolean marked = this.chosen != null
                    ? this.chosen.has(variant)
                    : variant.form().equals(this.alreadySelected);

            this.theme.inset(context, cellX + 1, cellY + 1, CELL - 2, CELL - 2,
                    hovered ? this.theme.socketHover() : this.theme.socket());
            if (marked) {
                this.theme.mark(context, cellX, cellY, CELL, CELL);
            }

            if (variant.preview() != null) {
                drawMobPreview(context, variant.preview(), cellX, cellY, mouseX, mouseY);
            } else if (variant.form().kind() == MorphState.Kind.BLOCK) {
                // Drawn as the block itself, not its item: an item icon cannot tell a top slab from
                // a bottom one, or a wall sign from a standing one.
                // Clipped to its cell: a banner or a tall form must not spill over its neighbours.
                context.enableScissor(cellX + 1, cellY + 1, cellX + CELL - 1, cellY + CELL - 1);
                BlockFormRenderer.renderInGui(context, variant.form().blockState(), cellX, cellY, CELL);
                context.disableScissor();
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

    private static final int BUTTON_H = 12;

    /** Choosing only: select all on the left, deselect all on the right, as {x, y, w, h}. */
    private int[] footerButton(boolean selectAll) {
        Text label = Text.translatable(selectAll
                ? "screen.cataclysm.chaos_picker.select_all"
                : "screen.cataclysm.chaos_picker.deselect_all");
        int w = this.textRenderer.getWidth(label) + 10;
        int x = selectAll ? this.left + PADDING : this.left + PANEL_W - PADDING - w;
        return new int[] {x, this.gridY + GRID_H + 6, w, BUTTON_H};
    }

    private static boolean inside(int[] box, double mouseX, double mouseY) {
        return mouseX >= box[0] && mouseX < box[0] + box[2] && mouseY >= box[1] && mouseY < box[1] + box[3];
    }

    private void renderButton(DrawContext context, boolean selectAll, int mouseX, int mouseY) {
        int[] box = footerButton(selectAll);
        this.theme.raised(context, box[0], box[1], box[2], box[3]);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable(selectAll
                        ? "screen.cataclysm.chaos_picker.select_all"
                        : "screen.cataclysm.chaos_picker.deselect_all"),
                box[0] + box[2] / 2, box[1] + 2,
                inside(box, mouseX, mouseY) ? this.theme.title() : this.theme.label());
    }

    private void renderFooter(DrawContext context, int mouseX, int mouseY) {
        if (this.chosen != null) {
            renderButton(context, true, mouseX, mouseY);
            renderButton(context, false, mouseX, mouseY);
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("screen.cataclysm.chaos_picker.chosen", this.chosen.size()),
                    this.left + PANEL_W / 2, this.gridY + GRID_H + 8, this.theme.muted());
            return;
        }

        // An empty favourites tab is not a failed search, it is a tab nobody has filled in yet — so it
        // says how to fill it rather than reporting that nothing matched a query there is no box for.
        Text hint = this.visible.isEmpty()
                ? Text.translatable(this.tab == Tab.FAVOURITES
                        ? "screen.cataclysm.form_picker.no_favourites"
                        : "screen.cataclysm.form_picker.empty")
                : Text.translatable("screen.cataclysm.form_picker.hint", this.visible.size());

        context.drawCenteredTextWithShadow(this.textRenderer, hint,
                this.left + PANEL_W / 2, this.gridY + GRID_H + 8, this.theme.muted());
    }

    private void renderHoverTooltip(DrawContext context, int mouseX, int mouseY) {
        // Inside the popup the useful label is the variant's, not the row's.
        FormCatalog.Entry variant = variantAt(mouseX, mouseY);
        if (variant != null) {
            context.drawTooltip(this.textRenderer, this.chosen == null
                    ? List.of(variant.name())
                    : List.of(variant.name(), Text.translatable("screen.cataclysm.chaos_picker.every_variant")
                            .formatted(Formatting.DARK_GRAY)), mouseX, mouseY);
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
        // An open menu owns the next click wherever it lands: on it, act; anywhere else, dismiss and
        // let nothing else happen. Dismissing and picking in one click is how you pick by accident.
        if (this.context != null) {
            if (button == 0 && this.context.contains(mouseX, mouseY)) {
                MorphFavourites.toggle(this.context.favourite());
                this.context = null;

                if (this.client != null) {
                    this.client.getSoundManager().play(
                            PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }

                // The tab it changes is the one that shows it, so rebuild while it is open.
                if (this.tab == Tab.FAVOURITES) refilter();
                return true;
            }

            this.context = null;
            return true;
        }

        if (button == 1) {
            FormCatalog.Entry variant = variantAt((int) mouseX, (int) mouseY);
            if (variant != null && this.variantSource != null) {
                openContext((int) mouseX, (int) mouseY, MorphFavourites.Favourite.of(variant.form()));
                return true;
            }

            FormCatalog.Entry rightClicked = entryAt((int) mouseX, (int) mouseY);
            if (rightClicked != null) {
                openContext((int) mouseX, (int) mouseY, favouriteOf(rightClicked));
                return true;
            }
        }

        if (button == 0) {
            Tab clickedTab = tabAt((int) mouseX, (int) mouseY);
            if (clickedTab != null) {
                switchTab(clickedTab);
                return true;
            }

            if (this.chosen != null) {
                // Select all: everything this tab shows. Deselect all: every tab.
                if (inside(footerButton(true), mouseX, mouseY)) {
                    for (FormCatalog.Entry entry : this.visible) this.chosen.set(entry, true);
                    click();
                    return true;
                }
                if (inside(footerButton(false), mouseX, mouseY)) {
                    this.chosen.clear();
                    click();
                    return true;
                }
            }

            // The popup is drawn over the grid, so it gets first refusal on the click.
            FormCatalog.Entry variant = variantAt((int) mouseX, (int) mouseY);
            if (variant != null && this.variantSource != null) {
                if (this.chosen != null) {
                    if (Screen.hasControlDown()) {
                        // Every variant of this mob: in, or out if they all already are.
                        boolean every = this.variants.stream().allMatch(this.chosen::has);
                        for (FormCatalog.Entry each : this.variants) this.chosen.set(each, !every);
                    } else {
                        this.chosen.set(variant, !this.chosen.has(variant));
                    }
                    click();
                } else {
                    pickForm(variant.form(), variant.name());
                }
                return true;
            }

            if (inScrollbar((int) mouseX, (int) mouseY)) {
                this.draggingScrollbar = true;
                scrollToPointer(mouseY);
                return true;
            }

            FormCatalog.Entry clicked = entryAt((int) mouseX, (int) mouseY);
            if (clicked != null) {
                if (this.chosen != null) {
                    this.chosen.set(clicked, !this.chosen.has(clicked));
                    click();
                } else {
                    pick(clicked);
                }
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
        // A menu is the innermost thing on screen, so it is the first thing Escape should close.
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && this.context != null) {
            this.context = null;
            return true;
        }

        // The key that opened this closes it, and so does the one that opens the inventory — both
        // are "put this menu away" in every other context, and a picker you can only dismiss with
        // Escape makes you learn a third answer to a question you already know.
        //
        // Suppressed while the search box has the caret, or the letters bound to those keys could
        // not be typed into it. The box does not take focus on open, so this costs nothing until
        // somebody clicks into it, and then it does exactly what they expect.
        boolean typing = this.search != null && this.search.visible && this.search.isFocused();

        if (!typing && this.client != null) {
            KeyBinding secondary = PowerKeybindHandler.secondary();

            if ((secondary != null && secondary.matchesKey(keyCode, scanCode))
                    || this.client.options.inventoryKey.matchesKey(keyCode, scanCode)) {
                // A context menu is the innermost thing on screen; put that away first, the way
                // Escape does above, rather than closing the whole picker out from under it.
                if (this.context != null) {
                    this.context = null;
                } else {
                    this.close();
                }
                return true;
            }
        }

        if (keyCode == GLFW.GLFW_KEY_TAB) {
            Tab[] tabs = Tab.values();
            switchTab(tabs[(this.tab.ordinal() + 1) % tabs.length]);
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            int index = this.cursor >= 0 ? this.cursor : 0;
            if (index < this.visible.size()) {
                FormCatalog.Entry entry = this.visible.get(index);
                if (this.chosen != null) {
                    this.chosen.set(entry, !this.chosen.has(entry));
                    click();
                } else {
                    pick(entry);
                }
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

    /**
     * Opens the menu over whatever was right-clicked.
     *
     * <p>Nudged back inside the screen when it would hang off the right or bottom edge, which is what
     * every other menu in the game does and what everybody expects a right-click menu to do.</p>
     */
    private void openContext(int mouseX, int mouseY, MorphFavourites.Favourite favourite) {
        boolean starred = MorphFavourites.isStarred(favourite);
        Text label = Text.translatable(starred
                ? "screen.cataclysm.form_picker.unfavourite"
                : "screen.cataclysm.form_picker.favourite");

        int width = this.textRenderer.getWidth(label) + ContextMenu.PAD * 2;
        int x = Math.min(mouseX, this.width - width - 1);
        int y = Math.min(mouseY, this.height - ContextMenu.ROW_H - 1);

        this.context = new ContextMenu(favourite, label, x, y, width);
    }

    /** What starring this row would remember. A player is remembered by name; see MorphFavourites. */
    private static MorphFavourites.Favourite favouriteOf(FormCatalog.Entry entry) {
        return entry.playerName() != null
                ? MorphFavourites.Favourite.ofPlayer(entry.playerName(), entry.playerId())
                : MorphFavourites.Favourite.of(entry.form());
    }

    private void renderContext(DrawContext context, int mouseX, int mouseY) {
        if (this.context == null) return;

        int x = this.context.x();
        int y = this.context.y();
        int w = this.context.width();

        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, POPUP_Z);

        this.theme.raised(context, x, y, w, ContextMenu.ROW_H);

        boolean hovered = this.context.contains(mouseX, mouseY);
        context.drawTextWithShadow(this.textRenderer, this.context.label(),
                x + ContextMenu.PAD, y + 3,
                hovered ? this.theme.title() : this.theme.label());

        context.getMatrices().pop();
    }

    private void click() {
        if (this.client != null) {
            this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private void pick(FormCatalog.Entry entry) {
        PacketByteBuf buf = PacketByteBufs.create();

        if (entry.playerName() != null) {
            // Start the skin downloading now, on the way out of the menu, instead of when the change
            // begins. See PlayerFormPreview#preload for why browsing did not already do this.
            PlayerFormPreview.preload(entry.playerId(), entry.playerName());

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
