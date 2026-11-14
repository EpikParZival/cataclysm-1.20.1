package parzival.cataclysm.character.build.power.morphing.block;

import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.FurnaceOutputSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BlockState;
import net.minecraft.text.Text;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * The wearer's own inventory screen while they are a crafting table or a furnace, with the block's
 * slots in a panel on its left.
 *
 * <p>What the block holds is what matters to the wearer: the grid and its result for a crafting
 * table — the same grid other people see, so something laid out by somebody else shows up here and
 * can be moved while they are still using it ({@link BlockFormCrafting}) — and the input, fuel and
 * output of a furnace, smoker or blast furnace, with its flame and arrow. The rest is the wearer's
 * inventory: armour, off hand, pockets and hotbar, where the vanilla screen has them. The two-by-two
 * crafting grid is left out; a crafting table has a bigger one.</p>
 *
 * <p>Opened by the inventory key ({@code InventoryKeyFormPanelMixin}), from a packet, because the
 * panel's slots live on the server.</p>
 */
public final class BlockFormPanelScreenHandler extends ScreenHandler {

    public enum Kind { CRAFTING, FURNACE }

    public static final ScreenHandlerType<BlockFormPanelScreenHandler> TYPE =
            new ExtendedScreenHandlerType<>(BlockFormPanelScreenHandler::new);

    public static void register() {
        Registry.register(Registries.SCREEN_HANDLER, Cataclysm.id("block_form_panel"), TYPE);
    }

    /** Where each kind's panel sits, from the left of the inventory screen, and how big it is. */
    public static final int CRAFTING_PANEL_WIDTH = 136;
    public static final int CRAFTING_PANEL_HEIGHT = 77;
    public static final int FURNACE_PANEL_WIDTH = 104;
    public static final int FURNACE_PANEL_HEIGHT = 86;
    public static final int PANEL_GAP = 4;

    private static final EquipmentSlot[] ARMOUR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final Kind kind;
    private final PlayerEntity player;
    private final PropertyDelegate progress;
    private final int panelSlots;

    @Nullable private final BlockFormCrafting.SharedGrid grid;
    @Nullable private final CraftingResultInventory result;

    /** The client's copy, built from the kind the server sent. */
    public BlockFormPanelScreenHandler(int syncId, PlayerInventory inventory, PacketByteBuf buf) {
        this(syncId, inventory, Kind.values()[buf.readByte()], null, null, null);
    }

