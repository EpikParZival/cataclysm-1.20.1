package parzival.cataclysm.character.build.power.morphing.block;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.BrewingStandBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BrewingStandBlockEntity;
import net.minecraft.block.entity.LockableContainerBlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.registry.Registries;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * What a block form holds: a shulker box's contents, a furnace's fuel and smelting, a brewing stand's
 * bottles.
 *
 * <h2>Carried, one of each</h2>
 * <p>A container block that keeps things of its own keeps them as a form too, and they go wherever
 * the wearer goes: fill your shulker box, walk off as it, and it is still full when somebody opens it
 * across the world. Each wearer has one of each block — one furnace, one smoker, one of each colour
 * of shulker box — kept as that block's own block entity, which never goes in the world
 * ("detached"). Anything whose block entity is a lockable container counts, so dispensers, hoppers
 * and modded crates come along; chests, barrels and ender chests do not, because those open onto
 * something else ({@code BlockFormUse}).</p>
 *
 * <h2>Machines run while worn</h2>
 * <p>Furnaces, smokers, blast furnaces and brewing stands are ticked with their own vanilla tick
 * every server tick for as long as they are worn, so they smelt and brew for real — and pause when
 * the wearer becomes something else, the way a furnace nobody is near would not. What that tick does
 * to its block (a furnace lighting, bottles appearing on a stand) lands on the worn state instead of
 * the world ({@code DetachedMachineMixin}), so the form lights up while it cooks.</p>
 *
 * <h2>Kept across restarts</h2>
 * <p>Saved per wearer in {@code cataclysm/block_form_contents.dat}, beside the morph state: when a
 * wearer leaves, at shutdown, and every half minute while any is in use. Nothing is dropped on
 * death — like an ender chest, it is the form's, not the body's.</p>
 */
public final class BlockFormContents {

    private static final String DATA_FILE = "cataclysm/block_form_contents.dat";
    private static final int SAVE_EVERY_TICKS = 20 * 30;

    /** Block entities in use, by wearer and block. */
    private static final Map<UUID, Map<Identifier, BlockEntity>> LIVE = new HashMap<>();
    /** Saved contents of everyone, live ones included as of the last save, by wearer then block id. */
    private static final Map<UUID, NbtCompound> SAVED = new HashMap<>();
    /** Whose each live block entity is. */
    private static final Map<BlockEntity, UUID> OWNERS = new IdentityHashMap<>();
    private static final Map<Block, Boolean> STORABLE = new ConcurrentHashMap<>();

    private BlockFormContents() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(BlockFormContents::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            save(server);
            LIVE.clear();
            SAVED.clear();
            OWNERS.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(BlockFormContents::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> park(handler.getPlayer().getUuid()));
    }

    /** Whether this block, worn, has contents of its own to open onto. */
    public static boolean isStorable(BlockState state) {
        Block block = state.getBlock();
        if (!(block instanceof BlockEntityProvider provider)) return false;
        if (block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof EnderChestBlock) return false;
        return STORABLE.computeIfAbsent(block, key -> {
            try {
                return provider.createBlockEntity(BlockPos.ORIGIN, state) instanceof LockableContainerBlockEntity;
            } catch (Throwable failed) {
                return false;
            }
        });
    }

    /** Whether this block runs by itself while worn. */
    private static boolean isMachine(BlockState state) {
        return state.getBlock() instanceof AbstractFurnaceBlock || state.getBlock() instanceof BrewingStandBlock
                || state.getBlock() instanceof net.minecraft.block.BeaconBlock;
    }

    /**
     * Opens the wearer's beacon on {@code user}: vanilla's beacon screen, onto the wearer's own carried
     * beacon, so its chosen powers and its payment are the wearer's wherever they set it down.
     */
    public static boolean openBeacon(ServerPlayerEntity user, ServerPlayerEntity wearer, BlockState worn) {
        BlockEntity beacon = contentsOf(wearer, worn, true);
        if (!(beacon instanceof NamedScreenHandlerFactory factory)) return false;
        return user.openHandledScreen(BlockFormUse.watched(factory, wearer, worn.getBlock(), false)).isPresent();
    }

    /**
     * Opens the wearer's own one of this block on {@code user}, through the block entity's own screen.
     *
     * @return whether a screen opened
     */
    public static boolean open(ServerPlayerEntity user, ServerPlayerEntity wearer, BlockState worn) {
        BlockEntity contents = contentsOf(wearer, worn, true);
        if (!(contents instanceof NamedScreenHandlerFactory factory)) return false;
        // A shulker box's lid lifts while it is looked into, like a chest's.
        boolean lidded = worn.getBlock() instanceof net.minecraft.block.ShulkerBoxBlock;
        return user.openHandledScreen(BlockFormUse.watched(factory, wearer, worn.getBlock(), lidded)).isPresent();
    }

    /** The wearer's carried one of {@code worn}'s block, for their own panel. */
    @Nullable
    public static BlockEntity carried(ServerPlayerEntity wearer, BlockState worn) {
        return contentsOf(wearer, worn, false);
    }

    /** Whether this block entity is somebody's carried one. Read by the machine and screen hooks. */
    public static boolean isDetached(BlockEntity blockEntity) {
        return !OWNERS.isEmpty() && OWNERS.containsKey(blockEntity);
    }

    /**
     * A carried machine has changed its own block — lit up, put out, a bottle set down. The form
     * takes the change instead of the world, if its wearer is still that block.
     */
    public static void onMachineChanged(BlockEntity blockEntity, BlockState changed) {
        UUID owner = OWNERS.get(blockEntity);
        World world = blockEntity.getWorld();
        if (owner == null || world == null || world.getServer() == null) return;

        ServerPlayerEntity wearer = world.getServer().getPlayerManager().getPlayer(owner);
        if (wearer == null) return;
        MorphState worn = MorphManager.get(wearer);
        if (worn.kind() != MorphState.Kind.BLOCK || worn.blockState().getBlock() != changed.getBlock()) return;

        BlockFormActions.change(wearer, changed, false);
    }

