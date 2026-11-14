package parzival.cataclysm.character.build.power.morphing.block;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CandleCakeBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnchantingTableBlock;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.FletchingTableBlock;
import net.minecraft.block.TrappedChestBlock;
import net.minecraft.block.pattern.BlockPattern;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.EnderChestInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.Items;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphNetworking;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.ScreenHandler;

/**
 * Somebody using a block form the way they would use the block.
 *
 * <p>Right-clicking a player who is a block does what right-clicking the block would:</p>
 * <ul>
 *   <li><b>With something in hand</b> — a water bucket waterlogs it (and puts out a campfire), an
 *       empty bucket takes the water back, flint and steel or a fire charge lights a campfire or
 *       candle, an eye of ender goes into an end portal frame, and a ring completed by it opens the
 *       portal ({@link #itemUseOf}).</li>
 *   <li><b>By hand</b> — a wooden door or trapdoor opens, a fence gate swings, a lever flicks, a
 *       button goes in ({@link BlockFormToggles#byHand}). Iron doors stay shut, as they do.</li>
 *   <li><b>A chest or barrel</b> opens onto the wearer's own inventory — the three rows above their
 *       hotbar, which is exactly a chest's twenty-seven slots. Take what you like; they are a chest.</li>
 *   <li><b>An ender chest</b> opens onto the opener's own ender chest, as a real one does.</li>
 *   <li><b>A crafting table</b> opens onto its shared grid ({@link BlockFormCrafting}), which its wearer
 *       sees too.</li>
 *   <li><b>Anything with contents of its own</b> — shulker boxes, furnaces, brewing stands, hoppers,
 *       dispensers, iron chests — opens onto the wearer's carried one ({@link BlockFormContents}).</li>
 *   <li><b>Workstations</b> — stonecutter, loom, smithing table, grindstone, cartography table,
 *       anvils, enchanting table (reading the bookshelves around the wearer). Anything a block opens
 *       without a block entity comes along, so modded ones mostly work.</li>
 * </ul>
 *
 * <p>Looking inside shows: a chest's lid lifts for everyone watching, a barrel opens, and the
 * container's own sounds play, for as long as anybody has it open. A trapped chest gives off redstone
 * the way a real one does. Counted from who has a screen open each tick rather than from open and
 * close calls, so a screen that ends any other way (a disconnect, a death) cannot leave a lid stuck
 * open.</p>
 *
 * <p>The client half of the click answers too, for the hand to swing and the click to be sent; it
 * decides with the same {@link #canBeUsed}, from the form it can see.</p>
 */
public final class BlockFormUse {

    /** Wearers with somebody looking inside them, and how many. */
    private static Map<UUID, Integer> viewers = new HashMap<>();

    private BlockFormUse() {}

    public static void register() {
        UseEntityCallback.EVENT.register(BlockFormUse::onUse);
        ServerTickEvents.END_SERVER_TICK.register(BlockFormUse::tickViewers);
    }

    private static ActionResult onUse(PlayerEntity user, World world, Hand hand, Entity target,
                                      @Nullable EntityHitResult hit) {
        if (hand != Hand.MAIN_HAND || user.isSpectator()) return ActionResult.PASS;
        if (!(target instanceof PlayerEntity wearer) || wearer == user) return ActionResult.PASS;

        MorphState worn = MorphManager.get(wearer);
        if (worn.kind() != MorphState.Kind.BLOCK) return ActionResult.PASS;

        ItemStack held = user.getStackInHand(hand);
        BlockState withItem = itemUseOf(worn.blockState(), held, BlockMorphHandler.isSnapped(wearer));
        if (withItem == null && !canBeUsed(worn.blockState(), world, wearer)) return ActionResult.PASS;
        if (world.isClient) return ActionResult.SUCCESS;

        if (user instanceof ServerPlayerEntity serverUser && wearer instanceof ServerPlayerEntity serverWearer) {
            if (withItem != null) {
                useItem(serverUser, serverWearer, hand, held, worn.blockState(), withItem);
            } else {
                use(serverUser, serverWearer, worn.blockState());
            }
        }
        return ActionResult.SUCCESS;
    }

    /** Whether a click on this form does anything. Both sides ask, and have to agree. */
    public static boolean canBeUsed(BlockState worn, World world, PlayerEntity wearer) {
        if (BlockFormToggles.byHand(worn) != null) return true;

        Block block = worn.getBlock();
        if (block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof EnderChestBlock
                || block instanceof EnchantingTableBlock || block instanceof net.minecraft.block.BeaconBlock
                || block instanceof net.minecraft.block.BellBlock || BlockFormCrafting.isCraftingTable(worn)) {
            return true;
        }
        return BlockFormContents.isStorable(worn) || workstationOf(worn, world, wearer.getBlockPos()) != null;
    }

