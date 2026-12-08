package parzival.cataclysm.character.build.power.illagerrts.rts;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Block-only litematic import. Entities, commands, inventories and block-entity data are never executed. */
public final class RtsTemplate {
    public static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    public static final int MAX_BLOCKS = 32768;
    public record Entry(BlockPos pos, BlockState state) {}
    public final String name;
    public final int width, height, length;
    public final List<Entry> blocks;
    public final Set<BlockPos> positions;
    public final BitSet accessBlocks = new BitSet();
    public final RtsBuildOrder buildOrder;
    public final int[] preview=new int[24*24];

    public RtsTemplate(String name, List<Entry> raw) {
        if (raw.isEmpty() || raw.size() > MAX_BLOCKS) throw new IllegalArgumentException("Schematic must contain 1 to 32,768 blocks.");
        int minX = raw.stream().mapToInt(e -> e.pos.getX()).min().orElse(0);
        int minY = raw.stream().mapToInt(e -> e.pos.getY()).min().orElse(0);
        int minZ = raw.stream().mapToInt(e -> e.pos.getZ()).min().orElse(0);
        width = raw.stream().mapToInt(e -> e.pos.getX()).max().orElse(0) - minX + 1;
        height = raw.stream().mapToInt(e -> e.pos.getY()).max().orElse(0) - minY + 1;
        length = raw.stream().mapToInt(e -> e.pos.getZ()).max().orElse(0) - minZ + 1;
        if (width > 96 || height > 128 || length > 96) throw new IllegalArgumentException("Schematic exceeds 96 x 128 x 96 blocks.");
        this.name = name.substring(0, Math.min(80, name.length()));
        Map<BlockPos, BlockState> unique = new LinkedHashMap<>();
        for (Entry e : raw) {
            validate(e.state);
            if (!e.state.isAir()) unique.put(e.pos.add(-minX, -minY, -minZ), e.state);
        }
        if (unique.isEmpty()) throw new IllegalArgumentException("Schematic has no solid blocks.");
        blocks = unique.entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingInt((Entry e) -> e.pos.getY()).thenComparingLong(e -> e.pos.asLong())).toList();
        positions=Set.copyOf(unique.keySet());
        // Walkable schematic surfaces and stairs form the access route. Keep the saved
        // block indices unchanged: old worlds persist placement progress by index.
        for (int i=0;i<blocks.size();i++) {
            Entry e=blocks.get(i);
            boolean stairs=e.state.getBlock() instanceof net.minecraft.block.StairsBlock;
            boolean surface=stairs || e.state.isSideSolidFullSquare(net.minecraft.world.EmptyBlockView.INSTANCE,e.pos,net.minecraft.util.math.Direction.UP)
                    || e.state.getBlock() instanceof net.minecraft.block.SlabBlock;
            boolean headroom=true;
            for(int dy=1;dy<=2;dy++) {
                BlockState above=unique.get(e.pos.up(dy));
                if(above!=null&&!above.getCollisionShape(net.minecraft.world.EmptyBlockView.INSTANCE,e.pos.up(dy)).isEmpty())headroom=false;
            }
            int neighbors=0;
            for(var d:net.minecraft.util.math.Direction.Type.HORIZONTAL)if(unique.containsKey(e.pos.offset(d)))neighbors++;
            if(surface&&headroom&&(stairs||e.pos.getY()==0||neighbors>=2))accessBlocks.set(i);
        }
        buildOrder=new RtsBuildOrder(this);
        for(Entry e:blocks){int x=e.pos.getX()*24/width,z=e.pos.getZ()*24/length;
            preview[z*24+x]=0xFF000000|e.state.getMapColor(net.minecraft.world.EmptyBlockView.INSTANCE,BlockPos.ORIGIN).color;}
    }

    private static void validate(BlockState state) {
        if (state.isOf(Blocks.BEDROCK) || state.isOf(Blocks.BARRIER) || state.isOf(Blocks.COMMAND_BLOCK)
                || state.isOf(Blocks.CHAIN_COMMAND_BLOCK) || state.isOf(Blocks.REPEATING_COMMAND_BLOCK)
                || state.isOf(Blocks.STRUCTURE_BLOCK) || state.isOf(Blocks.JIGSAW)
                || state.isOf(Blocks.END_PORTAL) || state.isOf(Blocks.END_PORTAL_FRAME)
                || state.isOf(Blocks.NETHER_PORTAL) || state.isOf(Blocks.STRUCTURE_VOID)) {
            throw new IllegalArgumentException("Schematic contains unsupported special blocks.");
        }
    }
    private static BlockState state(NbtCompound nbt) {
        Identifier id = Identifier.tryParse(nbt.getString("Name"));
        if (id == null || !Registries.BLOCK.containsId(id)) throw new IllegalArgumentException("Unknown block in schematic: " + nbt.getString("Name"));
        return NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), nbt);
    }
    public static RtsTemplate importLitematic(byte[] compressed) throws IOException {
        if (compressed.length > MAX_FILE_BYTES) throw new IOException("Schematic file exceeds 2 MiB.");
        NbtCompound root;
        try (var input = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(compressed)))) {
            root = NbtIo.read(input, new NbtTagSizeTracker(16 * 1024 * 1024));
        }
        if (root.getInt("Version") < 4 || root.getInt("Version") > 7) throw new IOException("Supported litematic versions: 4 to 7.");
        NbtCompound regions = root.getCompound("Regions");
        if (regions.getSize() > 32) throw new IOException("Too many schematic regions.");
        List<Entry> entries = new ArrayList<>();
        for (String key : regions.getKeys()) {
            NbtCompound region = regions.getCompound(key), size = region.getCompound("Size"), origin = region.getCompound("Position");
            int sx = size.getInt("x"), sy = size.getInt("y"), sz = size.getInt("z");
            for(String axis:List.of("x","y","z"))if(Math.abs((long)origin.getInt(axis))>1000000)throw new IOException("Region offset is too large.");
            if (sx == 0 || sy == 0 || sz == 0 || Math.abs((long)sx) > 96 || Math.abs((long)sy) > 128 || Math.abs((long)sz) > 96
                    || Math.abs((long)sx * sy * sz) > 1048576) throw new IOException("Invalid region size.");
            int xSize = Math.abs(sx), ySize = Math.abs(sy), zSize = Math.abs(sz);
            NbtList list = region.getList("BlockStatePalette", NbtElement.COMPOUND_TYPE);
            if (list.isEmpty() || list.size() > 4096) throw new IOException("Invalid block palette.");
            List<BlockState> palette = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) palette.add(state(list.getCompound(i)));
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
            long[] data = region.getLongArray("BlockStates");
            long volume = (long)xSize * ySize * zSize;
            if (data.length < (volume * bits + 63) / 64) throw new IOException("Truncated schematic block data.");
            for (int y = 0; y < ySize; y++) for (int z = 0; z < zSize; z++) for (int x = 0; x < xSize; x++) {
                long bit = ((long)y * zSize * xSize + (long)z * xSize + x) * bits;
                int word = (int)(bit >>> 6), shift = (int)(bit & 63);
                long value = data[word] >>> shift;
                if (shift + bits > 64) value |= data[word + 1] << (64 - shift);
                int index = (int)(value & ((1L << bits) - 1));
                if (index >= palette.size()) throw new IOException("Invalid block palette index.");
                BlockState block = palette.get(index);
                if (block.isAir()) continue;
                BlockPos pos = new BlockPos(origin.getInt("x") + (sx < 0 ? sx + 1 : 0) + x,
                        origin.getInt("y") + (sy < 0 ? sy + 1 : 0) + y, origin.getInt("z") + (sz < 0 ? sz + 1 : 0) + z);
                entries.add(new Entry(pos, block));
                if (entries.size() > MAX_BLOCKS) throw new IOException("Schematic exceeds 32,768 blocks.");
            }
        }
        return new RtsTemplate(root.getCompound("Metadata").getString("Name"), entries);
    }
    public static RtsTemplate vanilla(String name, NbtCompound root) {
        NbtList palette = root.getList("palette", NbtElement.COMPOUND_TYPE), data = root.getList("blocks", NbtElement.COMPOUND_TYPE);
        if (palette.isEmpty()) palette = root.getList("palettes", NbtElement.LIST_TYPE).getList(0);
        List<Entry> blocks = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            NbtCompound b = data.getCompound(i); NbtList pos = b.getList("pos", NbtElement.INT_TYPE);
            BlockState state = state(palette.getCompound(b.getInt("state")));
            if (!state.isAir() && !state.isOf(Blocks.STRUCTURE_BLOCK) && !state.isOf(Blocks.JIGSAW)) blocks.add(new Entry(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)), state));
        }
        return new RtsTemplate(name, blocks);
    }
    public NbtCompound save() {
        NbtCompound nbt = new NbtCompound(); nbt.putString("Name", name);
        Map<BlockState, Integer> palette = new LinkedHashMap<>(); int[] data = new int[blocks.size() * 4];
        int i = 0;
        for (Entry e : blocks) { data[i++] = e.pos.getX(); data[i++] = e.pos.getY(); data[i++] = e.pos.getZ(); data[i++] = palette.computeIfAbsent(e.state, k -> palette.size()); }
        NbtList states = new NbtList(); for (BlockState state : palette.keySet()) states.add(NbtHelper.fromBlockState(state));
        nbt.put("Palette", states); nbt.putIntArray("Data", data); return nbt;
    }
    public static RtsTemplate load(NbtCompound nbt) {
        NbtList palette = nbt.getList("Palette", NbtElement.COMPOUND_TYPE); int[] data = nbt.getIntArray("Data");
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i + 3 < data.length; i += 4) entries.add(new Entry(new BlockPos(data[i], data[i+1], data[i+2]), state(palette.getCompound(data[i+3]))));
        return new RtsTemplate(nbt.getString("Name"), entries);
    }
}
