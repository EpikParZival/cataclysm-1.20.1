package parzival.cataclysm.character.build.power.morphing.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeMatcher;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.collection.DefaultedList;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * A crafting table form's grid, shared by everyone using it.
 *
 * <p>A real crafting table's grid belongs to whoever has it open, and empties back into their pockets
 * when they close it. A form's grid belongs to the form: somebody else can lay out a recipe in it,
 * and the wearer sees it in the panel beside their inventory ({@code BlockFormPanelScreenHandler})
 * and can move things round in it at the same time. Everyone's result follows the one grid, and taking
 * a result uses it up for everyone.</p>
 *
 * <p>Items left in it stay there when a screen closes. They come back to the wearer when they stop
 * being a crafting table, or leave: into their inventory, and at their feet if it is full.</p>
 */
public final class BlockFormCrafting {

    private static final Map<UUID, SharedGrid> GRIDS = new HashMap<>();

    private BlockFormCrafting() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BlockFormCrafting::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> giveBack(handler.getPlayer()));
    }

    /** Whether this block, worn, is a crafting table with a shared grid. */
    public static boolean isCraftingTable(BlockState state) {
        return state.isOf(Blocks.CRAFTING_TABLE);
    }

    /** The wearer's grid, made on first use. */
    public static SharedGrid gridOf(ServerPlayerEntity wearer) {
        return GRIDS.computeIfAbsent(wearer.getUuid(), key -> new SharedGrid());
    }

    /** Opens the wearer's crafting table on {@code user}: vanilla's screen, onto the shared grid. */
    public static void open(ServerPlayerEntity user, ServerPlayerEntity wearer, BlockState worn) {
        SharedGrid grid = gridOf(wearer);
        user.openHandledScreen(BlockFormUse.watched(new net.minecraft.screen.SimpleNamedScreenHandlerFactory(
                (syncId, inventory, player) -> new FormCraftingScreenHandler(syncId, inventory, grid),
                net.minecraft.text.Text.translatable("container.crafting")), wearer, worn.getBlock(), false));
    }

    private static void tick(MinecraftServer server) {
        if (GRIDS.isEmpty()) return;
        Iterator<Map.Entry<UUID, SharedGrid>> it = GRIDS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, SharedGrid> entry = it.next();
            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(entry.getKey());
            if (wearer == null) {
                it.remove();
                continue;
            }
            MorphState worn = MorphManager.get(wearer);
            if (worn.kind() == MorphState.Kind.BLOCK && isCraftingTable(worn.blockState())) continue;
            entry.getValue().returnTo(wearer);
            it.remove();
        }
    }

    private static void giveBack(ServerPlayerEntity wearer) {
        SharedGrid grid = GRIDS.remove(wearer.getUuid());
        if (grid != null) grid.returnTo(wearer);
    }

    /**
     * Nine slots every screen on the form reads and writes, telling each of them when they change so
     * each can work its result out again.
     */
    public static final class SharedGrid implements RecipeInputInventory {

        private final DefaultedList<ItemStack> stacks = DefaultedList.ofSize(9, ItemStack.EMPTY);
        private final Set<ScreenHandler> listeners = Collections.newSetFromMap(new WeakHashMap<>());

        public void listen(ScreenHandler handler) {
            listeners.add(handler);
        }

        public void unlisten(ScreenHandler handler) {
            listeners.remove(handler);
        }

        private void changed() {
            for (ScreenHandler handler : new ArrayList<>(listeners)) handler.onContentChanged(this);
        }

        void returnTo(ServerPlayerEntity wearer) {
            for (int i = 0; i < stacks.size(); i++) {
                ItemStack stack = stacks.get(i);
                if (!stack.isEmpty()) wearer.getInventory().offerOrDrop(stack);
                stacks.set(i, ItemStack.EMPTY);
            }
            changed();
        }

        @Override public int getWidth() { return 3; }
        @Override public int getHeight() { return 3; }
        @Override public List<ItemStack> getInputStacks() { return List.copyOf(stacks); }
        @Override public int size() { return stacks.size(); }

        @Override
        public boolean isEmpty() {
            for (ItemStack stack : stacks) {
                if (!stack.isEmpty()) return false;
            }
            return true;
        }

        @Override public ItemStack getStack(int slot) { return slot >= 0 && slot < size() ? stacks.get(slot) : ItemStack.EMPTY; }

        @Override
        public ItemStack removeStack(int slot, int amount) {
            ItemStack taken = Inventories.splitStack(stacks, slot, amount);
            if (!taken.isEmpty()) changed();
            return taken;
        }

        @Override public ItemStack removeStack(int slot) { return Inventories.removeStack(stacks, slot); }

        @Override
        public void setStack(int slot, ItemStack stack) {
            stacks.set(slot, stack);
            changed();
        }

        @Override public void markDirty() {}
        @Override public boolean canPlayerUse(PlayerEntity player) { return true; }
        @Override public void clear() { stacks.clear(); }

        @Override
        public void provideRecipeInputs(RecipeMatcher finder) {
            for (ItemStack stack : stacks) finder.addUnenchantedInput(stack);
        }
    }

    /**
     * Vanilla's crafting screen with its grid slots pointed at the shared grid.
     *
     * <p>Built on {@link CraftingScreenHandler} rather than beside it, so shift-clicking, the recipe
     * book and the client (which builds a plain crafting screen from the same slot layout) all work as
     * they do at a real table. Its own grid is made and never used; the slots that pointed at it are
     * swapped for slots onto the shared one. With no position to be at, it has nothing to drop its
     * grid into when it closes, which is what keeps the items in the table.</p>
     */
    public static final class FormCraftingScreenHandler extends CraftingScreenHandler {

        private final SharedGrid grid;
        private final CraftingResultInventory result = new CraftingResultInventory();
        private final PlayerEntity player;

        public FormCraftingScreenHandler(int syncId, PlayerInventory inventory, SharedGrid grid) {
            super(syncId, inventory, ScreenHandlerContext.EMPTY);
            this.grid = grid;
            this.player = inventory.player;

            replace(0, new CraftingResultSlot(player, grid, result, 0, 124, 35));
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    replace(1 + column + row * 3, new Slot(grid, column + row * 3, 30 + column * 18, 17 + row * 18));
                }
            }
            grid.listen(this);
            onContentChanged(grid);
        }

        private void replace(int index, Slot slot) {
            slot.id = index;
            slots.set(index, slot);
        }

        @Override
        public void onContentChanged(Inventory inventory) {
            if (inventory == grid) updateResult(this, player.getWorld(), player, grid, result);
        }

        @Override
        public void populateRecipeFinder(RecipeMatcher finder) {
            grid.provideRecipeInputs(finder);
        }

        @Override
        public void clearCraftingSlots() {
            grid.clear();
            result.clear();
        }

        @Override
        public boolean matches(Recipe<? super RecipeInputInventory> recipe) {
            return recipe.matches(grid, player.getWorld());
        }

        @Override
        public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
            return slot.inventory != result && super.canInsertIntoSlot(stack, slot);
        }

        @Override
        public void onClosed(PlayerEntity player) {
            super.onClosed(player);
            grid.unlisten(this);
        }
    }
}