    /**
     * What an item in hand does to this form, or null if nothing: the same things it does to the
     * placed block. Both sides ask.
     *
     * @param setDown whether the wearer is set down; a walking form cannot be waterlogged
     */
    @Nullable
    public static BlockState itemUseOf(BlockState worn, ItemStack held, boolean setDown) {
        // Water stays where it is poured, so only a form set down in one place can hold it.
        if (setDown && held.isOf(Items.WATER_BUCKET) && worn.contains(Properties.WATERLOGGED)
                && !worn.get(Properties.WATERLOGGED)) {
            BlockState soaked = worn.with(Properties.WATERLOGGED, true);
            return worn.getBlock() instanceof CampfireBlock && soaked.contains(Properties.LIT)
                    ? soaked.with(Properties.LIT, false)
                    : soaked;
        }
        if (held.isOf(Items.BUCKET) && worn.contains(Properties.WATERLOGGED) && worn.get(Properties.WATERLOGGED)) {
            return worn.with(Properties.WATERLOGGED, false);
        }
        if ((held.isOf(Items.FLINT_AND_STEEL) || held.isOf(Items.FIRE_CHARGE))
                && (CampfireBlock.canBeLit(worn) || CandleBlock.canBeLit(worn) || CandleCakeBlock.canBeLit(worn))) {
            return worn.with(Properties.LIT, true);
        }
        // TNT lit has no state of its own to be; it is the fuse that changes (BlockFormRedstone).
        if ((held.isOf(Items.FLINT_AND_STEEL) || held.isOf(Items.FIRE_CHARGE))
                && worn.getBlock() instanceof net.minecraft.block.TntBlock) {
            return worn;
        }
        if (held.getItem() instanceof net.minecraft.item.ShovelItem && worn.getBlock() instanceof CampfireBlock
                && worn.contains(Properties.LIT) && worn.get(Properties.LIT)) {
            return worn.with(Properties.LIT, false);
        }
        if (held.isOf(Items.ENDER_EYE) && worn.getBlock() instanceof EndPortalFrameBlock
                && worn.contains(EndPortalFrameBlock.EYE) && !worn.get(EndPortalFrameBlock.EYE)) {
            return worn.with(EndPortalFrameBlock.EYE, true);
        }
        return null;
    }

    private static void useItem(ServerPlayerEntity user, ServerPlayerEntity wearer, Hand hand, ItemStack held,
                                BlockState worn, BlockState next) {
        if (worn.getBlock() instanceof net.minecraft.block.TntBlock) {
            if (BlockFormRedstone.isLit(wearer.getUuid())) return;
            BlockFormRedstone.light(wearer);
            if (held.isOf(Items.FLINT_AND_STEEL)) {
                held.damage(1, user, player -> player.sendToolBreakStatus(hand));
            } else if (!user.getAbilities().creativeMode) {
                held.decrement(1);
            }
            return;
        }
        if (!BlockFormActions.change(wearer, next, false)) return;
        World world = wearer.getWorld();
        BlockPos pos = wearer.getBlockPos();

        if (held.isOf(Items.WATER_BUCKET)) {
            // The bucket stays full: the water is the form's to hold, not the bucket's to lose.
            BlockFormSounds.playAt(wearer, SoundEvents.ITEM_BUCKET_EMPTY, 1.0F);
        } else if (held.getItem() instanceof net.minecraft.item.ShovelItem) {
            held.damage(1, user, player -> player.sendToolBreakStatus(hand));
        } else if (held.isOf(Items.BUCKET)) {
            user.setStackInHand(hand, ItemUsage.exchangeStack(held, user, new ItemStack(Items.WATER_BUCKET)));
            BlockFormSounds.playAt(wearer, SoundEvents.ITEM_BUCKET_FILL, 1.0F);
        } else if (held.isOf(Items.FLINT_AND_STEEL)) {
            held.damage(1, user, player -> player.sendToolBreakStatus(hand));
        } else if (held.isOf(Items.FIRE_CHARGE)) {
            if (!user.getAbilities().creativeMode) held.decrement(1);
        } else if (held.isOf(Items.ENDER_EYE)) {
            if (!user.getAbilities().creativeMode) held.decrement(1);
            // Vanilla's own: the eye's sound and sparkle, then the ring checked for completion.
            world.syncWorldEvent(1503, pos, 0);
            openEndPortal(world, pos);
        }
    }

