package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongPredicate;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Finds the home behind a threshold.
 *
 * <h2>How</h2>
 * <p>From each side of the threshold it walks outward the way a player would: along the ground, up a step
 * of one block, down drops of up to three, up and down ladders, vines and water. Doors, walls, fences and
 * glass stop it. If a walk runs out of room — {@value #MAX_POSITIONS} places, or {@value #MAX_RADIUS}
 * blocks from the threshold — that side is <em>outside</em>. A walk that stops by itself was shut in: that
 * side is <em>inside</em>. A house has one of each; a door between two rooms has two insides, and both are
 * the home.</p>
 *
 * <p>Then it goes on through the other doors it found inside — those with no owner, or the same owner as
 * the one it started from — and adds every further room that is also shut in. So claiming the front door
 * of an old house covers the rooms behind its interior doors too, while a back door, whose far side is
 * outside, stays a way in to knock at. A neighbour's door is not gone through: their rooms are their
 * home.</p>
 *
 * <p>The places walked are then flattened to columns, holes filled (a table, a pillar, the space under a
 * staircase are all still inside), and each column given a height: the roof over it, but never less than
 * the height of the walls around the whole footprint. See {@link Dwelling} for why that is the open-roof
 * castle.</p>
 *
 * <h2>Choices that decide what counts as a home</h2>
 * <ul>
 *   <li><b>Each side of a door is judged by walking from that side</b>, never by where an earlier walk has
 *       been. Getting in and getting out are not the same thing: a yard whose wall has steps up it outside
 *       can be walked into — up the steps, over the wall, down the three-block drop - while from the inside
 *       that same wall is a wall. So the walk from outside wanders in; if that were taken to mean the inside
 *       is outside, the building would stop being a home altogether, its walls unprotected and its open roof
 *       a way in. That cost a play-test to find. What settles a side is whether the walk starting there can
 *       get away.</li>
 *   <li><b>Any open doorway or hole a player can walk out through lets the walk out</b>, so a building with
 *       one is not a home — only its doors bar the way. An enclosure has to be closed to count.</li>
 *   <li><b>A drop of more than {@value #MAX_DROP} blocks is a wall.</b> A balcony without a railing does
 *       not stop a tower being a home.</li>
 *   <li><b>Water is swum through</b>, so a moat never makes a castle's outside look enclosed. Lava is a
 *       wall.</li>
 *   <li><b>An enclosed yard in front of the door is part of the home</b> — a fenced garden with a shut
 *       gate, a walled compound. Scott knocks at its gate, not at the front door.</li>
 *   <li><b>An unloaded chunk counts as outside.</b> Unsure means Scott may pass — never that he is
 *       trapped by a home that was only half read.</li>
 * </ul>
 *
 * <p>Cost is bounded: {@value #MAX_POSITIONS} places per walk, {@value #MAX_WALKS} walks per home, every
 * block read at most once, and only chunks already loaded — a scan never loads one. {@code ThresholdCurse}
 * runs at most one scan per tick and keeps each result for a minute.</p>
 */
public final class DwellingScanner {

    static final int MAX_POSITIONS = 4096;
    static final int MAX_RADIUS = 40;
    static final int MAX_DROP = 3;
    /** Walks per home, the threshold's own sides included. */
    static final int MAX_WALKS = 16;
    /** A home stops growing through its doors beyond this many places. */
    static final int MAX_HOME_POSITIONS = MAX_POSITIONS * 3;
    /** Nothing is taller than this above its threshold, whatever the heightmap says. */
    static final int MAX_HEIGHT = 48;

    /** Collision this low is stood on, not walked into — carpets, slabs, snow. Vanilla's step height. */
    private static final double STEP = 0.6D;

    private static final int COLLIDES = 1;
    private static final int BLOCKS_FEET = 1 << 1;
    private static final int WATER = 1 << 2;
    private static final int LAVA = 1 << 3;
    private static final int THRESHOLD = 1 << 4;
    private static final int DOOR = 1 << 5;
    private static final int UPPER_HALF = 1 << 6;
    private static final int UNLOADED = 1 << 7;
    private static final int CLIMBABLE = 1 << 8;
    private static final int UNKNOWN = -1;

    private static final int BLOCKED = Integer.MIN_VALUE;
    private static final int OUT_OF_WORLD = Integer.MIN_VALUE + 1;

    private final ServerWorld world;
    private final Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
    private final BlockPos.Mutable mutable = new BlockPos.Mutable();
    private long cachedChunkKey = Long.MIN_VALUE;
    @Nullable
    private WorldChunk cachedChunk;
    private final int originX;
    private final int originZ;
    private int walks;

    private DwellingScanner(ServerWorld world, BlockPos origin) {
        this.world = world;
        this.originX = origin.getX();
        this.originZ = origin.getZ();
        this.cells.defaultReturnValue(UNKNOWN);
    }

    // -------------------------------------------------------------------------
    // Entry points
    // -------------------------------------------------------------------------

    public static boolean isThreshold(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapdoorBlock;
    }

    public static boolean isOpen(BlockState state) {
        if (state.getBlock() instanceof DoorBlock) return state.get(DoorBlock.OPEN);
        if (state.getBlock() instanceof TrapdoorBlock) return state.get(TrapdoorBlock.OPEN);
        return false;
    }

    /** The key a threshold is stored under: a door's lower half, whichever half was given. */
    public static BlockPos normalize(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof DoorBlock && state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            return pos.down();
        }
        return pos;
    }

    static byte heightOf(BlockState state) {
        return (byte) (state.getBlock() instanceof DoorBlock ? 2 : 1);
    }

    /** Stands in for a threshold that has not been scanned yet: the threshold alone bars the way. */
    public static Dwelling placeholder(ServerWorld world, BlockPos threshold, long tick) {
        return Dwelling.thresholdOnly(threshold.asLong(), heightOf(world.getBlockState(threshold)), null, tick, 0L, true);
    }

    /**
     * @param mergeThrough which of the thresholds found inside the home may be walked through to find more
     *                     of it — {@code ThresholdCurse} says: unowned ones, and the origin owner's own
     */
    public static Dwelling scan(ServerWorld world, BlockPos threshold, long tick, LongPredicate mergeThrough) {
        long started = System.nanoTime();
        DwellingScanner scanner = new DwellingScanner(world, threshold);

        BlockState state = world.getBlockState(threshold);
        byte height = heightOf(state);

        LongOpenHashSet interior = new LongOpenHashSet();
        Long2ByteOpenHashMap thresholds = new Long2ByteOpenHashMap();
        thresholds.put(threshold.asLong(), height);
        BlockPos exit = null;

        // The threshold's own sides.
        for (BlockPos seed : seeds(threshold, state)) {
            int standY = scanner.findStanding(seed.getX(), seed.getY(), seed.getZ());
            if (standY == BLOCKED) continue;

            // Each side is walked from, even one an earlier walk wandered into: see "Each side of a door".
            long start = BlockPos.asLong(seed.getX(), standY, seed.getZ());
            if (interior.contains(start)) continue;

            Flood flood = scanner.flood(seed.getX(), standY, seed.getZ());
            if (flood.escaped) {
                if (exit == null) exit = new BlockPos(seed.getX(), standY, seed.getZ());
            } else {
                interior.addAll(flood.positions);
                thresholds.putAll(flood.thresholds);
            }
        }

        if (interior.isEmpty()) {
            long micros = (System.nanoTime() - started) / 1000L;
            return Dwelling.thresholdOnly(threshold.asLong(), height, exit, tick, micros, false);
        }

        // Further rooms, through the home's own doors.
        LongArrayFIFOQueue frontier = new LongArrayFIFOQueue();
        LongOpenHashSet expanded = new LongOpenHashSet();
        expanded.add(threshold.asLong());
        enqueueMergeable(thresholds, expanded, mergeThrough, frontier);

        while (!frontier.isEmpty() && scanner.walks < MAX_WALKS && interior.size() < MAX_HOME_POSITIONS) {
            long door = frontier.dequeueLong();
            if (!expanded.add(door)) continue;

            BlockPos doorPos = BlockPos.fromLong(door);
            BlockState doorState = scanner.stateAt(doorPos);
            if (doorState == null || !isThreshold(doorState)) continue;

            for (BlockPos seed : seeds(doorPos, doorState)) {
                if (scanner.walks >= MAX_WALKS) break;
                int standY = scanner.findStanding(seed.getX(), seed.getY(), seed.getZ());
                if (standY == BLOCKED) continue;

                long start = BlockPos.asLong(seed.getX(), standY, seed.getZ());
                if (interior.contains(start)) continue;

                Flood flood = scanner.flood(seed.getX(), standY, seed.getZ());
                if (!flood.escaped) {
                    interior.addAll(flood.positions);
                    thresholds.putAll(flood.thresholds);
                    enqueueMergeable(flood.thresholds, expanded, mergeThrough, frontier);
                }
            }
        }

        return scanner.build(threshold, interior, thresholds, exit, tick, started);
    }

    private static void enqueueMergeable(Long2ByteOpenHashMap found, LongOpenHashSet expanded,
                                         LongPredicate mergeThrough, LongArrayFIFOQueue frontier) {
        for (Long2ByteMap.Entry entry : found.long2ByteEntrySet()) {
            long door = entry.getLongKey();
            if (!expanded.contains(door) && mergeThrough.test(door)) frontier.enqueue(door);
        }
    }

    /**
     * The nearest place outside every one of {@code barred}, searching outward from {@code from} — where a
     * vampire is put when he is inside a home with no known way he came in (logged in there, invitation
     * revoked while visiting). Stood on the ground at the top of the column. Null if nothing is free within
     * the search, which would take a home larger than any this scanner can find.
     */
    @Nullable
    public static Vec3d findOutside(ServerWorld world, List<Dwelling> barred, BlockPos from) {
        for (int radius = 1; radius <= MAX_RADIUS + 8; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;  // the ring only

                    int x = from.getX() + dx;
                    int z = from.getZ() + dz;
                    if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;

                    int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    Vec3d spot = new Vec3d(x + 0.5D, y, z + 0.5D);
                    if (!insideAny(barred, spot) && !coversAnyColumn(barred, x, z)) {
                        return spot;
                    }
                }
            }
        }
        return null;
    }

    /** The cautious test — thresholds count whether open or not. See {@link Dwelling#contains}. */
    public static boolean insideAny(List<Dwelling> dwellings, Vec3d pos) {
        for (Dwelling dwelling : dwellings) {
            if (dwelling.contains(pos)) return true;
        }
        return false;
    }

    private static boolean coversAnyColumn(List<Dwelling> dwellings, int x, int z) {
        for (Dwelling dwelling : dwellings) {
            if (dwelling.coversColumn(x, z)) return true;
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Seeds
    // -------------------------------------------------------------------------

    /**
     * Where to start walking from: the four blocks beside the threshold, and for a trapdoor also the ones
     * above and below it, since a hatch leads up or down. Seeds that are walls start no walk at all.
     */
    private static List<BlockPos> seeds(BlockPos threshold, BlockState state) {
        List<BlockPos> seeds = new ArrayList<>(6);
        for (Direction direction : Direction.Type.HORIZONTAL) {
            seeds.add(threshold.offset(direction));
        }
        if (state.getBlock() instanceof TrapdoorBlock) {
            seeds.add(threshold.up());
            seeds.add(threshold.down());
        }
        return seeds;
    }

    /** A standing height at or next to {@code y} in this column, or {@link #BLOCKED}. */
    private int findStanding(int x, int y, int z) {
        if (standable(null, x, y, z)) return y;
        if (standable(null, x, y - 1, z)) return y - 1;
        if (standable(null, x, y + 1, z)) return y + 1;
        return BLOCKED;
    }

    // -------------------------------------------------------------------------
    // The walk
    // -------------------------------------------------------------------------

    private static final class Flood {
        final LongOpenHashSet positions = new LongOpenHashSet();
        final Long2ByteOpenHashMap thresholds = new Long2ByteOpenHashMap();
        boolean escaped;
    }

    private Flood flood(int startX, int startY, int startZ) {
        walks++;
        Flood flood = new Flood();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        long start = BlockPos.asLong(startX, startY, startZ);
        flood.positions.add(start);
        queue.enqueue(start);

        while (!queue.isEmpty()) {
            long current = queue.dequeueLong();
            int x = BlockPos.unpackLongX(current);
            int y = BlockPos.unpackLongY(current);
            int z = BlockPos.unpackLongZ(current);

            for (Direction direction : Direction.Type.HORIZONTAL) {
                int nx = x + direction.getOffsetX();
                int nz = z + direction.getOffsetZ();

                if (Math.abs(nx - originX) > MAX_RADIUS || Math.abs(nz - originZ) > MAX_RADIUS) {
                    flood.escaped = true;
                    return flood;
                }

                int ny = step(flood, x, y, z, nx, nz);
                if (ny == BLOCKED) continue;
                if (ny == OUT_OF_WORLD || !visit(flood, queue, nx, ny, nz)) {
                    flood.escaped = true;
                    return flood;
                }
            }

            // Ladders, vines and water go up and down as well as across.
            if ((cell(flood, x, y, z) & (CLIMBABLE | WATER)) != 0) {
                for (int dy = -1; dy <= 1; dy += 2) {
                    int vy = climb(flood, x, y + dy, z);
                    if (vy == BLOCKED) continue;
                    if (vy == OUT_OF_WORLD || !visit(flood, queue, x, vy, z)) {
                        flood.escaped = true;
                        return flood;
                    }
                }
            }
        }
        return flood;
    }

    /** Records a newly reached place. False when the walk has grown past {@link #MAX_POSITIONS}. */
    private static boolean visit(Flood flood, LongArrayFIFOQueue queue, int x, int y, int z) {
        long next = BlockPos.asLong(x, y, z);
        if (flood.positions.add(next)) {
            if (flood.positions.size() > MAX_POSITIONS) return false;
            queue.enqueue(next);
        }
        return true;
    }

    /**
     * Where a player standing at (x, y, z) ends up after moving one block to (nx, nz): the same height,
     * one up, or up to {@link #MAX_DROP} down. {@link #BLOCKED} if they cannot, {@link #OUT_OF_WORLD} if
     * the answer lies in an unloaded chunk.
     */
    private int step(Flood flood, int x, int y, int z, int nx, int nz) {
        int feet = cell(flood, nx, y, nz);
        int head = cell(flood, nx, y + 1, nz);
        if (((feet | head) & UNLOADED) != 0) return OUT_OF_WORLD;
        if (((feet | head) & LAVA) != 0) return BLOCKED;

        if ((feet & BLOCKS_FEET) != 0 || (head & COLLIDES) != 0) {
            // Something in the way. One block of it can be jumped onto, given room overhead to jump.
            if ((cell(flood, x, y + 2, z) & COLLIDES) != 0) return BLOCKED;
            return standable(flood, nx, y + 1, nz) ? y + 1 : BLOCKED;
        }

        if (hasFooting(flood, nx, y, nz, feet)) return y;

        // Walking off an edge.
        for (int drop = 1; drop <= MAX_DROP; drop++) {
            int fy = y - drop;
            int below = cell(flood, nx, fy, nz);
            if ((below & UNLOADED) != 0) return OUT_OF_WORLD;
            if ((below & (LAVA | BLOCKS_FEET)) != 0) return BLOCKED;
            if (standable(flood, nx, fy, nz)) return fy;
        }
        return BLOCKED;
    }

    /** Moving straight up or down to {@code y} on a ladder or in water: there if it can be held or stood. */
    private int climb(Flood flood, int x, int y, int z) {
        int feet = cell(flood, x, y, z);
        int head = cell(flood, x, y + 1, z);
        if (((feet | head) & UNLOADED) != 0) return OUT_OF_WORLD;
        if (((feet | head) & LAVA) != 0) return BLOCKED;
        if ((feet & BLOCKS_FEET) != 0 || (head & COLLIDES) != 0) return BLOCKED;
        return hasFooting(flood, x, y, z, feet) ? y : BLOCKED;
    }

    private boolean standable(@Nullable Flood flood, int x, int y, int z) {
        int feet = cell(flood, x, y, z);
        int head = cell(flood, x, y + 1, z);
        if (((feet | head) & (UNLOADED | LAVA)) != 0) return false;
        if ((feet & BLOCKS_FEET) != 0 || (head & COLLIDES) != 0) return false;
        return hasFooting(flood, x, y, z, feet);
    }

    private boolean hasFooting(@Nullable Flood flood, int x, int y, int z, int feet) {
        if ((feet & (WATER | CLIMBABLE)) != 0) return true;   // swimming, holding on
        if ((feet & COLLIDES) != 0) return true;               // on a carpet, a slab, a layer of snow
        return (cell(flood, x, y - 1, z) & COLLIDES) != 0;
    }

    // -------------------------------------------------------------------------
    // Reading blocks
    // -------------------------------------------------------------------------

    /**
     * What is at (x, y, z), read once per scan. A threshold met by a walk is recorded on that walk — the
     * doors a walk bumps into, stands on or passes under are the doors of the space it is walking.
     */
    private int cell(@Nullable Flood flood, int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        int flags = cells.get(key);
        if (flags == UNKNOWN) {
            flags = read(x, y, z);
            cells.put(key, flags);
        }

        if (flood != null && (flags & THRESHOLD) != 0) {
            boolean upper = (flags & UPPER_HALF) != 0;
            flood.thresholds.put(BlockPos.asLong(x, upper ? y - 1 : y, z), (byte) ((flags & DOOR) != 0 ? 2 : 1));
        }
        return flags;
    }

    private int read(int x, int y, int z) {
        if (y < world.getBottomY()) return COLLIDES | BLOCKS_FEET;   // the bottom of the world is a floor
        if (y >= world.getTopY()) return 0;

        WorldChunk chunk = chunk(x >> 4, z >> 4);
        if (chunk == null) return UNLOADED;

        mutable.set(x, y, z);
        BlockState state = chunk.getBlockState(mutable);
        int flags = 0;

        if (isThreshold(state)) {
            flags |= THRESHOLD;
            if (state.getBlock() instanceof DoorBlock) {
                flags |= DOOR;
                if (state.get(DoorBlock.HALF) == DoubleBlockHalf.UPPER) flags |= UPPER_HALF;
            }
        }

        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            if (fluid.isIn(FluidTags.LAVA)) flags |= LAVA;
            else if (fluid.isIn(FluidTags.WATER)) flags |= WATER;
        }

        // A ladder's thin plate is climbed, not walked into.
        if (state.isIn(BlockTags.CLIMBABLE)) {
            return flags | CLIMBABLE;
        }

        VoxelShape shape = state.getCollisionShape(world, mutable);
        if (!shape.isEmpty()) {
            flags |= COLLIDES;
            if (shape.getMax(Direction.Axis.Y) > STEP) flags |= BLOCKS_FEET;
        }
        return flags;
    }

    @Nullable
    private BlockState stateAt(BlockPos pos) {
        WorldChunk chunk = chunk(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    @Nullable
    private WorldChunk chunk(int chunkX, int chunkZ) {
        long key = ChunkPos.toLong(chunkX, chunkZ);
        if (key != cachedChunkKey) {
            cachedChunkKey = key;
            // Never loads: null for anything not already loaded.
            cachedChunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ);
        }
        return cachedChunk;
    }

    // -------------------------------------------------------------------------
    // From walked places to a building
    // -------------------------------------------------------------------------

    private Dwelling build(BlockPos threshold, LongOpenHashSet interior, Long2ByteOpenHashMap thresholds,
                           @Nullable BlockPos exit, long tick, long started) {
        LongOpenHashSet columns = new LongOpenHashSet();
        int minStand = Integer.MAX_VALUE;
        int maxStand = Integer.MIN_VALUE;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;

        for (LongIterator it = interior.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            int x = BlockPos.unpackLongX(pos);
            int y = BlockPos.unpackLongY(pos);
            int z = BlockPos.unpackLongZ(pos);
            columns.add(Dwelling.column(x, z));
            minStand = Math.min(minStand, y);
            maxStand = Math.max(maxStand, y);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }

        LongOpenHashSet footprint = fillHoles(columns, minX, maxX, minZ, maxZ);

        // The walls: every column beside the footprint that is not part of it.
        LongOpenHashSet ringColumns = new LongOpenHashSet();
        for (LongIterator it = footprint.iterator(); it.hasNext(); ) {
            long column = it.nextLong();
            int x = Dwelling.columnX(column);
            int z = Dwelling.columnZ(column);
            for (Direction direction : Direction.Type.HORIZONTAL) {
                long neighbour = Dwelling.column(x + direction.getOffsetX(), z + direction.getOffsetZ());
                if (!footprint.contains(neighbour)) ringColumns.add(neighbour);
            }
        }

        int ceiling = threshold.getY() + MAX_HEIGHT;
        int floor = maxStand + 2;

        Long2IntOpenHashMap ring = new Long2IntOpenHashMap();
        int[] ringHeights = new int[ringColumns.size()];
        int index = 0;
        for (LongIterator it = ringColumns.iterator(); it.hasNext(); ) {
            long column = it.nextLong();
            int top = Math.min(ceiling, surface(Dwelling.columnX(column), Dwelling.columnZ(column), minStand));
            ring.put(column, top);
            ringHeights[index++] = top;
        }

        // How high the walls stand, taken low (the lower quarter) so a single tower does not lift the
        // whole yard, but high enough that a gap for a gate does not sink it either.
        Arrays.sort(ringHeights);
        int wallHeight = ringHeights.length == 0 ? floor : ringHeights[ringHeights.length / 4];
        wallHeight = Math.max(floor, Math.min(ceiling, wallHeight));

        Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
        Long2IntOpenHashMap barriers = new Long2IntOpenHashMap();
        for (LongIterator it = footprint.iterator(); it.hasNext(); ) {
            long column = it.nextLong();
            int roof = Math.min(ceiling, surface(Dwelling.columnX(column), Dwelling.columnZ(column), minStand));
            tops.put(column, Math.max(roof, wallHeight));
            // Under a roof the forbidden space stops at the roof block, which bars the way itself; over an
            // open yard nothing does, so it runs up to the walls' height.
            barriers.put(column, roof >= wallHeight ? roof - 1 : wallHeight);
        }

        long micros = (System.nanoTime() - started) / 1000L;
        return new Dwelling(threshold.asLong(), tops, barriers, ring, thresholds, minStand - 1, true, false, exit,
                tick, micros);
    }

    /**
     * The first free y above whatever is built in this column, from the heightmap (leaves ignored, so a
     * tree over a house does not raise it). Never below {@code floor}.
     */
    private int surface(int x, int z, int floor) {
        WorldChunk chunk = chunk(x >> 4, z >> 4);
        if (chunk == null) return floor;
        int top = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
        return Math.max(floor, top);
    }

    /**
     * Columns inside the walked area but never stood in — a pillar, a bookshelf, the space under stairs —
     * are still inside. Walk the box around the area from its corner; whatever that walk cannot reach
     * without crossing the area is enclosed by it.
     */
    private static LongOpenHashSet fillHoles(LongOpenHashSet columns, int minX, int maxX, int minZ, int maxZ) {
        int boxMinX = minX - 1, boxMaxX = maxX + 1, boxMinZ = minZ - 1, boxMaxZ = maxZ + 1;

        LongOpenHashSet reached = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        long corner = Dwelling.column(boxMinX, boxMinZ);
        reached.add(corner);
        queue.enqueue(corner);

        while (!queue.isEmpty()) {
            long column = queue.dequeueLong();
            int x = Dwelling.columnX(column);
            int z = Dwelling.columnZ(column);
            for (Direction direction : Direction.Type.HORIZONTAL) {
                int nx = x + direction.getOffsetX();
                int nz = z + direction.getOffsetZ();
                if (nx < boxMinX || nx > boxMaxX || nz < boxMinZ || nz > boxMaxZ) continue;

                long next = Dwelling.column(nx, nz);
                if (columns.contains(next) || !reached.add(next)) continue;
                queue.enqueue(next);
            }
        }

        LongOpenHashSet footprint = new LongOpenHashSet(columns);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                long column = Dwelling.column(x, z);
                if (!reached.contains(column)) footprint.add(column);
            }
        }
        return footprint;
    }
}