    /**
     * The wearer's one of {@code worn}'s block, made or restored on first use.
     *
     * @param rehome remake it at the wearer's current block if nobody is looking inside, so the
     *               sounds its screen plays (a shulker box's lid) come from where the wearer now is
     */
    @Nullable
    private static BlockEntity contentsOf(ServerPlayerEntity wearer, BlockState worn, boolean rehome) {
        Identifier id = Registries.BLOCK.getId(worn.getBlock());
        Map<Identifier, BlockEntity> mine = LIVE.computeIfAbsent(wearer.getUuid(), key -> new HashMap<>());
        BlockEntity live = mine.get(id);
        BlockPos here = wearer.getBlockPos();

        if (live != null && (!rehome || live.getPos().equals(here) || isBeingViewed(wearer.getServer(), live))) {
            live.setWorld(wearer.getWorld());
            return live;
        }

        NbtCompound saved = live != null ? live.createNbt() : savedFor(wearer.getUuid()).getCompound(id.toString());
        BlockEntity made = make(worn, here, saved);
        if (made == null) return live;

        if (live != null) OWNERS.remove(live);
        made.setWorld(wearer.getWorld());
        mine.put(id, made);
        OWNERS.put(made, wearer.getUuid());
        return made;
    }

    @Nullable
    private static BlockEntity make(BlockState worn, BlockPos pos, NbtCompound saved) {
        if (!(worn.getBlock() instanceof BlockEntityProvider provider)) return null;
        try {
            BlockEntity made = provider.createBlockEntity(pos, worn);
            if (made != null && !saved.isEmpty()) made.readNbt(saved);
            return made;
        } catch (Throwable failed) {
            Cataclysm.LOGGER.warn("[Morph] Could not make the carried contents of {}", worn.getBlock(), failed);
            return null;
        }
    }

    private static boolean isBeingViewed(@Nullable MinecraftServer server, BlockEntity contents) {
        if (server == null) return false;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.currentScreenHandler == player.playerScreenHandler) continue;
            for (var slot : player.currentScreenHandler.slots) {
                if (slot.inventory == contents) return true;
            }
        }
        return false;
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity wearer : server.getPlayerManager().getPlayerList()) {
            MorphState worn = MorphManager.get(wearer);
            if (worn.kind() != MorphState.Kind.BLOCK || !isMachine(worn.blockState())) continue;

            BlockState state = worn.blockState();
            BlockEntity machine = contentsOf(wearer, state, false);
            BlockPos at = machine == null ? null : machine.getPos();
            try {
                if (machine instanceof AbstractFurnaceBlockEntity furnace) {
                    AbstractFurnaceBlockEntity.tick(wearer.getWorld(), at, state, furnace);
                } else if (machine instanceof BrewingStandBlockEntity stand) {
                    BrewingStandBlockEntity.tick(wearer.getWorld(), at, state, stand);
                } else if (machine instanceof net.minecraft.block.entity.BeaconBlockEntity beacon
                        && BlockMorphHandler.isSnapped(wearer)) {
                    // Only set down: its pyramid is what is under it, read from where it stands, and
                    // its powers reach the players around it from there, every four seconds.
                    net.minecraft.block.entity.BeaconBlockEntity.tick(wearer.getWorld(),
                            BlockPos.ofFloored(wearer.getX(), wearer.getY() + 0.5D, wearer.getZ()), state, beacon);
                }
            } catch (RuntimeException failed) {
                Cataclysm.LOGGER.warn("[Morph] {}'s carried {} failed to tick", wearer.getName().getString(),
                        state.getBlock(), failed);
            }
        }

        if (!LIVE.isEmpty() && server.getTicks() % SAVE_EVERY_TICKS == 0) save(server);
    }

    /** Folds a leaving wearer's live contents into the saved ones and lets go of them. */
    private static void park(UUID wearer) {
        Map<Identifier, BlockEntity> mine = LIVE.remove(wearer);
        if (mine == null) return;
        NbtCompound saved = savedFor(wearer);
        mine.forEach((id, blockEntity) -> {
            saved.put(id.toString(), blockEntity.createNbt());
            OWNERS.remove(blockEntity);
        });
    }

    private static NbtCompound savedFor(UUID wearer) {
        return SAVED.computeIfAbsent(wearer, key -> new NbtCompound());
    }

    private static Path pathOf(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    private static void load(MinecraftServer server) {
        LIVE.clear();
        SAVED.clear();
        OWNERS.clear();
        Path path = pathOf(server);
        if (!Files.exists(path)) return;
        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;
            for (String key : root.getKeys()) {
                try {
                    SAVED.put(UUID.fromString(key), root.getCompound(key));
                } catch (IllegalArgumentException malformed) {
                    Cataclysm.LOGGER.warn("[Morph] Skipping malformed carried contents '{}'", key);
                }
            }
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Morph] Failed to load carried block contents from {}", path, e);
        }
    }

    private static void save(MinecraftServer server) {
        LIVE.forEach((wearer, mine) -> {
            NbtCompound saved = savedFor(wearer);
            mine.forEach((id, blockEntity) -> saved.put(id.toString(), blockEntity.createNbt()));
        });
        if (SAVED.isEmpty()) return;

        NbtCompound root = new NbtCompound();
        SAVED.forEach((wearer, saved) -> {
            if (!saved.isEmpty()) root.put(wearer.toString(), saved);
        });
        Path path = pathOf(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[Morph] Failed to save carried block contents to {}", path, e);
        }
    }
}