    /**
     * What an eye of ender placed in a real frame does: if the frame's ring is now complete, fill it.
     * The ring is read through block patterns, which see set-down forms ({@code CachedBlockPositionFormMixin}),
     * so the ring can be all real frames bar this one, or have forms anywhere in it.
     */
    private static void openEndPortal(World world, BlockPos pos) {
        BlockPattern.Result ring = EndPortalFrameBlock.getCompletedFramePattern().searchAround(world, pos);
        if (ring == null) return;
        BlockPos corner = ring.getFrontTopLeft().add(-3, 0, -3);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                world.setBlockState(corner.add(x, 0, z), Blocks.END_PORTAL.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
        }
        world.syncGlobalEvent(1038, corner.add(1, 0, 1), 0);
    }

    private static void use(ServerPlayerEntity user, ServerPlayerEntity wearer, BlockState worn) {
        BlockState byHand = BlockFormToggles.byHand(worn);
        if (byHand != null) {
            if (BlockFormActions.change(wearer, byHand, false) && byHand.getBlock() instanceof net.minecraft.block.NoteBlock) {
                BlockFormRedstone.playNote(wearer, byHand, BlockPos.ofFloored(wearer.getBoundingBox().getCenter()));
            }
            return;
        }

        Block block = worn.getBlock();
        World world = wearer.getWorld();
        BlockPos pos = wearer.getBlockPos();

        if (block instanceof net.minecraft.block.BellBlock) {
            BlockFormRedstone.ring(wearer);
            return;
        }

        if (block instanceof ChestBlock || block instanceof BarrelBlock) {
            Inventory backpack = new Backpack(wearer.getInventory());
            open(user, wearer, block, true, new SimpleNamedScreenHandlerFactory((syncId, inventory, player) ->
                    GenericContainerScreenHandler.createGeneric9x3(syncId, inventory, backpack), block.getName()));
        } else if (block instanceof EnderChestBlock) {
            EnderChestInventory enderChest = user.getEnderChestInventory();
            // A real ender chest the opener used last would otherwise animate open across the world.
            enderChest.setActiveBlockEntity(null);
            open(user, wearer, block, true, new SimpleNamedScreenHandlerFactory((syncId, inventory, player) ->
                    GenericContainerScreenHandler.createGeneric9x3(syncId, inventory, enderChest),
                    Text.translatable("container.enderchest")));
        } else if (BlockFormCrafting.isCraftingTable(worn)) {
            BlockFormCrafting.open(user, wearer, worn);
        } else if (block instanceof net.minecraft.block.BeaconBlock) {
            BlockFormContents.openBeacon(user, wearer, worn);
        } else if (BlockFormContents.isStorable(worn)) {
            BlockFormContents.open(user, wearer, worn);
        } else if (block instanceof EnchantingTableBlock) {
            open(user, wearer, block, false, new SimpleNamedScreenHandlerFactory((syncId, inventory, player) ->
                    enchantingScreen(syncId, inventory, ScreenHandlerContext.create(world, pos), wearer),
                    Text.translatable("container.enchant")));
        } else {
            NamedScreenHandlerFactory workstation = workstationOf(worn, world, pos);
            if (workstation != null) open(user, wearer, block, false, workstation);
        }
    }

    /**
     * The enchanting table's screen: Enchancement's, when it is installed with its table overhaul on,
     * else vanilla's — onto the wearer's shared slots ({@link BlockFormEnchanting}), so whoever opens
     * it sees what is already in it. Enchancement swaps its screen in only for a real table's block
     * entity, which a form does not have, so it is made here by name.
     */
    static net.minecraft.screen.ScreenHandler enchantingScreen(int syncId, PlayerInventory inventory,
                                                               ScreenHandlerContext context, ServerPlayerEntity wearer) {
        return BlockFormEnchanting.share(enchantingScreen(syncId, inventory, context), wearer);
    }

    private static net.minecraft.screen.ScreenHandler enchantingScreen(int syncId, PlayerInventory inventory,
                                                                       ScreenHandlerContext context) {
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("enchancement")) {
            try {
                Class<?> config = Class.forName("moriyashiine.enchancement.common.ModConfig");
                if (config.getField("overhaulEnchantingTable").getBoolean(null)) {
                    return (net.minecraft.screen.ScreenHandler) Class
                            .forName("moriyashiine.enchancement.common.screenhandlers.EnchantingTableScreenHandler")
                            .getConstructor(int.class, PlayerInventory.class, ScreenHandlerContext.class)
                            .newInstance(syncId, inventory, context);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failed) {
                parzival.cataclysm.Cataclysm.LOGGER.warn("[BlockForm] Enchancement's enchanting screen could not be "
                        + "made; using vanilla's", failed);
            }
        }
        return new EnchantmentScreenHandler(syncId, inventory, context);
    }