    private BlockFormPanelScreenHandler(int syncId, PlayerInventory inventory, Kind kind,
                                        @Nullable BlockFormCrafting.SharedGrid grid,
                                        @Nullable Inventory furnace, @Nullable PropertyDelegate furnaceProgress) {
        super(TYPE, syncId);
        this.kind = kind;
        this.player = inventory.player;
        this.grid = grid;
        this.result = grid != null ? new CraftingResultInventory() : null;
        this.progress = furnaceProgress != null ? furnaceProgress : new ArrayPropertyDelegate(4);

        int left = -panelWidth(kind) - PANEL_GAP;
        if (kind == Kind.CRAFTING) {
            Inventory slots = grid != null ? grid : new SimpleInventory(9);
            Inventory output = result != null ? result : new SimpleInventory(1);
            addSlot(grid != null
                    ? new CraftingResultSlot(player, grid, output, 0, left + 102, 35)
                    : new OutputOnlySlot(output, 0, left + 102, 35));
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    addSlot(new Slot(slots, column + row * 3, left + 8 + column * 18, 17 + row * 18));
                }
            }
            panelSlots = 10;
        } else {
            Inventory slots = furnace != null ? furnace : new SimpleInventory(3);
            addSlot(new Slot(slots, 0, left + 12, 21));
            addSlot(new Slot(slots, 1, left + 12, 57) {
                @Override
                public boolean canInsert(ItemStack stack) {
                    return AbstractFurnaceBlockEntity.canUseAsFuel(stack) || stack.isOf(Items.BUCKET);
                }
            });
            addSlot(furnace != null ? new FurnaceOutputSlot(player, slots, 2, left + 72, 39) : new OutputOnlySlot(slots, 2, left + 72, 39));
            addProperties(progress);
            panelSlots = 3;
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        for (int i = 0; i < ARMOUR.length; i++) addSlot(new ArmourSlot(inventory, ARMOUR[i], 39 - i, 8, 8 + i * 18));
        addSlot(new Slot(inventory, 40, 77, 62) {
            @Override
            public Pair<Identifier, Identifier> getBackgroundSprite() {
                return Pair.of(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, PlayerScreenHandler.EMPTY_OFFHAND_ARMOR_SLOT);
            }
        });

        if (grid != null) {
            grid.listen(this);
            onContentChanged(grid);
        }
    }

    /** The server's, onto the wearer's shared grid. */
    public static BlockFormPanelScreenHandler crafting(int syncId, PlayerInventory inventory,
                                                      BlockFormCrafting.SharedGrid grid) {
        return new BlockFormPanelScreenHandler(syncId, inventory, Kind.CRAFTING, grid, null, null);
    }

    /** The server's, onto the wearer's carried furnace. */
    public static BlockFormPanelScreenHandler furnace(int syncId, PlayerInventory inventory, Inventory furnace,
                                                      PropertyDelegate progress) {
        return new BlockFormPanelScreenHandler(syncId, inventory, Kind.FURNACE, null, furnace, progress);
    }

    public Kind kind() {
        return kind;
    }

    public static int panelWidth(Kind kind) {
        return kind == Kind.CRAFTING ? CRAFTING_PANEL_WIDTH : FURNACE_PANEL_WIDTH;
    }

    public static int panelHeight(Kind kind) {
        return kind == Kind.CRAFTING ? CRAFTING_PANEL_HEIGHT : FURNACE_PANEL_HEIGHT;
    }

    /** How much of the fuel is left, out of 13 pixels of flame. */
    public int fuelProgress() {
        int total = progress.get(1);
        return progress.get(0) * 13 / (total == 0 ? 200 : total);
    }

    /** How far the item has cooked, out of 24 pixels of arrow. */
    public int cookProgress() {
        int done = progress.get(2);
        int total = progress.get(3);
        return total != 0 && done != 0 ? done * 24 / total : 0;
    }

    public boolean isBurning() {
        return progress.get(0) > 0;
    }

    @Override
    public void onContentChanged(Inventory inventory) {
        if (grid == null || inventory != grid || result == null) return;
        World world = player.getWorld();
        if (world.isClient || !(player instanceof ServerPlayerEntity serverPlayer) || world.getServer() == null) return;

        ItemStack made = ItemStack.EMPTY;
        Optional<CraftingRecipe> recipe = world.getServer().getRecipeManager().getFirstMatch(RecipeType.CRAFTING, grid, world);
        if (recipe.isPresent() && result.shouldCraftRecipe(world, serverPlayer, recipe.get())) {
            ItemStack crafted = recipe.get().craft(grid, world.getRegistryManager());
            if (crafted.isItemEnabled(world.getEnabledFeatures())) made = crafted;
        }
        result.setStack(0, made);
        setPreviousTrackedSlot(0, made);
        serverPlayer.networkHandler.sendPacket(new ScreenHandlerSlotUpdateS2CPacket(syncId, nextRevision(), 0, made));
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasStack()) return ItemStack.EMPTY;

        ItemStack moving = slot.getStack();
        ItemStack before = moving.copy();
        int playerStart = panelSlots;
        int playerEnd = panelSlots + 36;

        if (index < panelSlots) {
            // Out of the block into the pockets, the result one craft at a time as vanilla does it.
            if (!insertItem(moving, playerStart, playerEnd, true)) return ItemStack.EMPTY;
            slot.onQuickTransfer(moving, before);
        } else if (index < playerEnd) {
            boolean placed = kind == Kind.CRAFTING
                    ? insertItem(moving, 1, 10, false)
                    : (slots.get(1).canInsert(moving) && insertItem(moving, 1, 2, false)) || insertItem(moving, 0, 1, false);
            if (!placed) {
                boolean pockets = index < playerStart + 27;
                if (pockets ? !insertItem(moving, playerStart + 27, playerEnd, false)
                        : !insertItem(moving, playerStart, playerStart + 27, false)) {
                    return ItemStack.EMPTY;
                }
            }
        } else if (!insertItem(moving, playerStart, playerEnd, false)) {
            return ItemStack.EMPTY;
        }

        if (moving.isEmpty()) slot.setStack(ItemStack.EMPTY);
        else slot.markDirty();
        if (moving.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTakeItem(player, moving);
        return before;
    }

    @Override
    public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
        return !(slot instanceof CraftingResultSlot) && !(slot instanceof FurnaceOutputSlot)
                && !(slot instanceof OutputOnlySlot) && super.canInsertIntoSlot(stack, slot);
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        // Answered by BlockFormUse, which shuts this when the wearer stops being the block.
        return true;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (grid != null) grid.unlisten(this);
    }

    /** A result the client may take from and never put into. */
    private static final class OutputOnlySlot extends Slot {
        OutputOnlySlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return false;
        }
    }

    /** An armour slot as the vanilla inventory's: one piece, the right piece, and curses stay on. */
    private static final class ArmourSlot extends Slot {
        private final EquipmentSlot equipment;
        private final PlayerEntity owner;

        ArmourSlot(PlayerInventory inventory, EquipmentSlot equipment, int index, int x, int y) {
            super(inventory, index, x, y);
            this.equipment = equipment;
            this.owner = inventory.player;
        }

        @Override
        public void setStack(ItemStack stack) {
            owner.onEquipStack(equipment, getStack(), stack);
            super.setStack(stack);
        }

        @Override
        public int getMaxItemCount() {
            return 1;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return equipment == MobEntity.getPreferredEquipmentSlot(stack);
        }

        @Override
        public boolean canTakeItems(PlayerEntity player) {
            ItemStack stack = getStack();
            return stack.isEmpty() || player.isCreative() || !EnchantmentHelper.hasBindingCurse(stack);
        }

        @Override
        public Pair<Identifier, Identifier> getBackgroundSprite() {
            Identifier sprite = switch (equipment) {
                case HEAD -> PlayerScreenHandler.EMPTY_HELMET_SLOT_TEXTURE;
                case CHEST -> PlayerScreenHandler.EMPTY_CHESTPLATE_SLOT_TEXTURE;
                case LEGS -> PlayerScreenHandler.EMPTY_LEGGINGS_SLOT_TEXTURE;
                default -> PlayerScreenHandler.EMPTY_BOOTS_SLOT_TEXTURE;
            };
            return Pair.of(PlayerScreenHandler.BLOCK_ATLAS_TEXTURE, sprite);
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly BlockFormPanelScreenHandler
    // ------------------------------------------------------------------------------------------------

    /*
     * Opens the wearer's inventory with their block's panel beside it ({@link BlockFormPanelScreenHandler}).
     *
     * <p>C2S {@link #OPEN}, no payload, sent in place of opening the plain inventory while the client's
     * player is a block with a panel. What the panel shows is worked out here from what is worn, so a
     * client can only open the panel of the block it is.</p>
     */
    public static final Identifier OPEN = Cataclysm.id("form_panel");


    public static void registerOpening() {
        BlockFormPanelScreenHandler.register();
        ServerPlayNetworking.registerGlobalReceiver(OPEN, (server, player, handler, buf, sender) ->
                server.execute(() -> open(player)));
    }

    /**
     * Whether this block, worn, opens something of its own from its wearer's inventory key: a panel
     * beside the inventory for a crafting table or furnace, and the block's own screen for an
     * enchanting table (Enchancement's, where it is installed) or a beacon. Both sides ask.
     */
    public static boolean hasPanel(BlockState state) {
        return BlockFormCrafting.isCraftingTable(state) || state.getBlock() instanceof AbstractFurnaceBlock
                || state.getBlock() instanceof net.minecraft.block.EnchantingTableBlock
                || state.getBlock() instanceof net.minecraft.block.BeaconBlock;
    }

    private static void open(ServerPlayerEntity wearer) {
        MorphState worn = MorphManager.get(wearer);
        if (worn.kind() != MorphState.Kind.BLOCK || !hasPanel(worn.blockState())) return;
        BlockState state = worn.blockState();

        if (state.getBlock() instanceof net.minecraft.block.EnchantingTableBlock) {
            net.minecraft.server.world.ServerWorld world = wearer.getServerWorld();
            net.minecraft.util.math.BlockPos pos = wearer.getBlockPos();
            wearer.openHandledScreen(BlockFormUse.watched(new net.minecraft.screen.SimpleNamedScreenHandlerFactory(
                    (syncId, inventory, player) -> BlockFormUse.enchantingScreen(syncId, inventory,
                            net.minecraft.screen.ScreenHandlerContext.create(world, pos), wearer),
                    Text.translatable("container.enchant")), wearer, state.getBlock(), false));
            return;
        }
        if (state.getBlock() instanceof net.minecraft.block.BeaconBlock) {
            BlockFormContents.openBeacon(wearer, wearer, state);
            return;
        }

        BlockFormPanelScreenHandler.Kind kind = BlockFormCrafting.isCraftingTable(state)
                ? BlockFormPanelScreenHandler.Kind.CRAFTING
                : BlockFormPanelScreenHandler.Kind.FURNACE;
        if (kind == BlockFormPanelScreenHandler.Kind.FURNACE
                && !(BlockFormContents.carried(wearer, state) instanceof AbstractFurnaceBlockEntity)) {
            return;
        }

        ExtendedScreenHandlerFactory factory = new ExtendedScreenHandlerFactory() {
            @Override
            public void writeScreenOpeningData(ServerPlayerEntity player, PacketByteBuf buf) {
                buf.writeByte(kind.ordinal());
            }

            @Override
            public Text getDisplayName() {
                return state.getBlock().getName();
            }

            @Override
            public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
                if (kind == BlockFormPanelScreenHandler.Kind.CRAFTING) {
                    return BlockFormPanelScreenHandler.crafting(syncId, inventory, BlockFormCrafting.gridOf(wearer));
                }
                AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) BlockFormContents.carried(wearer, state);
                return BlockFormPanelScreenHandler.furnace(syncId, inventory, furnace,
                        furnace.propertyDelegate);
            }
        };
        wearer.openHandledScreen(BlockFormUse.watched(factory, wearer, state.getBlock(), false));
    }
}
