package parzival.cataclysm.dreamscape;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.resource.Resource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.zip.CRC32;

/**
 * Puts scenes up in their worlds, and puts them back after every visit.
 *
 * <p>A scene is built once and stays built. It is checked each time the server starts and built again
 * only if its export or its build rules have changed, or on {@code /dreamscape rebuild}. Reading the
 * export happens off the server thread; placing it is spread over ticks, a few milliseconds each, so a
 * street of a few hundred thousand blocks costs a second or so of background work and no stutter.</p>
 *
 * <p>Blocks are placed exactly as exported: no neighbour updates, no shape updates, so a fence keeps the
 * connections it was built with and nothing reacts to a block arriving next to it.</p>
 */
final class SceneBuilder {

    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final long BUDGET_NANOS = 15_000_000L;
    private static final ChunkTicketType<ChunkPos> TICKET =
            ChunkTicketType.create("cataclysm_dreamscape", Comparator.comparingLong(ChunkPos::toLong), 40);

    private static final Deque<Job> QUEUE = new ArrayDeque<>();
    @Nullable
    private static Job current;

    /** Worlds being written by the builder or a reset, whose changes are not a visit's. */
    private static final Set<RegistryKey<World>> WRITING = new HashSet<>();

    private SceneBuilder() {
    }

    static void start(MinecraftServer server) {
        QUEUE.clear();
        current = null;
        WRITING.clear();
        for (DreamScene scene : DreamScenes.all()) {
            ServerWorld world = server.getWorld(scene.worldKey());
            if (world == null) {
                Cataclysm.LOGGER.error("[Dreamscape] {} has no world: data/cataclysm/dimension/dreamscape/{}.json is missing", scene, scene.id());
                continue;
            }
            // Left over from a visit the server did not see the end of.
            putBack(world);
            QUEUE.add(new Job(scene, false));
        }
    }

    static void rebuild(DreamScene scene) {
        QUEUE.add(new Job(scene, true));
    }

    static boolean isReady(MinecraftServer server, DreamScene scene) {
        if (current != null && current.scene == scene) return false;
        for (Job job : QUEUE) {
            if (job.scene == scene) return false;
        }
        ServerWorld world = server.getWorld(scene.worldKey());
        return world != null && SceneState.get(world).fingerprint != 0;
    }

    /** Progress of a running build of this scene, 0 to 1, or -1 if it is not being built. */
    static float progress(DreamScene scene) {
        if (current != null && current.scene == scene) return current.progress();
        for (Job job : QUEUE) {
            if (job.scene == scene) return 0.0F;
        }
        return -1.0F;
    }

    static boolean isWriting(ServerWorld world) {
        return WRITING.contains(world.getRegistryKey());
    }