    private static void open(ServerPlayerEntity user, ServerPlayerEntity wearer, Block block, boolean lidded,
                             NamedScreenHandlerFactory factory) {
        user.openHandledScreen(BlockFormUse.watched(factory, wearer, block, lidded));
    }

    /**
     * The screen a block with no block entity opens: vanilla's workstations, and modded ones built
     * the same way. Not the fletching table, which inherits the crafting table's screen and never
     * shows it.
     */
    @Nullable
    private static NamedScreenHandlerFactory workstationOf(BlockState worn, World world, BlockPos pos) {
        Block block = worn.getBlock();
        if (block instanceof BlockEntityProvider || block instanceof FletchingTableBlock) return null;
        try {
            return worn.createScreenHandlerFactory(world, pos);
        } catch (RuntimeException failed) {
            return null;
        }
    }

    /** How many are looking inside the wearer right now: a trapped chest's redstone. */
    public static int viewersOf(UUID wearer) {
        return viewers.getOrDefault(wearer, 0);
    }

    private static void tickViewers(MinecraftServer server) {
        Map<UUID, Integer> now = new HashMap<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            BlockFormUse.Watch watch = BlockFormUse.watchOf(player.currentScreenHandler);
            if (watch != null && watch.lidded()) now.merge(watch.wearer(), 1, Integer::sum);
        }
        if (now.isEmpty() && viewers.isEmpty()) return;

        Set<UUID> everyone = new HashSet<>(viewers.keySet());
        everyone.addAll(now.keySet());
        Map<UUID, Integer> before = viewers;
        viewers = now;

