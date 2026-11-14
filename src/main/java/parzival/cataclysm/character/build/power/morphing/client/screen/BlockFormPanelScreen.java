package parzival.cataclysm.character.build.power.morphing.client.screen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormPanelScreenHandler;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormPanelScreenHandler.Kind;

/**
 * The wearer's inventory with their block's panel on the left ({@link BlockFormPanelScreenHandler}).
 *
 * <p>Drawn from vanilla's own textures so it looks like the screens it stands in for: the survival
 * inventory on the right with its two-by-two grid painted out, and on the left the working part of
 * the crafting table's or furnace's screen — grid, arrow and result, or input, flame, fuel, arrow and
 * output — in a panel of the same grey. The whole thing is centred, as the recipe book centres the
 * inventory beside it.</p>
 */
public final class BlockFormPanelScreen extends HandledScreen<BlockFormPanelScreenHandler> {

    private static final Identifier INVENTORY = new Identifier("textures/gui/container/inventory.png");
    private static final Identifier CRAFTING = new Identifier("textures/gui/container/crafting_table.png");
    private static final Identifier FURNACE = new Identifier("textures/gui/container/furnace.png");

    /** Where the panel's content starts inside it: past the border and the title. */
    private static final int PAD = 7;
    private static final int CONTENT_TOP = 16;

    private float mouseX;
    private float mouseY;

    public BlockFormPanelScreen(BlockFormPanelScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 176;
        this.backgroundHeight = 166;
        this.playerInventoryTitleY = this.backgroundHeight - 94;
    }

    private int panelWidth() {
        return BlockFormPanelScreenHandler.panelWidth(handler.kind());
    }

    private int panelLeft() {
        return this.x - panelWidth() - BlockFormPanelScreenHandler.PANEL_GAP;
    }

    @Override
    protected void init() {
        super.init();
        // Centre the panel and the inventory together.
        this.x = (this.width - this.backgroundWidth) / 2 + (panelWidth() + BlockFormPanelScreenHandler.PANEL_GAP) / 2;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        drawMouseoverTooltip(context, mouseX, mouseY);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        // The survival inventory, with its own little crafting grid painted over.
        context.drawTexture(INVENTORY, this.x, this.y, 0, 0, this.backgroundWidth, this.backgroundHeight);
        context.fill(this.x + 96, this.y + 16, this.x + 173, this.y + 57, 0xFFC6C6C6);
        // The wearer is a block, a block wide: drawn smaller than a player and kept inside the
        // portrait's window, which it otherwise spilled out of over the "Inventory" label.
        context.enableScissor(this.x + 26, this.y + 8, this.x + 75, this.y + 78);
        InventoryScreen.drawEntity(context, this.x + 51, this.y + 66, 20,
                (float) (this.x + 51) - this.mouseX, (float) (this.y + 66 - 30) - this.mouseY, this.client.player);
        context.disableScissor();

        int left = panelLeft();
        int top = this.y;
        Kind kind = handler.kind();
        drawPanel(context, left, top, panelWidth(), BlockFormPanelScreenHandler.panelHeight(kind));

        int contentX = left + PAD;
        int contentY = top + CONTENT_TOP;
        if (kind == Kind.CRAFTING) {
            // The crafting table's grid, arrow and big result slot, straight from its own screen.
            context.drawTexture(CRAFTING, contentX, contentY, 29, 16, 122, 54);
        } else {
            context.drawTexture(FURNACE, contentX, contentY, 51, 12, 90, 63);
            if (handler.isBurning()) {
                int flame = handler.fuelProgress();
                context.drawTexture(FURNACE, contentX + 5, contentY + 24 + 12 - flame, 176, 12 - flame, 14, flame + 1);
            }
            int cooked = handler.cookProgress();
            context.drawTexture(FURNACE, contentX + 28, contentY + 22, 176, 14, cooked + 1, 16);
        }
    }

    /** A panel in the vanilla screens' grey, with their black edge and bevel. */
    private static void drawPanel(DrawContext context, int left, int top, int width, int height) {
        int right = left + width;
        int bottom = top + height;
        context.fill(left + 1, top, right - 1, bottom, 0xFF000000);
        context.fill(left, top + 1, right, bottom - 1, 0xFF000000);
        context.fill(left + 1, top + 1, right - 1, bottom - 1, 0xFFFFFFFF);
        context.fill(left + 3, top + 3, right - 1, bottom - 1, 0xFF555555);
        context.fill(left + 3, top + 3, right - 3, bottom - 3, 0xFFC6C6C6);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        // Relative to the inventory's corner, so the panel's title sits left of it.
        context.drawText(this.textRenderer, this.title, panelLeft() - this.x + PAD, 5, 0x404040, false);
        context.drawText(this.textRenderer, this.playerInventoryTitle, this.playerInventoryTitleX,
                this.playerInventoryTitleY, 0x404040, false);
    }

    @Override
    protected boolean isClickOutsideBounds(double mouseX, double mouseY, int left, int top, int button) {
        boolean inPanel = mouseX >= panelLeft() && mouseX < panelLeft() + panelWidth()
                && mouseY >= this.y && mouseY < this.y + BlockFormPanelScreenHandler.panelHeight(handler.kind());
        return !inPanel && super.isClickOutsideBounds(mouseX, mouseY, left, top, button);
    }
}
