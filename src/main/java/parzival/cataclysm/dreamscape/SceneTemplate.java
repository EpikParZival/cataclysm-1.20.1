package parzival.cataclysm.dreamscape;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.AbstractNbtNumber;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.nbt.NbtTagSizeTracker;
import net.minecraft.nbt.NbtTypes;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import parzival.cataclysm.Cataclysm;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * A scene's export, read into what gets placed.
 *
 * <p>The builds are made in a much newer Minecraft than this one, so the file is read here rather than by
 * vanilla's structure loader, which would see every block as air: the palette's keys are {@code id} and
 * {@code properties} there, block entities carry {@code components}, text is stored as tags rather than
 * JSON. Both spellings are accepted, so an export from 1.20.1 itself reads too.</p>
 *
 * <p>Read entry by entry off the stream: a whole street is over a million block entries, and the tree of
 * them all would be hundreds of megabytes on a live server for the length of a build.</p>
 */
final class SceneTemplate {

    /**
     * Blocks newer than 1.20.1, as the nearest thing it has. Used only when the block is not registered,
     * so a mod that adds the real one (VanillaBackport does the pale garden) wins.
     */
    private static final Map<String, String> NEWER_BLOCKS = new HashMap<>();

    static {
        for (String age : new String[]{"", "exposed_", "weathered_", "oxidized_"}) {
            for (String wax : new String[]{"", "waxed_"}) {
                String copper = wax + age;
                NEWER_BLOCKS.put(copper + "copper_chain", "chain");
                NEWER_BLOCKS.put(copper + "lightning_rod", "lightning_rod");
                NEWER_BLOCKS.put(copper + "copper_lantern", "lantern");
                NEWER_BLOCKS.put(copper + "copper_bars", "iron_bars");
                NEWER_BLOCKS.put(copper + "copper_door", "iron_door");
                NEWER_BLOCKS.put(copper + "copper_trapdoor", "iron_trapdoor");
                NEWER_BLOCKS.put(copper + "copper_chest", "chest");
                NEWER_BLOCKS.put(copper + "copper_golem_statue", "air");
                String block = age.isEmpty() ? "copper_block" : age + "copper";
                NEWER_BLOCKS.put(copper + "copper_bulb", wax + block);
                NEWER_BLOCKS.put(copper + "copper_grate", wax + block);
                NEWER_BLOCKS.put(copper + "chiseled_copper", wax + block);
            }
        }
        NEWER_BLOCKS.put("iron_chain", "chain");
        NEWER_BLOCKS.put("copper_torch", "torch");
        NEWER_BLOCKS.put("copper_wall_torch", "wall_torch");
        NEWER_BLOCKS.put("tuff_stairs", "andesite_stairs");
        NEWER_BLOCKS.put("tuff_slab", "andesite_slab");
        NEWER_BLOCKS.put("tuff_wall", "andesite_wall");
        NEWER_BLOCKS.put("polished_tuff", "polished_andesite");
        NEWER_BLOCKS.put("polished_tuff_stairs", "polished_andesite_stairs");
        NEWER_BLOCKS.put("polished_tuff_slab", "polished_andesite_slab");
        NEWER_BLOCKS.put("polished_tuff_wall", "andesite_wall");
        NEWER_BLOCKS.put("chiseled_tuff", "tuff");
        NEWER_BLOCKS.put("tuff_bricks", "stone_bricks");
        NEWER_BLOCKS.put("tuff_brick_stairs", "stone_brick_stairs");
        NEWER_BLOCKS.put("tuff_brick_slab", "stone_brick_slab");
        NEWER_BLOCKS.put("tuff_brick_wall", "stone_brick_wall");
        NEWER_BLOCKS.put("chiseled_tuff_bricks", "chiseled_stone_bricks");
        NEWER_BLOCKS.put("crafter", "dropper");
        NEWER_BLOCKS.put("trial_spawner", "air");
        NEWER_BLOCKS.put("vault", "air");
        NEWER_BLOCKS.put("heavy_core", "air");
        NEWER_BLOCKS.put("short_grass", "grass");
    }

    /** Raise when the reading itself changes, so every scene is built again with it. */
    private static final int FORMAT = 1;

    /** Part of each scene's fingerprint: a new substitution here rebuilds the scenes it applies to. */
    static String conversionRules() {
        return FORMAT + ";" + new java.util.TreeMap<>(NEWER_BLOCKS);
    }

    /** Text keys that are booleans in JSON and bytes in a tag. */
    private static final Set<String> TEXT_FLAGS = Set.of("bold", "italic", "underlined", "strikethrough", "obfuscated");

    final BlockBox box;
    final int count;
    final int[] x;
    final int[] y;
    final int[] z;
    final BlockState[] states;
    final Map<Integer, NbtCompound> blockEntities;
    /** Ids this server has no block for, with how many were left out. */
    final Map<String, Integer> missing;
    /** Ids built as something else, with how many. */
    final Map<String, Integer> substituted;
    final int entitiesSkipped;

