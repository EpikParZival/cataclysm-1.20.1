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
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;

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

    private static final Map<RegistryKey<World>, Set<BlockPos>> PLACED_EGGS = new HashMap<>();
    private static final Map<RegistryKey<World>, Set<BlockPos>> CONTAINER_EGGS = new HashMap<>();
    private static final Map<RegistryKey<World>, Set<UUID>> DROPPED_EGG_ENTITIES = new HashMap<>();
    private static final Queue<PendingBlockScan> PENDING_BLOCK_SCANS = new ArrayDeque<>();

    private static Optional<GlobalPos> compassTarget = Optional.empty();
    private static long nextCompassRefreshTick = 0L;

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
        for (Map.Entry<RegistryKey<World>, Set<UUID>> entry : DROPPED_EGG_ENTITIES.entrySet()) {
            ServerWorld world = server.getWorld(entry.getKey());
            if (world == null) continue;

            Iterator<UUID> iterator = entry.getValue().iterator();
            while (iterator.hasNext()) {
                UUID uuid = iterator.next();

                if (!(world.getEntity(uuid) instanceof ItemEntity itemEntity)
                        || itemEntity.isRemoved()
                        || !containsDragonEgg(itemEntity.getStack())) {
                    iterator.remove();
                    continue;
                }

                return Optional.of(GlobalPos.create(world.getRegistryKey(), itemEntity.getBlockPos()));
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

                if (!world.getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                    iterator.remove();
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
                BlockEntity blockEntity = world.getBlockEntity(pos);

                if (!(blockEntity instanceof Inventory inventory) || !inventoryHasEgg(inventory)) {
                    iterator.remove();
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
        forceCompassRefresh(world.getServer());
    }

    public static void untrackPlacedEgg(ServerWorld world, BlockPos pos) {
        Set<BlockPos> positions = PLACED_EGGS.get(world.getRegistryKey());
        if (positions != null) {
            positions.remove(pos);
        }
    }

    public static void updateContainer(ServerWorld world, BlockPos pos, Inventory inventory) {
        if (inventoryHasEgg(inventory)) {
            CONTAINER_EGGS.computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>()).add(pos.toImmutable());
        } else {
            untrackContainer(world, pos);
        }
    }

    public static void untrackContainer(ServerWorld world, BlockPos pos) {
        Set<BlockPos> positions = CONTAINER_EGGS.get(world.getRegistryKey());
        if (positions != null) {
            positions.remove(pos);
        }
    }

    public static void updateDroppedEgg(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;

        if (containsDragonEgg(entity.getStack()) && !entity.isRemoved()) {
            boolean added = DROPPED_EGG_ENTITIES
                    .computeIfAbsent(world.getRegistryKey(), ignored -> new HashSet<>())
                    .add(entity.getUuid());

            if (added) {
                EggHuntHandler.markEggStateDirty(world.getServer());
                forceCompassRefresh(world.getServer());
            }
        } else if (isDroppedEggTracked(entity)) {
            untrackDroppedEgg(entity);
        }
    }

    public static boolean isDroppedEggTracked(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return false;
        Set<UUID> uuids = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        return uuids != null && uuids.contains(entity.getUuid());
    }

    public static void untrackDroppedEgg(ItemEntity entity) {
        if (!(entity.getWorld() instanceof ServerWorld world)) return;

        Set<UUID> uuids = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        if (uuids != null && uuids.remove(entity.getUuid())) {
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

            if (map == PLACED_EGGS && !player.getWorld().getBlockState(pos).isOf(Blocks.DRAGON_EGG)) {
                iterator.remove();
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

        Set<UUID> uuids = DROPPED_EGG_ENTITIES.get(world.getRegistryKey());
        if (uuids == null || uuids.isEmpty()) return false;

        double maxDistanceSquared = radius * radius;
        Iterator<UUID> iterator = uuids.iterator();

        while (iterator.hasNext()) {
            UUID uuid = iterator.next();

            if (!(world.getEntity(uuid) instanceof ItemEntity itemEntity)
                    || itemEntity.isRemoved()
                    || !containsDragonEgg(itemEntity.getStack())) {
                iterator.remove();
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