    /** Every block a visit changed back as it was, and everything left lying about gone. */
    static void putBack(ServerWorld world) {
        SceneState state = SceneState.get(world);
        WRITING.add(world.getRegistryKey());
        try {
            for (Long2ObjectMap.Entry<NbtCompound> entry : state.changes.long2ObjectEntrySet()) {
                BlockPos pos = BlockPos.fromLong(entry.getLongKey());
                NbtCompound before = entry.getValue();
                BlockState blockState = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), before.getCompound("State"));
                world.setBlockState(pos, blockState, FLAGS);
                if (before.contains("Nbt", NbtElement.COMPOUND_TYPE)) {
                    BlockEntity blockEntity = world.getBlockEntity(pos);
                    if (blockEntity != null) {
                        blockEntity.readNbt(before.getCompound("Nbt"));
                        blockEntity.markDirty();
                    }
                }
            }
        } finally {
            WRITING.remove(world.getRegistryKey());
        }
        if (!state.changes.isEmpty()) {
            state.changes.clear();
            state.markDirty();
        }

        List<Entity> leftBehind = new ArrayList<>();
        for (Entity entity : world.iterateEntities()) {
            if (!(entity instanceof PlayerEntity)) leftBehind.add(entity);
        }
        leftBehind.forEach(Entity::discard);
    }

    static void tick(MinecraftServer server) {
        if (current == null) {
            current = QUEUE.poll();
            if (current == null) return;
        }
        if (current.tick(server)) current = null;
    }

    private static final class Job {
        private enum Phase {READING, CLEARING, PLACING}

        final DreamScene scene;
        final boolean force;
        private Phase phase = Phase.READING;
        @Nullable
        private CompletableFuture<Loaded> loading;
        @Nullable
        private Loaded loaded;
        private BlockPos.Mutable cursor;
        private int next;
        private long ticketed = Long.MIN_VALUE;

        Job(DreamScene scene, boolean force) {
            this.scene = scene;
            this.force = force;
        }

        float progress() {
            if (phase != Phase.PLACING || loaded == null || loaded.template.count == 0) return 0.0F;
            return next / (float) loaded.template.count;
        }

        /** @return true when the job is over, done or given up */
        boolean tick(MinecraftServer server) {
            ServerWorld world = server.getWorld(scene.worldKey());
            if (world == null) return true;
            SceneState state = SceneState.get(world);

            if (phase == Phase.READING) {
                if (loading == null) {
                    Optional<Resource> resource = server.getResourceManager().getResource(scene.structure());
                    if (resource.isEmpty()) {
                        Cataclysm.LOGGER.error("[Dreamscape] {} has no export at data/{}/{}", scene,
                                scene.structure().getNamespace(), scene.structure().getPath());
                        return true;
                    }
                    long known = state.fingerprint;
                    loading = CompletableFuture.supplyAsync(() -> load(resource.get(), scene, known, force), Util.getMainWorkerExecutor());
                    return false;
                }
                if (!loading.isDone()) return false;
                loaded = loading.join();
                if (loaded == null) return true;
                if (loaded.template == null) {
                    return true;
                }
                loaded.template.logReport(scene);
                phase = Phase.CLEARING;
                cursor = null;
            }

            long until = System.nanoTime() + BUDGET_NANOS;
            // Each tick starts by re-ticketing, which also renews the chunk it stopped in.
            ticketed = Long.MIN_VALUE;
            WRITING.add(world.getRegistryKey());
            try {
                if (phase == Phase.CLEARING) {
                    if (state.built == null || clear(world, state.built, until)) {
                        // Recorded before a block of it is placed, so a build cut short by a stop is
                        // cleared away at the next start rather than built over.
                        state.built = loaded.template.box.offset(DreamScene.ORIGIN.getX(), DreamScene.ORIGIN.getY(), DreamScene.ORIGIN.getZ());
                        state.fingerprint = 0;
                        state.changes.clear();
                        state.markDirty();
                        phase = Phase.PLACING;
                        next = 0;
                    }
                    return false;
                }
                if (place(world, loaded.template, until)) {
                    BlockBox box = loaded.template.box.offset(DreamScene.ORIGIN.getX(), DreamScene.ORIGIN.getY(), DreamScene.ORIGIN.getZ());
                    world.getBlockTickScheduler().clearNextTicks(box);
                    world.getFluidTickScheduler().clearNextTicks(box);
                    state.fingerprint = loaded.fingerprint;
                    state.markDirty();
                    Cataclysm.LOGGER.info("[Dreamscape] {} is built", scene);
                    return true;
                }
                return false;
            } finally {
                WRITING.remove(world.getRegistryKey());
            }
        }

        private boolean clear(ServerWorld world, BlockBox box, long until) {
            if (cursor == null) cursor = new BlockPos.Mutable(box.getMinX(), box.getMinY(), box.getMinZ());
            int checked = 0;
            while (cursor.getX() <= box.getMaxX()) {
                ticket(world, cursor);
                if (!world.getBlockState(cursor).isAir()) world.setBlockState(cursor, Blocks.AIR.getDefaultState(), FLAGS);
                if (cursor.getY() < box.getMaxY()) {
                    cursor.move(0, 1, 0);
                } else if (cursor.getZ() < box.getMaxZ()) {
                    cursor.set(cursor.getX(), box.getMinY(), cursor.getZ() + 1);
                } else {
                    cursor.set(cursor.getX() + 1, box.getMinY(), box.getMinZ());
                }
                if ((++checked & 1023) == 0 && System.nanoTime() > until) return false;
            }
            return true;
        }

        private boolean place(ServerWorld world, SceneTemplate template, long until) {
            BlockPos.Mutable pos = new BlockPos.Mutable();
            BlockPos origin = DreamScene.ORIGIN;
            while (next < template.count) {
                pos.set(origin.getX() + template.x[next], origin.getY() + template.y[next], origin.getZ() + template.z[next]);
                ticket(world, pos);
                world.setBlockState(pos, template.states[next], FLAGS);
                NbtCompound nbt = template.blockEntities.get(next);
                if (nbt != null) {
                    BlockEntity blockEntity = world.getBlockEntity(pos);
                    if (blockEntity != null) {
                        blockEntity.readNbt(nbt);
                        blockEntity.markDirty();
                    }
                }
                next++;
                if ((next & 255) == 0 && System.nanoTime() > until) return false;
            }
            return true;
        }

        /** Holds the chunk being written loaded, so it is not saved and read back between ticks. */
        private void ticket(ServerWorld world, BlockPos pos) {
            long key = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
            if (key == ticketed) return;
            ticketed = key;
            ChunkPos chunk = new ChunkPos(key);
            world.getChunkManager().addTicket(TICKET, chunk, 0, chunk);
        }
    }

    private record Loaded(long fingerprint, @Nullable SceneTemplate template) {
    }

    /**
     * Off the server thread. Null when the export cannot be read; a template of null when the standing
     * build is already this one.
     */
    @Nullable
    private static Loaded load(Resource resource, DreamScene scene, long known, boolean force) {
        try (InputStream stream = resource.getInputStream()) {
            byte[] bytes = stream.readAllBytes();
            CRC32 crc = new CRC32();
            crc.update(bytes);
            crc.update(scene.buildRules().getBytes(StandardCharsets.UTF_8));
            crc.update(SceneTemplate.conversionRules().getBytes(StandardCharsets.UTF_8));
            long fingerprint = crc.getValue() | 1L << 40;
            if (!force && fingerprint == known) return new Loaded(fingerprint, null);
            return new Loaded(fingerprint, SceneTemplate.read(new ByteArrayInputStream(bytes), scene));
        } catch (Exception e) {
            Cataclysm.LOGGER.error("[Dreamscape] could not read the export of {}", scene, e);
            return null;
        }
    }
}