        for (UUID id : everyone) {
            int was = before.getOrDefault(id, 0);
            int is = now.getOrDefault(id, 0);
            if (was == is) continue;

            ServerPlayerEntity wearer = server.getPlayerManager().getPlayer(id);
            if (wearer == null) continue;
            MorphState worn = MorphManager.get(wearer);
            if (worn.kind() != MorphState.Kind.BLOCK) continue;

            if (was == 0 || is == 0) lookedInside(wearer, worn.blockState(), is > 0);
            if (worn.blockState().getBlock() instanceof TrappedChestBlock) BlockFormAnchors.powerChanged(wearer);
        }
    }

    /** The first to look inside, or the last to stop: the lid, the door, the sound. */
    private static void lookedInside(ServerPlayerEntity wearer, BlockState worn, boolean open) {
        Block block = worn.getBlock();
        if (block instanceof BarrelBlock && worn.contains(Properties.OPEN)) {
            BlockFormActions.change(wearer, worn.with(Properties.OPEN, open), false);
            return;
        }
        if (block instanceof EnderChestBlock) {
            BlockFormSounds.playAt(wearer, open ? SoundEvents.BLOCK_ENDER_CHEST_OPEN : SoundEvents.BLOCK_ENDER_CHEST_CLOSE, 0.5F);
        } else if (block instanceof ChestBlock) {
            BlockFormSounds.playAt(wearer, open ? SoundEvents.BLOCK_CHEST_OPEN : SoundEvents.BLOCK_CHEST_CLOSE, 0.5F);
        } else if (!(block instanceof net.minecraft.block.ShulkerBoxBlock)) {
            // A shulker box plays its own sound as its screen opens; only its lid is this.
            return;
        }
        MorphNetworking.broadcastIllusion(wearer, MorphNetworking.ILLUSION_LID_OPEN, open);
    }

    /**
     * The three rows above the hotbar, as a chest's twenty-seven slots. Every read and write goes
     * straight to the wearer's inventory, so their own screen shows what is taken as it goes.
     */
    private record Backpack(PlayerInventory inventory) implements Inventory {

        private static final int FIRST = PlayerInventory.getHotbarSize();
        private static final int SIZE = 27;

        @Override
        public int size() {
            return SIZE;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < SIZE; i++) {
                if (!getStack(i).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getStack(int slot) {
            return inventory.getStack(FIRST + slot);
        }

        @Override
        public ItemStack removeStack(int slot, int amount) {
            return inventory.removeStack(FIRST + slot, amount);
        }

        @Override
        public ItemStack removeStack(int slot) {
            return inventory.removeStack(FIRST + slot);
        }

        @Override
        public void setStack(int slot, ItemStack stack) {
            inventory.setStack(FIRST + slot, stack);
        }

        @Override
        public void markDirty() {
            inventory.markDirty();
        }

        @Override
        public boolean canPlayerUse(PlayerEntity player) {
            // Answered for the whole screen by BlockFormUse.
            return true;
        }

        @Override
        public void clear() {
            for (int i = 0; i < SIZE; i++) setStack(i, ItemStack.EMPTY);
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly BlockFormUse
    // ------------------------------------------------------------------------------------------------

    /*
     * Screens opened on somebody wearing a block, and whether they are still usable.
     *
     * <p>Every container and workstation checks that its block is still where it was opened —
     * {@code world.getBlockEntity(pos) == this}, {@code world.getBlockState(pos).isOf(CRAFTING_TABLE)} —
     * and a block form is not in the world, so each of them would close the moment it opened. Rather
     * than teach every one of them about block forms, the handlers opened here are remembered, and the
     * server's "is this screen still usable" question is answered for them instead
     * ({@code ServerScreenFormUseMixin}): usable while the wearer is still online, still that block, and
     * within the eight blocks a real one allows. Walk away, or stop being the chest, and it shuts.</p>
     *
     * <p>Held weakly: a closed screen is forgotten when its handler is.</p>
     */
    /**
     * Who a screen was opened on and as what.
     *
     * @param lidded whether it counts as looking inside — the chest's lid, the barrel's door — for
     *               {@code BlockFormUse}'s viewers
     */
    public record Watch(UUID wearer, Block block, boolean lidded) {}

    private static final Map<ScreenHandler, Watch> WATCHED = new WeakHashMap<>();

    /** How far a real container stays open from: eight blocks. */
    private static final double REACH_SQUARED = 64.0D;


    /**
     * {@code factory}, remembering every screen it makes as one opened on {@code wearer}.
     *
     * <p>The screen is caught as it is made, rather than read back off the player afterwards, so it
     * does not matter what else runs between the two.</p>
     *
     * <p>A factory that sends extra opening data (Fabric's extended screens, which modded containers
     * use) keeps sending it.</p>
     */
    public static NamedScreenHandlerFactory watched(NamedScreenHandlerFactory factory, ServerPlayerEntity wearer,
                                                    Block block, boolean lidded) {
        Watch watch = new Watch(wearer.getUuid(), block, lidded);
        if (factory instanceof ExtendedScreenHandlerFactory extended) {
            return new ExtendedScreenHandlerFactory() {
                @Override
                public void writeScreenOpeningData(ServerPlayerEntity player, PacketByteBuf buf) {
                    extended.writeScreenOpeningData(player, buf);
                }

                @Override
                public Text getDisplayName() {
                    return extended.getDisplayName();
                }

                @Override
                public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
                    return remember(extended.createMenu(syncId, inventory, player), watch);
                }
            };
        }
        return new NamedScreenHandlerFactory() {
            @Override
            public Text getDisplayName() {
                return factory.getDisplayName();
            }

            @Override
            public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
                return remember(factory.createMenu(syncId, inventory, player), watch);
            }
        };
    }

    @Nullable
    private static ScreenHandler remember(@Nullable ScreenHandler handler, Watch watch) {
        if (handler != null) WATCHED.put(handler, watch);
        return handler;
    }

    @Nullable
    public static Watch watchOf(@Nullable ScreenHandler handler) {
        return handler == null || WATCHED.isEmpty() ? null : WATCHED.get(handler);
    }

    /** Whether a watched screen may stay open, or null for one that is not watched. */
    @Nullable
    public static Boolean canUse(ScreenHandler handler, PlayerEntity user) {
        Watch watch = watchOf(handler);
        if (watch == null || !(user instanceof ServerPlayerEntity viewer) || viewer.getServer() == null) return null;

        ServerPlayerEntity wearer = viewer.getServer().getPlayerManager().getPlayer(watch.wearer());
        if (wearer == null || wearer.isRemoved() || !wearer.isAlive() || wearer.getWorld() != viewer.getWorld()) {
            return shut(handler, "its wearer is gone");
        }
        MorphState worn = MorphManager.get(wearer);
        if (worn.kind() != MorphState.Kind.BLOCK || worn.blockState().getBlock() != watch.block()) {
            return shut(handler, "its wearer is no longer " + watch.block());
        }
        return viewer.squaredDistanceTo(wearer) <= REACH_SQUARED || shut(handler, "it is out of reach");
    }

    /** Says once, in the log, why a screen on a form is being shut, so a screen that shuts is never a guess. */
    private static boolean shut(ScreenHandler handler, String why) {
        if (SHUT.add(handler)) parzival.cataclysm.Cataclysm.LOGGER.info("[BlockForm] Closing a screen on a form: {}", why);
        return false;
    }

    private static final java.util.Set<ScreenHandler> SHUT =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());
}