    private SceneTemplate(BlockBox box, int count, int[] x, int[] y, int[] z, BlockState[] states,
                          Map<Integer, NbtCompound> blockEntities, Map<String, Integer> missing,
                          Map<String, Integer> substituted, int entitiesSkipped) {
        this.box = box;
        this.count = count;
        this.x = x;
        this.y = y;
        this.z = z;
        this.states = states;
        this.blockEntities = blockEntities;
        this.missing = missing;
        this.substituted = substituted;
        this.entitiesSkipped = entitiesSkipped;
    }

    static SceneTemplate read(InputStream raw, DreamScene scene) throws IOException {
        IntArrayList xs = new IntArrayList();
        IntArrayList ys = new IntArrayList();
        IntArrayList zs = new IntArrayList();
        IntArrayList paletteIndex = new IntArrayList();
        Map<Integer, NbtCompound> rawEntities = new HashMap<>();
        NbtList palette = null;
        int entities = 0;

        DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw), 1 << 16));
        if (in.readByte() != NbtElement.COMPOUND_TYPE) throw new IOException("not a structure file");
        in.readUTF();

        while (true) {
            byte type = in.readByte();
            if (type == NbtElement.END_TYPE) break;
            String key = in.readUTF();

            if (key.equals("blocks") && type == NbtElement.LIST_TYPE) {
                byte elementType = in.readByte();
                int size = in.readInt();
                if (size > 0 && elementType != NbtElement.COMPOUND_TYPE) throw new IOException("blocks are not compounds");
                for (int i = 0; i < size; i++) {
                    NbtCompound entry = NbtCompound.TYPE.read(in, 1, NbtTagSizeTracker.EMPTY);
                    NbtList pos = entry.getList("pos", NbtElement.INT_TYPE);
                    xs.add(pos.getInt(0));
                    ys.add(pos.getInt(1));
                    zs.add(pos.getInt(2));
                    paletteIndex.add(entry.getInt("state"));
                    if (entry.contains("nbt", NbtElement.COMPOUND_TYPE)) rawEntities.put(xs.size() - 1, entry.getCompound("nbt"));
                }
                continue;
            }

            NbtElement value = NbtTypes.byId(type).read(in, 1, NbtTagSizeTracker.EMPTY);
            if (key.equals("palette") && value instanceof NbtList list) {
                palette = list;
            } else if (key.equals("palettes") && value instanceof NbtList list && !list.isEmpty() && palette == null) {
                palette = list.getList(0);
            } else if (key.equals("entities") && value instanceof NbtList list) {
                entities = list.size();
            }
        }
        if (palette == null) throw new IOException("no palette");

        Map<String, Integer> missing = new HashMap<>();
        Map<String, Integer> substituted = new HashMap<>();
        Block[] exported = new Block[palette.size()];
        BlockState[] resolved = new BlockState[palette.size()];
        String[] names = new String[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            NbtCompound entry = palette.getCompound(i);
            String name = entry.contains("Name") ? entry.getString("Name") : entry.getString("id");
            NbtCompound properties = entry.contains("Properties") ? entry.getCompound("Properties") : entry.getCompound("properties");
            names[i] = name;
            Identifier id = Identifier.tryParse(name);
            exported[i] = id == null ? null : Registries.BLOCK.getOrEmpty(id).orElse(null);
            resolved[i] = resolve(id, properties, scene, exported[i]);
        }

        // The cut is decided by the export's own top block, before anything is replaced, since the marker
        // is usually one of the blocks being replaced elsewhere.
        Block marker = scene.cutAway();
        Long2LongOpenHashMap tops = new Long2LongOpenHashMap();
        tops.defaultReturnValue(Long.MIN_VALUE);
        if (marker != null) {
            for (int i = 0; i < xs.size(); i++) {
                int p = paletteIndex.getInt(i);
                if (isAir(names[p])) continue;
                long column = column(xs.getInt(i), zs.getInt(i));
                long top = tops.get(column);
                if (top == Long.MIN_VALUE || ys.getInt(i) > (int) (top >> 32)) {
                    tops.put(column, ((long) ys.getInt(i) << 32) | (p & 0xFFFFFFFFL));
                }
            }
        }

        List<Integer> kept = new ArrayList<>();
        for (int i = 0; i < xs.size(); i++) {
            int p = paletteIndex.getInt(i);
            if (resolved[p].isAir()) {
                if (!isAir(names[p]) && exported[p] == null) count(isKnownNewer(names[p]) ? substituted : missing, names[p]);
                continue;
            }
            if (marker != null) {
                int top = (int) tops.get(column(xs.getInt(i), zs.getInt(i)));
                if (exported[top] == marker) continue;
            }
            if (exported[p] == null) count(substituted, names[p]);
            kept.add(i);
        }

        // Chunk by chunk, bottom up, so a build touches each chunk once.
        kept.sort((a, b) -> {
            int chunk = Long.compare(chunkKey(xs.getInt(a), zs.getInt(a)), chunkKey(xs.getInt(b), zs.getInt(b)));
            return chunk != 0 ? chunk : Integer.compare(ys.getInt(a), ys.getInt(b));
        });

        int n = kept.size();
        int[] x = new int[n];
        int[] y = new int[n];
        int[] z = new int[n];
        BlockState[] states = new BlockState[n];
        Map<Integer, NbtCompound> blockEntities = new HashMap<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int k = 0; k < n; k++) {
            int i = kept.get(k);
            x[k] = xs.getInt(i);
            y[k] = ys.getInt(i);
            z[k] = zs.getInt(i);
            states[k] = resolved[paletteIndex.getInt(i)];
            NbtCompound nbt = rawEntities.get(i);
            if (nbt != null && states[k].hasBlockEntity()) blockEntities.put(k, downgradeBlockEntity(nbt));
            minX = Math.min(minX, x[k]);
            minY = Math.min(minY, y[k]);
            minZ = Math.min(minZ, z[k]);
            maxX = Math.max(maxX, x[k]);
            maxY = Math.max(maxY, y[k]);
            maxZ = Math.max(maxZ, z[k]);
        }
        BlockBox box = n == 0 ? new BlockBox(0, 0, 0, 0, 0, 0) : new BlockBox(minX, minY, minZ, maxX, maxY, maxZ);
        return new SceneTemplate(box, n, x, y, z, states, blockEntities, missing, substituted, entities);
    }

    private static BlockState resolve(Identifier id, NbtCompound properties, DreamScene scene, Block exported) {
        if (id == null) return Blocks.AIR.getDefaultState();

        Block replacement = exported == null ? null : scene.replacements().get(exported);
        Identifier target;
        if (replacement != null) {
            target = Registries.BLOCK.getId(replacement);
        } else if (exported != null) {
            target = id;
        } else {
            String newer = NEWER_BLOCKS.get(id.getPath());
            if (newer == null || !id.getNamespace().equals("minecraft")) return Blocks.AIR.getDefaultState();
            target = new Identifier("minecraft", newer);
        }

        // Properties the target does not have are ignored by toBlockState, so a chain keeps its axis and a
        // stair from tuff keeps its shape.
        NbtCompound state = new NbtCompound();
        state.putString("Name", target.toString());
        state.put("Properties", properties.copy());
        return NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), state);
    }

    private static boolean isKnownNewer(String name) {
        Identifier id = Identifier.tryParse(name);
        return id != null && id.getNamespace().equals("minecraft") && NEWER_BLOCKS.containsKey(id.getPath());
    }

    private static boolean isAir(String name) {
        return name.endsWith(":air") || name.endsWith(":cave_air") || name.endsWith(":void_air");
    }

    private static long column(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    private static long chunkKey(int x, int z) {
        return ((long) (x >> 4) << 32) | ((z >> 4) & 0xFFFFFFFFL);
    }

    private static void count(Map<String, Integer> counts, String name) {
        counts.merge(name, 1, Integer::sum);
    }

    // -------------------------------------------------------------------------
    // Block entity data, newer format to 1.20.1's
    // -------------------------------------------------------------------------

    private static NbtCompound downgradeBlockEntity(NbtCompound source) {
        NbtCompound nbt = source.copy();
        nbt.remove("components");
        nbt.remove("id");
        nbt.remove("x");
        nbt.remove("y");
        nbt.remove("z");

        if (nbt.contains("Items", NbtElement.LIST_TYPE)) {
            NbtList items = nbt.getList("Items", NbtElement.COMPOUND_TYPE);
            NbtList converted = new NbtList();
            for (int i = 0; i < items.size(); i++) {
                NbtCompound item = downgradeItem(items.getCompound(i));
                if (item != null) converted.add(item);
            }
            nbt.put("Items", converted);
        }
        for (String side : new String[]{"front_text", "back_text"}) {
            if (nbt.contains(side, NbtElement.COMPOUND_TYPE)) downgradeSignText(nbt.getCompound(side));
        }
        if (nbt.contains("profile", NbtElement.COMPOUND_TYPE)) {
            nbt.put("SkullOwner", downgradeProfile(nbt.getCompound("profile")));
            nbt.remove("profile");
        }
        return nbt;
    }

    /** Item and count survive; the newer item components have no general translation, and are dropped. */
    private static NbtCompound downgradeItem(NbtCompound item) {
        String id = item.getString("id");
        if (id.isEmpty() || Registries.ITEM.getOrEmpty(Identifier.tryParse(id)).isEmpty()) return null;
        NbtCompound converted = new NbtCompound();
        converted.putString("id", id);
        int count = item.contains("Count") ? item.getByte("Count") : (item.contains("count") ? item.getInt("count") : 1);
        converted.putByte("Count", (byte) Math.max(1, Math.min(127, count)));
        if (item.contains("Slot")) converted.putByte("Slot", item.getByte("Slot"));
        if (item.contains("tag", NbtElement.COMPOUND_TYPE)) converted.put("tag", item.getCompound("tag").copy());
        return converted;
    }

    private static void downgradeSignText(NbtCompound side) {
        for (String key : new String[]{"messages", "filtered_messages"}) {
            if (!side.contains(key, NbtElement.LIST_TYPE)) continue;
            NbtList lines = (NbtList) side.get(key);
            NbtList converted = new NbtList();
            for (NbtElement line : lines) converted.add(NbtString.of(textJson(line)));
            side.put(key, converted);
        }
    }

    private static String textJson(NbtElement line) {
        // A newer list that mixed strings and compounds wraps each string as {"": "..."}.
        if (line instanceof NbtCompound wrapped && wrapped.getSize() == 1 && wrapped.contains("")) {
            line = wrapped.get("");
        }
        if (line instanceof NbtString string) {
            String value = string.asString();
            // Already JSON in an older export; plain text in a newer one.
            if (value.startsWith("{") || value.startsWith("[") || value.startsWith("\"")) {
                try {
                    Text text = Text.Serializer.fromJson(value);
                    if (text != null) return Text.Serializer.toJson(text);
                } catch (Exception ignored) {
                }
            }
            return Text.Serializer.toJson(Text.literal(value));
        }
        try {
            Text text = Text.Serializer.fromJson(toJson(line));
            if (text != null) return Text.Serializer.toJson(text);
        } catch (Exception ignored) {
        }
        return Text.Serializer.toJson(Text.empty());
    }

    private static JsonElement toJson(NbtElement element) {
        if (element instanceof NbtCompound compound) {
            JsonObject object = new JsonObject();
            for (String key : compound.getKeys()) {
                NbtElement value = compound.get(key);
                if (TEXT_FLAGS.contains(key) && value instanceof AbstractNbtNumber number) {
                    object.add(key, new JsonPrimitive(number.byteValue() != 0));
                } else {
                    object.add(key, toJson(value));
                }
            }
            return object;
        }
        if (element instanceof NbtList list) {
            JsonArray array = new JsonArray();
            for (NbtElement value : list) array.add(toJson(value));
            return array;
        }
        if (element instanceof AbstractNbtNumber number) return new JsonPrimitive(number.numberValue());
        return new JsonPrimitive(element.asString());
    }

    /** {@code {name, id, properties: [{name, value, signature}]}} to 1.20.1's {@code SkullOwner}. */
    private static NbtCompound downgradeProfile(NbtCompound profile) {
        NbtCompound owner = new NbtCompound();
        if (profile.contains("name")) owner.putString("Name", profile.getString("name"));
        if (profile.containsUuid("id")) owner.putUuid("Id", profile.getUuid("id"));
        NbtList properties = profile.getList("properties", NbtElement.COMPOUND_TYPE);
        if (!properties.isEmpty()) {
            NbtCompound byName = new NbtCompound();
            for (int i = 0; i < properties.size(); i++) {
                NbtCompound property = properties.getCompound(i);
                String name = property.getString("name");
                NbtCompound value = new NbtCompound();
                value.putString("Value", property.getString("value"));
                if (property.contains("signature")) value.putString("Signature", property.getString("signature"));
                NbtList values = byName.getList(name, NbtElement.COMPOUND_TYPE);
                values.add(value);
                byName.put(name, values);
            }
            owner.put("Properties", byName);
        }
        return owner;
    }

    void logReport(DreamScene scene) {
        Cataclysm.LOGGER.info("[Dreamscape] {}: {} blocks, {} block entities, inside {}x{}x{}",
                scene, count, blockEntities.size(), box.getBlockCountX(), box.getBlockCountY(), box.getBlockCountZ());
        if (!substituted.isEmpty()) {
            Cataclysm.LOGGER.info("[Dreamscape] {}: built as their nearest 1.20.1 block, or left out on purpose: {}", scene, substituted);
        }
        if (!missing.isEmpty()) {
            Cataclysm.LOGGER.warn("[Dreamscape] {}: no such block here, left out: {}. Add them to SceneTemplate.NEWER_BLOCKS or a replace() on the scene.",
                    scene, missing);
        }
        if (entitiesSkipped > 0) {
            Cataclysm.LOGGER.warn("[Dreamscape] {}: the export has {} entities; entities are not placed yet", scene, entitiesSkipped);
        }
    }
}
