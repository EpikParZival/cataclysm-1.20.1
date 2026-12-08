package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The home behind one threshold, as {@link DwellingScanner} found it.
 *
 * <p>Stored as <b>columns</b>, not as the positions the scan walked. The scan only visits places a player
 * could stand; the space above them is what matters to a vampire who can fly. Each column holds the height
 * the building reaches there, so a pitched roof keeps its shape — standing on the roof is outside, as it
 * should be — while an open courtyard is filled up to the height of the walls around it. That is the whole
 * answer to the castle with no roof: its yard counts as inside up to the battlements, so landing in it from
 * above is entering it.</p>
 *
 * <p>The thresholds of a home bar their own cell only while they stand <b>open</b>: stepping through an
 * open door is entering, standing on a closed hatch is not. A threshold with nothing enclosed behind it —
 * a door in a fence, a house with a hole in the wall — is a home with no columns: a door of that kind still
 * bars its open doorway, a lone trapdoor bars nothing but its own opening (see {@link #cellsBar()}).</p>
 *
 * <p>The same object is used on both sides: the server scans it, {@link #write} sends it to the cursed
 * player's client, and the client builds its invisible walls from it ({@code ThresholdBarriers}) so it never
 * predicts a way in that the server would then take back.</p>
 */
public final class Dwelling {

    public static final long NO_THRESHOLD = Long.MIN_VALUE;

    /** The threshold this was scanned from — its owner is who gets asked. */
    public final long origin;

    /** Footprint column → the y the building reaches there (exclusive). Empty when nothing is enclosed. */
    private final Long2IntOpenHashMap tops;

    /**
     * Footprint column → where the forbidden space ends (exclusive): the bottom of the roof block where there
     * is a roof, the height of the walls over an open yard. Lower than {@link #tops} under a roof, so that
     * standing on a roof of stairs or slabs — feet inside the roof block's cell — is on the roof, not in the
     * house.
     */
    private final Long2IntOpenHashMap barriers;

    /** The walls: columns bordering the footprint → their height. Protected from breaking, not barred. */
    private final Long2IntOpenHashMap ring;

    /** Every threshold of the home, origin included → its height in blocks (2 for a door). */
    private final Long2ByteOpenHashMap thresholds;

    private final int minY;
    private final boolean cellsBar;

    /** Stands in for a threshold not scanned yet — never cached, never sent as a change on its own. */
    public final boolean placeholder;

    /** A place to stand just outside the origin threshold, when the scan found one. */
    @Nullable
    public final BlockPos exit;

    public final long scannedAtTick;
    public final long scanMicros;

    /** Everything this home covers — footprint, walls and thresholds — for quick rejection. */
    private final Box bounds;

    Dwelling(long origin, Long2IntOpenHashMap tops, Long2IntOpenHashMap barriers, Long2IntOpenHashMap ring,
             Long2ByteOpenHashMap thresholds, int minY, boolean cellsBar, boolean placeholder,
             @Nullable BlockPos exit, long scannedAtTick, long scanMicros) {
        this.origin = origin;
        this.tops = tops;
        this.barriers = barriers;
        this.ring = ring;
        this.thresholds = thresholds;
        this.minY = minY;
        this.cellsBar = cellsBar;
        this.placeholder = placeholder;
        this.exit = exit;
        this.scannedAtTick = scannedAtTick;
        this.scanMicros = scanMicros;
        this.bounds = measure();
    }

    /**
     * A home that is only its threshold — used until a real scan has run, and when nothing is enclosed. A
     * door's open doorway still bars the way; a lone trapdoor's does not, since an unenclosed trapdoor is
     * a shutter, a table or a path far more often than a way in.
     */
    static Dwelling thresholdOnly(long origin, byte height, @Nullable BlockPos exit, long tick, long micros,
                                  boolean placeholder) {
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        cells.put(origin, height);
        return new Dwelling(origin, new Long2IntOpenHashMap(), new Long2IntOpenHashMap(), new Long2IntOpenHashMap(),
                cells, Integer.MAX_VALUE, height > 1, placeholder, exit, tick, micros);
    }

    public boolean isEnclosed() {
        return !tops.isEmpty();
    }

    public LongSet thresholds() {
        return thresholds.keySet();
    }

    /** Whether standing in one of this home's thresholds, while it is open, counts as being inside. */
    public boolean cellsBar() {
        return cellsBar;
    }

    public int minY() {
        return minY;
    }

    public Box bounds() {
        return bounds;
    }

    /** Where the forbidden space ends in this column (exclusive), or {@link Integer#MIN_VALUE} if it is not one. */
    public int barrierAt(int x, int z) {
        return barriers.getOrDefault(column(x, z), Integer.MIN_VALUE);
    }

    /** Height in blocks of the threshold stored at this key, or 0 if it is not one of this home's. */
    public int thresholdHeight(long threshold) {
        return thresholds.getOrDefault(threshold, (byte) 0);
    }

    /** Whether feet at this position are inside the footprint — under its roof, or below its walls' height. */
    public boolean inFootprint(Vec3d pos) {
        int barrier = barrierAt(MathHelper.floor(pos.x), MathHelper.floor(pos.z));
        return barrier != Integer.MIN_VALUE && pos.y >= minY && pos.y < barrier;
    }

    /** The threshold whose cell these feet stand in, or {@link #NO_THRESHOLD}. */
    public long thresholdAt(Vec3d pos) {
        int x = MathHelper.floor(pos.x);
        int y = MathHelper.floor(pos.y);
        int z = MathHelper.floor(pos.z);
        for (Long2ByteMap.Entry entry : thresholds.long2ByteEntrySet()) {
            long threshold = entry.getLongKey();
            if (BlockPos.unpackLongX(threshold) != x || BlockPos.unpackLongZ(threshold) != z) continue;
            int bottom = BlockPos.unpackLongY(threshold);
            if (y >= bottom && y < bottom + entry.getByteValue()) return threshold;
        }
        return NO_THRESHOLD;
    }

    /**
     * Whether a position is in the home or any of its thresholds, open or not. The cautious answer, used to
     * choose where to put someone: never a place that might be inside.
     */
    public boolean contains(Vec3d pos) {
        return inFootprint(pos) || thresholdAt(pos) != NO_THRESHOLD;
    }

    /** Whether a block belongs to the building: footprint, walls or a threshold. Scott may not break these. */
    public boolean coversBlock(BlockPos pos) {
        if (!bounds.expand(1.0D).contains(Vec3d.ofCenter(pos))) return false;

        long column = column(pos.getX(), pos.getZ());
        int top = tops.getOrDefault(column, Integer.MIN_VALUE);
        if (top == Integer.MIN_VALUE) {
            top = ring.getOrDefault(column, Integer.MIN_VALUE);
        }
        if (top != Integer.MIN_VALUE && pos.getY() >= minY - 1 && pos.getY() < top) {
            return true;
        }
        return thresholdAt(Vec3d.ofBottomCenter(pos)) != NO_THRESHOLD;
    }

    /** Whether a column is part of the footprint at all — used to find the nearest way out. */
    public boolean coversColumn(int x, int z) {
        return tops.containsKey(column(x, z));
    }

    public double squaredDistanceToOrigin(Vec3d pos) {
        double dx = BlockPos.unpackLongX(origin) + 0.5D - pos.x;
        double dy = BlockPos.unpackLongY(origin) - pos.y;
        double dz = BlockPos.unpackLongZ(origin) + 0.5D - pos.z;
        return dx * dx + dy * dy + dz * dz;
    }

    static long column(int x, int z) {
        return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
    }

    static int columnX(long column) {
        return (int) column;
    }

    static int columnZ(long column) {
        return (int) (column >>> 32);
    }

    private Box measure() {
        double minX = Double.MAX_VALUE, minYd = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;

        for (Long2IntOpenHashMap columns : new Long2IntOpenHashMap[]{tops, ring}) {
            for (Long2IntMap.Entry entry : columns.long2IntEntrySet()) {
                int x = columnX(entry.getLongKey());
                int z = columnZ(entry.getLongKey());
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x + 1);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z + 1);
                minYd = Math.min(minYd, minY - 1);
                maxY = Math.max(maxY, entry.getIntValue());
            }
        }
        for (Long2ByteMap.Entry entry : thresholds.long2ByteEntrySet()) {
            long threshold = entry.getLongKey();
            int x = BlockPos.unpackLongX(threshold);
            int y = BlockPos.unpackLongY(threshold);
            int z = BlockPos.unpackLongZ(threshold);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x + 1);
            minYd = Math.min(minYd, y);
            maxY = Math.max(maxY, y + entry.getByteValue());
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z + 1);
        }
        return new Box(minX, minYd, minZ, maxX, maxY, maxZ);
    }

    // -------------------------------------------------------------------------
    // To the client
    // -------------------------------------------------------------------------

    public void write(PacketByteBuf buf) {
        buf.writeLong(origin);
        buf.writeInt(minY);
        buf.writeBoolean(cellsBar);
        writeColumns(buf, tops);
        writeColumns(buf, barriers);
        writeColumns(buf, ring);
        buf.writeVarInt(thresholds.size());
        for (Long2ByteMap.Entry entry : thresholds.long2ByteEntrySet()) {
            buf.writeLong(entry.getLongKey());
            buf.writeByte(entry.getByteValue());
        }
    }

    public static Dwelling read(PacketByteBuf buf) {
        long origin = buf.readLong();
        int minY = buf.readInt();
        boolean cellsBar = buf.readBoolean();
        Long2IntOpenHashMap tops = readColumns(buf);
        Long2IntOpenHashMap barriers = readColumns(buf);
        Long2IntOpenHashMap ring = readColumns(buf);
        int count = buf.readVarInt();
        Long2ByteOpenHashMap thresholds = new Long2ByteOpenHashMap(count);
        for (int i = 0; i < count; i++) {
            thresholds.put(buf.readLong(), buf.readByte());
        }
        return new Dwelling(origin, tops, barriers, ring, thresholds, minY, cellsBar, false, null, 0L, 0L);
    }

    private static void writeColumns(PacketByteBuf buf, Long2IntOpenHashMap columns) {
        buf.writeVarInt(columns.size());
        for (Long2IntMap.Entry entry : columns.long2IntEntrySet()) {
            buf.writeInt(columnX(entry.getLongKey()));
            buf.writeInt(columnZ(entry.getLongKey()));
            buf.writeInt(entry.getIntValue());
        }
    }

    private static Long2IntOpenHashMap readColumns(PacketByteBuf buf) {
        int count = buf.readVarInt();
        Long2IntOpenHashMap columns = new Long2IntOpenHashMap(count);
        for (int i = 0; i < count; i++) {
            int x = buf.readInt();
            int z = buf.readInt();
            columns.put(column(x, z), buf.readInt());
        }
        return columns;
    }

    /** For {@code /threshold info}. */
    public String describe() {
        if (!isEnclosed()) {
            return cellsBar
                    ? "nothing enclosed behind it; only its open doorway bars the way"
                    : "nothing enclosed behind it; it only cannot be opened";
        }
        int highest = Integer.MIN_VALUE;
        for (Long2IntMap.Entry entry : tops.long2IntEntrySet()) {
            highest = Math.max(highest, entry.getIntValue());
        }
        return tops.size() + " columns, y " + minY + " to " + (highest - 1) + ", " + thresholds.size()
                + " threshold(s)";
    }
}
