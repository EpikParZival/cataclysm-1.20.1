package parzival.cataclysm.egghunt.events;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.entity.vehicle.StorageMinecartEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLong;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.egghunt.EggHunt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public final class DragonEggTracker {
    private static final int PLACEMENT_REFRESH_RADIUS = 3;
    private static final int TELEPORT_REFRESH_RADIUS = 18;
    private static final int BREAK_REFRESH_RADIUS = 3;
    private static final int MAX_BLOCK_POS_CHECKS_PER_TICK = 8_000;

    private static final int COMPASS_REFRESH_TICKS = 20 * 5;

    private static final String DATA_FILE = "cataclysm/egg_tracker.dat";

    /** Debounce for the save — the sets change in bursts while someone is moving the egg around. */
    private static final int SAVE_DEBOUNCE_TICKS = 20 * 10;

    private static final Map<RegistryKey<World>, Set<BlockPos>> PLACED_EGGS = new HashMap<>();
    private static final Map<RegistryKey<World>, Set<BlockPos>> CONTAINER_EGGS = new HashMap<>();

    /**
     * Dropped egg entity UUID → the last position we actually saw it at. The position is what makes
     * this survive an unloaded chunk: {@code world.getEntity(uuid)} returns null for an entity whose
     * chunk isn't loaded, which is indistinguishable from "it no longer exists".
     */
    private static final Map<RegistryKey<World>, Map<UUID, BlockPos>> DROPPED_EGG_ENTITIES = new HashMap<>();
    private static final Queue<PendingBlockScan> PENDING_BLOCK_SCANS = new ArrayDeque<>();

    private static Optional<GlobalPos> compassTarget = Optional.empty();
    private static long nextCompassRefreshTick = 0L;
    private static boolean stateDirty = false;
    private static long nextSaveTick = 0L;

    private DragonEggTracker() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(DragonEggTracker::onServerTick);

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerWorld serverWorld)) return;

            untrackContainer(serverWorld, pos);

            if (state.isOf(Blocks.DRAGON_EGG)) {
                untrackPlacedEgg(serverWorld, pos);
                requestBlockRefresh(serverWorld, pos, BREAK_REFRESH_RADIUS);
                EggHuntHandler.markEggStateDirty(serverWorld.getServer());
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClient() || !(world instanceof ServerWorld serverWorld)) {
                return ActionResult.PASS;
            }

            BlockPos clickedPos = hitResult.getBlockPos();
            ItemStack heldStack = player.getStackInHand(hand);

            if (containsDragonEgg(heldStack)) {
                requestBlockRefresh(serverWorld, clickedPos, PLACEMENT_REFRESH_RADIUS);

                BlockPos placedPos = clickedPos.offset(hitResult.getSide());
                requestBlockRefresh(serverWorld, placedPos, PLACEMENT_REFRESH_RADIUS);
                EggHuntHandler.markEggStateDirty(serverWorld.getServer());
            } else if (world.getBlockState(clickedPos).isOf(Blocks.DRAGON_EGG)) {
                trackPlacedEgg(serverWorld, clickedPos);
                requestBlockRefresh(serverWorld, clickedPos, TELEPORT_REFRESH_RADIUS);
                EggHuntHandler.markEggStateDirty(serverWorld.getServer());
            }

            return ActionResult.PASS;
        });
    }

    public static void clear() {
        PLACED_EGGS.clear();
        CONTAINER_EGGS.clear();
        DROPPED_EGG_ENTITIES.clear();
        PENDING_BLOCK_SCANS.clear();
        compassTarget = Optional.empty();
        nextCompassRefreshTick = 0L;
        stateDirty = false;
        nextSaveTick = 0L;
    }

    public static Optional<GlobalPos> getCompassTarget() {
        return compassTarget;
    }

    public static void forceCompassRefresh(MinecraftServer server) {
        compassTarget = findBestCompassTarget(server);
        nextCompassRefreshTick = server.getTicks() + COMPASS_REFRESH_TICKS;

        if (compassTarget.isPresent()) {
            EggHuntHandler.onEggTargetAvailable(server);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        processPendingBlockScans(server);
        tickCompassTarget(server);
        tickStateSave(server);
    }

    private static void tickStateSave(MinecraftServer server) {
        if (!stateDirty || server.getTicks() < nextSaveTick) return;

        saveState(server);
        stateDirty = false;
        nextSaveTick = server.getTicks() + SAVE_DEBOUNCE_TICKS;
    }

    private static void markStateDirty() {
        stateDirty = true;
    }

    private static void processPendingBlockScans(MinecraftServer server) {
        if (PENDING_BLOCK_SCANS.isEmpty()) return;

        long currentTick = server.getTicks();
        int checkedThisTick = 0;

        while (!PENDING_BLOCK_SCANS.isEmpty() && checkedThisTick < MAX_BLOCK_POS_CHECKS_PER_TICK) {
            PendingBlockScan scan = PENDING_BLOCK_SCANS.peek();
            if (scan == null || currentTick < scan.dueTick()) return;

            ServerWorld world = server.getWorld(scan.worldKey());
            if (world == null) {
                PENDING_BLOCK_SCANS.remove();
                continue;
            }

            checkedThisTick += scanPlacedEggBlocks(world, scan);

            if (scan.finished()) {
                PENDING_BLOCK_SCANS.remove();
            }
        }
    }

    private static void tickCompassTarget(MinecraftServer server) {
        long currentTick = server.getTicks();
        if (currentTick < nextCompassRefreshTick) return;

        compassTarget = findBestCompassTarget(server);
        nextCompassRefreshTick = currentTick + COMPASS_REFRESH_TICKS;

        if (compassTarget.isPresent()) {
            EggHuntHandler.onEggTargetAvailable(server);
        }
    }

    private static Optional<GlobalPos> findBestCompassTarget(MinecraftServer server) {
        Optional<GlobalPos> holderTarget = findPlayerHolderTarget(server);
        if (holderTarget.isPresent()) return holderTarget;

        Optional<GlobalPos> droppedTarget = findDroppedEggTarget(server);
        if (droppedTarget.isPresent()) return droppedTarget;

        Optional<GlobalPos> placedTarget = findPlacedEggTarget(server);
        if (placedTarget.isPresent()) return placedTarget;

        return findContainerEggTarget(server);
    }

    private static Optional<GlobalPos> findPlayerHolderTarget(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (playerIsCarryingEgg(player)) {
                return Optional.of(GlobalPos.create(player.getWorld().getRegistryKey(), player.getBlockPos()));
            }
        }

        return Optional.empty();
    }

    private static Optional<GlobalPos> findDroppedEggTarget(MinecraftServer server) {
        for (Map.Entry<RegistryKey<World>, Map<UUID, BlockPos>> entry : DROPPED_EGG_ENTITIES.entrySet()) {
            ServerWorld world = server.getWorld(entry.getKey());
            if (world == null) continue;

            Iterator<Map.Entry<UUID, BlockPos>> iterator = entry.getValue().entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<UUID, BlockPos> tracked = iterator.next();
                BlockPos lastKnown = tracked.getValue();

                // Out of view: the entity can't be resolved, but that says nothing about whether it
                // still exists. Keep pointing at where we last saw it.
                if (!world.isChunkLoaded(lastKnown)) {
                    return Optional.of(GlobalPos.create(world.getRegistryKey(), lastKnown));
                }

                if (!(world.getEntity(tracked.getKey()) instanceof ItemEntity itemEntity)
                        || itemEntity.isRemoved()
                        || !containsDragonEgg(itemEntity.getStack())) {
                    iterator.remove();
                    markStateDirty();
                    continue;
                }

                BlockPos current = itemEntity.getBlockPos();
                if (!current.equals(lastKnown)) {
                    tracked.setValue(current);
                    markStateDirty();
                }

                return Optional.of(GlobalPos.create(world.getRegistryKey(), current));
            }
        }

        return Optional.empty();
    }

    private static Optional<GlobalPos> findPlacedEggTarget(MinecraftServer server) {
        for (Map.Entry<RegistryKey<World>, Set<BlockPos>> entry : PLACED_EGGS.entrySet()) {
            ServerWorld world = server.getWorld(entry.getKey());
            if (world == null) continue;

            Iterator<BlockPos> iterator = entry.getValue().iterator();
            while (iterator.hasNext()) {
                BlockPos pos = iterator.next();

                // An unloaded chunk reads as air through getBlockState's force-load path only after
                // paying to load it, and any hiccup there would evict a perfectly good egg forever.
                // Trust the record instead until we can actually see the block.
                if (!world.isChunkLoaded(pos)) {
                    return Optional.of(GlobalPos.create(world.getRegistryKey(), pos));
                }

                if (!world.getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                    iterator.remove();
                    markStateDirty();
                    continue;
                }

                return Optional.of(GlobalPos.create(world.getRegistryKey(), pos));
            }
        }

        return Optional.empty();
    }

    private static Optional<GlobalPos> findContainerEggTarget(MinecraftServer server) {
        for (Map.Entry<RegistryKey<World>, Set<BlockPos>> entry : CONTAINER_EGGS.entrySet()) {
            ServerWorld world = server.getWorld(entry.getKey());
            if (world == null) continue;

            Iterator<BlockPos> iterator = entry.getValue().iterator();
            while (iterator.hasNext()) {
                BlockPos pos = iterator.next();

                if (!world.isChunkLoaded(pos)) {
                    return Optional.of(GlobalPos.create(world.getRegistryKey(), pos));
                }

                BlockEntity blockEntity = world.getBlockEntity(pos);

                if (!(blockEntity instanceof Inventory inventory) || !inventoryHasEgg(inventory)) {
                    iterator.remove();
                    markStateDirty();
                    continue;
                }

                return Optional.of(GlobalPos.create(world.getRegistryKey(), pos));
            }
        }

        return Optional.empty();
    }

    public static void requestBlockRefresh(ServerWorld world, BlockPos center, int radius) {
        int safeRadius = Math.max(1, radius);
        PENDING_BLOCK_SCANS.add(new PendingBlockScan(
                world.getRegistryKey(),
                center.toImmutable(),
                safeRadius,
                world.getServer().getTicks() + 1L
        ));
    }

    private static int scanPlacedEggBlocks(ServerWorld world, PendingBlockScan scan) {
        if (!scan.initialized()) {
            Set<BlockPos> placedEggs = PLACED_EGGS.computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>());
            int clearRadius = scan.radius() + 2;
            placedEggs.removeIf(pos -> isWithinDistance(pos, scan.center(), clearRadius));
            scan.initialize();
        }

        Set<BlockPos> placedEggs = PLACED_EGGS.computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>());
        int checked = 0;

        while (!scan.finished() && checked < MAX_BLOCK_POS_CHECKS_PER_TICK) {
            BlockPos pos = scan.nextPos();
            if (world.getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                placedEggs.add(pos.toImmutable());
            }
            checked++;
        }

        return checked;
    }

    public static void trackPlacedEgg(ServerWorld world, BlockPos pos) {
        PLACED_EGGS.computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>()).add(pos.toImmutable());
        markStateDirty();
        forceCompassRefresh(world.getServer());
    }

    public static void untrackPlacedEgg(ServerWorld world, BlockPos pos) {
        Set<BlockPos> positions = PLACED_EGGS.get(world.getRegistryKey());
        if (positions != null && positions.remove(pos)) {
            markStateDirty();
        }
    }

    public static void updateContainer(ServerWorld world, BlockPos pos, Inventory inventory) {
        if (inventoryHasEgg(inventory)) {
            if (CONTAINER_EGGS.computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>()).add(pos.toImmutable())) {
                markStateDirty();
            }
        } else {
            untrackContainer(world, pos);
        }
    }

    public static void untrackContainer(ServerWorld world, BlockPos pos) {
        Set<BlockPos> positions = CONTAINER_EGGS.get(world.getRegistryKey());
        if (positions != null && positions.remove(pos)) {
            markStateDirty();
        }
    }

    public static void updateDroppedEgg(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;

        if (containsDragonEgg(entity.getStack()) && !entity.isRemoved()) {
            BlockPos previous = DROPPED_EGG_ENTITIES
                    .computeIfAbsent(world.getRegistryKey(), ignored -> new HashMap<>())
                    .put(entity.getUuid(), entity.getBlockPos());

            if (previous == null) {
                markStateDirty();
                EggHuntHandler.markEggStateDirty(world.getServer());
                forceCompassRefresh(world.getServer());
            } else if (!previous.equals(entity.getBlockPos())) {
                markStateDirty();
            }
        } else if (isDroppedEggTracked(entity)) {
            untrackDroppedEgg(entity);
        }
    }

    public static boolean isDroppedEggTracked(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return false;
        Map<UUID, BlockPos> tracked = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        return tracked != null && tracked.containsKey(entity.getUuid());
    }

    public static void untrackDroppedEgg(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;

        Map<UUID, BlockPos> tracked = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        if (tracked != null && tracked.remove(entity.getUuid()) != null) {
            markStateDirty();
            EggHuntHandler.markEggStateDirty(world.getServer());
        }
    }

    public static boolean isPlayerNearKnownEgg(ServerPlayerEntity player, int radius) {
        if (playerIsCarryingEgg(player)) return true;
        if (playerEnderChestHasEgg(player)) return true;
        if (isNearTrackedPosition(player, PLACED_EGGS, radius)) return true;
        if (isNearTrackedPosition(player, CONTAINER_EGGS, radius)) return true;
        if (isNearTrackedDroppedEgg(player, radius)) return true;
        if (isNearbyDroppedEggEntity(player, radius)) return true;
        if (isNearbyItemFrameWithEgg(player, radius)) return true;
        if (isNearbyStorageEntityWithEgg(player, radius)) return true;
        return isNearbyLivingEntityHoldingEgg(player, radius);
    }

    public static boolean playerIsCarryingEgg(ServerPlayerEntity player) {
        return inventoryHasEgg(player.getInventory())
                || containsDragonEgg(player.getOffHandStack())
                || (player.currentScreenHandler != null && containsDragonEgg(player.currentScreenHandler.getCursorStack()));
    }

    private static boolean playerEnderChestHasEgg(ServerPlayerEntity player) {
        return inventoryHasEgg(player.getEnderChestInventory());
    }

    private static boolean isNearTrackedPosition(ServerPlayerEntity player, Map<RegistryKey<World>, Set<BlockPos>> map, int radius) {
        Set<BlockPos> positions = map.get(player.getWorld().getRegistryKey());
        if (positions == null || positions.isEmpty()) return false;

        Iterator<BlockPos> iterator = positions.iterator();
        while (iterator.hasNext()) {
            BlockPos pos = iterator.next();

            if (map == PLACED_EGGS
                    && player.getWorld().isChunkLoaded(pos)
                    && !player.getWorld().getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                iterator.remove();
                markStateDirty();
                continue;
            }

            if (isWithinDistance(pos, player.getBlockPos(), radius)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isNearTrackedDroppedEgg(ServerPlayerEntity player, int radius) {
        if (!(player.getWorld() instanceof ServerWorld world)) return false;

        Map<UUID, BlockPos> tracked = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        if (tracked == null || tracked.isEmpty()) return false;

        double maxDistanceSquared = radius * radius;
        Iterator<Map.Entry<UUID, BlockPos>> iterator = tracked.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, BlockPos> entry = iterator.next();

            // Same rule as findDroppedEggTarget: an unresolvable entity in an unloaded chunk is
            // absent, not gone. Fall back to the last known position for the proximity test.
            if (!world.isChunkLoaded(entry.getValue())) {
                if (isWithinDistance(entry.getValue(), player.getBlockPos(), radius)) {
                    return true;
                }
                continue;
            }

            if (!(world.getEntity(entry.getKey()) instanceof ItemEntity itemEntity)
                    || itemEntity.isRemoved()
                    || !containsDragonEgg(itemEntity.getStack())) {
                iterator.remove();
                markStateDirty();
                continue;
            }

            if (itemEntity.squaredDistanceTo(player) <= maxDistanceSquared) {
                return true;
            }
        }

        return false;
    }

    private static boolean isNearbyDroppedEggEntity(ServerPlayerEntity player, int radius) {
        Box box = new Box(player.getBlockPos()).expand(radius);
        return !player.getWorld().getEntitiesByClass(ItemEntity.class, box,
                entity -> containsDragonEgg(entity.getStack())).isEmpty();
    }

    private static boolean isNearbyItemFrameWithEgg(ServerPlayerEntity player, int radius) {
        Box box = new Box(player.getBlockPos()).expand(radius);
        return !player.getWorld().getEntitiesByClass(ItemFrameEntity.class, box,
                frame -> containsDragonEgg(frame.getHeldItemStack())).isEmpty();
    }

    private static boolean isNearbyStorageEntityWithEgg(ServerPlayerEntity player, int radius) {
        Box box = new Box(player.getBlockPos()).expand(radius);

        boolean minecart = !player.getWorld().getEntitiesByClass(StorageMinecartEntity.class, box,
                DragonEggTracker::inventoryHasEgg).isEmpty();

        boolean chestBoat = !player.getWorld().getEntitiesByClass(ChestBoatEntity.class, box,
                DragonEggTracker::inventoryHasEgg).isEmpty();

        return minecart || chestBoat;
    }

    private static boolean isNearbyLivingEntityHoldingEgg(ServerPlayerEntity player, int radius) {
        Box box = new Box(player.getBlockPos()).expand(radius);
        return !player.getWorld().getEntitiesByClass(LivingEntity.class, box,
                entity -> !entity.isSpectator()
                        && (containsDragonEgg(entity.getMainHandStack()) || containsDragonEgg(entity.getOffHandStack()))
        ).isEmpty();
    }

    public static boolean inventoryHasEgg(Inventory inventory) {
        for (int i = 0; i < inventory.size(); i++) {
            if (containsDragonEgg(inventory.getStack(i))) return true;
        }
        return false;
    }

    public static boolean containsDragonEgg(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.isOf(Items.DRAGON_EGG)) return true;

        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return false;

        if (nbt.contains("BlockEntityTag", NbtElement.COMPOUND_TYPE)) {
            NbtCompound blockEntityTag = nbt.getCompound("BlockEntityTag");
            if (containsEggInItemList(blockEntityTag.getList("Items", NbtElement.COMPOUND_TYPE))) {
                return true;
            }
        }

        return containsEggInItemList(nbt.getList("Items", NbtElement.COMPOUND_TYPE));
    }

    private static boolean containsEggInItemList(NbtList items) {
        for (NbtElement element : items) {
            if (element instanceof NbtCompound itemNbt && containsDragonEgg(ItemStack.fromNbt(itemNbt))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWithinDistance(BlockPos a, BlockPos b, int radius) {
        double dx = (a.getX() + 0.5D) - (b.getX() + 0.5D);
        double dy = (a.getY() + 0.5D) - (b.getY() + 0.5D);
        double dz = (a.getZ() + 0.5D) - (b.getZ() + 0.5D);
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    // -------------------------------------------------------------------------
    // Persistence — mirrors the character-selection .dat pattern
    //
    // Every position here is discovered from an *event*: a placement, a break, a right-click, an
    // item-entity tick. Nothing rescans the world, so state that dies with the process is state
    // that never comes back — an egg sitting untouched as a block was only ever known because
    // somebody interacted with it during that session. Before this, a restart wiped the maps,
    // findBestCompassTarget went empty, and EggTrackerItem#inventoryTick then cleared every
    // tracker's NBT, so the compasses went dead until someone happened to right-click the egg again.
    // -------------------------------------------------------------------------

    private static Path getDataPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(DATA_FILE);
    }

    public static void loadState(MinecraftServer server) {
        PLACED_EGGS.clear();
        CONTAINER_EGGS.clear();
        DROPPED_EGG_ENTITIES.clear();

        Path path = getDataPath(server);
        if (!Files.exists(path)) {
            return;
        }

        try {
            NbtCompound root = NbtIo.read(path.toFile());
            if (root == null) return;

            readPositions(root.getCompound("PlacedEggs"), PLACED_EGGS);
            readPositions(root.getCompound("ContainerEggs"), CONTAINER_EGGS);
            readDroppedEggs(root.getCompound("DroppedEggs"));

            EggHunt.LOGGER.info("[EggHunt] Restored egg tracker: {} placed, {} container, {} dropped",
                    countPositions(PLACED_EGGS), countPositions(CONTAINER_EGGS),
                    DROPPED_EGG_ENTITIES.values().stream().mapToInt(Map::size).sum());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[EggHunt] Failed to load egg tracker state from {}", path, e);
        }
    }

    public static void saveState(MinecraftServer server) {
        NbtCompound root = new NbtCompound();
        root.put("PlacedEggs", writePositions(PLACED_EGGS));
        root.put("ContainerEggs", writePositions(CONTAINER_EGGS));
        root.put("DroppedEggs", writeDroppedEggs());

        Path path = getDataPath(server);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.write(root, path.toFile());
        } catch (IOException e) {
            Cataclysm.LOGGER.error("[EggHunt] Failed to save egg tracker state to {}", path, e);
        }
    }

    private static int countPositions(Map<RegistryKey<World>, Set<BlockPos>> map) {
        return map.values().stream().mapToInt(Set::size).sum();
    }

    private static NbtCompound writePositions(Map<RegistryKey<World>, Set<BlockPos>> map) {
        NbtCompound byDimension = new NbtCompound();

        for (Map.Entry<RegistryKey<World>, Set<BlockPos>> entry : map.entrySet()) {
            if (entry.getValue().isEmpty()) continue;

            NbtList positions = new NbtList();
            for (BlockPos pos : entry.getValue()) {
                positions.add(NbtLong.of(pos.asLong()));
            }
            byDimension.put(entry.getKey().getValue().toString(), positions);
        }

        return byDimension;
    }

    private static void readPositions(NbtCompound byDimension, Map<RegistryKey<World>, Set<BlockPos>> into) {
        for (String dimensionId : byDimension.getKeys()) {
            RegistryKey<World> key = parseDimension(dimensionId);
            if (key == null) continue;

            Set<BlockPos> positions = into.computeIfAbsent(key, ignored -> new HashSet<>());
            for (NbtElement element : byDimension.getList(dimensionId, NbtElement.LONG_TYPE)) {
                positions.add(BlockPos.fromLong(((NbtLong) element).longValue()));
            }
        }
    }

    private static NbtCompound writeDroppedEggs() {
        NbtCompound byDimension = new NbtCompound();

        for (Map.Entry<RegistryKey<World>, Map<UUID, BlockPos>> entry : DROPPED_EGG_ENTITIES.entrySet()) {
            if (entry.getValue().isEmpty()) continue;

            NbtCompound tracked = new NbtCompound();
            for (Map.Entry<UUID, BlockPos> dropped : entry.getValue().entrySet()) {
                tracked.putLong(dropped.getKey().toString(), dropped.getValue().asLong());
            }
            byDimension.put(entry.getKey().getValue().toString(), tracked);
        }

        return byDimension;
    }

    private static void readDroppedEggs(NbtCompound byDimension) {
        for (String dimensionId : byDimension.getKeys()) {
            RegistryKey<World> key = parseDimension(dimensionId);
            if (key == null) continue;

            NbtCompound tracked = byDimension.getCompound(dimensionId);
            Map<UUID, BlockPos> into = DROPPED_EGG_ENTITIES.computeIfAbsent(key, ignored -> new HashMap<>());

            for (String uuidString : tracked.getKeys()) {
                try {
                    into.put(UUID.fromString(uuidString), BlockPos.fromLong(tracked.getLong(uuidString)));
                } catch (IllegalArgumentException malformed) {
                    Cataclysm.LOGGER.warn("[EggHunt] Skipping malformed dropped-egg UUID '{}'", uuidString);
                }
            }
        }
    }

    private static RegistryKey<World> parseDimension(String dimensionId) {
        Identifier id = Identifier.tryParse(dimensionId);
        if (id == null) {
            Cataclysm.LOGGER.warn("[EggHunt] Skipping malformed tracked dimension '{}'", dimensionId);
            return null;
        }
        return RegistryKey.of(RegistryKeys.WORLD, id);
    }

    private static final class PendingBlockScan {
        private final RegistryKey<World> worldKey;
        private final BlockPos center;
        private final int radius;
        private final long dueTick;
        private final int minX;
        private final int minY;
        private final int minZ;
        private final int maxX;
        private final int maxY;
        private final int maxZ;
        private int x;
        private int y;
        private int z;
        private boolean initialized;

        private PendingBlockScan(RegistryKey<World> worldKey, BlockPos center, int radius, long dueTick) {
            this.worldKey = worldKey;
            this.center = center;
            this.radius = radius;
            this.dueTick = dueTick;
            this.minX = center.getX() - radius;
            this.minY = center.getY() - radius;
            this.minZ = center.getZ() - radius;
            this.maxX = center.getX() + radius;
            this.maxY = center.getY() + radius;
            this.maxZ = center.getZ() + radius;
            this.x = minX;
            this.y = minY;
            this.z = minZ;
        }

        private RegistryKey<World> worldKey() {
            return worldKey;
        }

        private BlockPos center() {
            return center;
        }

        private int radius() {
            return radius;
        }

        private long dueTick() {
            return dueTick;
        }

        private boolean initialized() {
            return initialized;
        }

        private void initialize() {
            initialized = true;
        }

        private boolean finished() {
            return y > maxY;
        }

        private BlockPos nextPos() {
            BlockPos pos = new BlockPos(x, y, z);

            x++;
            if (x > maxX) {
                x = minX;
                z++;
                if (z > maxZ) {
                    z = minZ;
                    y++;
                }
            }

            return pos;
        }
    }
}
