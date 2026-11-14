package parzival.cataclysm.character.build.power.morphing;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Variants described by a datapack, for mobs no amount of derivation can reach.
 *
 * <h2>Why this exists at all</h2>
 * <p>{@link MorphVariants} derives what it can, and that covers vanilla and every mod that
 * implements {@code VariantHolder} or backs its variants with a registry. What it cannot cover is a
 * mod that keeps its variant in a plain field with a bespoke setter — the same shape as vanilla's
 * own sheep, villager and panda, which are special-cased in code because we can compile against
 * them. We cannot compile against a mod we have never heard of.</p>
 *
 * <p>So the fallback is the one interface <b>every</b> entity in the game implements whether it
 * means to or not: it serialises itself. A pack describes the variant as the NBT vanilla would have
 * written, and it is handed straight back through {@code readCustomDataFromNbt}.</p>
 *
 * <pre>
 * data/&lt;pack&gt;/cataclysm_morph_variants/&lt;mob namespace&gt;/&lt;mob path&gt;.json
 *
 * {
 *   "required_mod": "some_mod",          // optional; the file is ignored when it is absent
 *   "variants": [
 *     { "key": "crimson", "name": "Crimson", "nbt": "{Variant:3}" }
 *   ]
 * }
 * </pre>
 *
 * <p>The NBT is <b>SNBT</b>, the same text {@code /data get} prints, so it can be copied off a live
 * entity rather than guessed at.</p>
 *
 * <h2>Trust</h2>
 * <p>Arbitrary NBT applied to an entity would be dangerous coming from a client — it could set
 * health, attributes, anything. It is safe here because it never comes from one: the wire carries
 * only a variant's <b>key</b>, and both sides resolve that key against the same files. A pack
 * author is already trusted; a client is not.</p>
 *
 * <p>A definition <b>replaces</b> the derived list for that mob rather than adding to it, so a pack
 * can also correct a mob we derive badly.</p>
 */
public final class MorphVariantDefinitions {

    private static final String DIRECTORY = "cataclysm_morph_variants";

    private static final Map<Identifier, List<MorphVariants.Variant>> DEFINED = new HashMap<>();

    private MorphVariantDefinitions() {}

    public static void register() {
        ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return Cataclysm.id("morph_variants");
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        load(manager);
                    }
                });

        // A reload changes what every connected client should be offering, and nothing else will
        // tell them. Also covers the server's own first load, harmlessly: nobody is connected yet.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(
                (server, resourceManager, success) -> MorphNetworking.broadcastVariants(server));
    }

    /** The pack-defined variants for this mob, or null to fall back to derivation. */
    public static List<MorphVariants.Variant> forEntity(Identifier entityId) {
        return DEFINED.get(entityId);
    }

    /**
     * Everything loaded, for sending to a client.
     *
     * <p><b>Why this has to be sent at all.</b> These are datapack files, so they load through
     * {@code ResourceType.SERVER_DATA} — and on a dedicated server that resource manager exists only
     * on the server. The client ran the same reload listener against its own resources, found nothing,
     * and drew a picker with no variants on it. In single-player the two halves share a JVM and the
     * map is simply already full, which is exactly why this worked everywhere it was tested and
     * nowhere it was played.</p>
     *
     * <p>Only pack-defined variants travel. The derived ones — a sheep's colours, a villager's
     * professions — are computed from a probe, which both sides can do for themselves.</p>
     */
    public static PacketByteBuf write() {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(DEFINED.size());

        DEFINED.forEach((mob, variants) -> {
            buf.writeIdentifier(mob);
            buf.writeVarInt(variants.size());

            for (MorphVariants.Variant variant : variants) {
                buf.writeString(variant.key());
                buf.writeString(variant.name());
                buf.writeNbt(variant.value() instanceof NbtCompound nbt ? nbt : new NbtCompound());
            }
        });

        return buf;
    }

    /** The server's definitions, replacing whatever this client had. */
    public static void read(PacketByteBuf buf) {
        Map<Identifier, List<MorphVariants.Variant>> received = new HashMap<>();

        int mobs = buf.readVarInt();
        for (int i = 0; i < mobs; i++) {
            Identifier mob = buf.readIdentifier();
            int count = buf.readVarInt();

            List<MorphVariants.Variant> variants = new ArrayList<>(count);
            for (int v = 0; v < count; v++) {
                String key = buf.readString();
                String name = buf.readString();
                variants.add(new MorphVariants.Variant(key, name, buf.readNbt()));
            }

            received.put(mob, variants);
        }

        DEFINED.clear();
        DEFINED.putAll(received);
        MorphVariants.invalidate();
    }

    private static void load(ResourceManager manager) {
        DEFINED.clear();

        for (Map.Entry<Identifier, Resource> entry
                : manager.findResources(DIRECTORY, path -> path.getPath().endsWith(".json")).entrySet()) {

            Identifier file = entry.getKey();
            Identifier mob = mobFrom(file);
            if (mob == null) continue;

            try (InputStreamReader reader = new InputStreamReader(entry.getValue().getInputStream())) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

                // A file describing another mod's mobs is skipped when that mod is absent. Without
                // this, uninstalling it would leave the picker offering variants that apply NBT
                // nothing reads — three identical cows, and no clue why.
                if (root.has("required_mod")
                        && !FabricLoader.getInstance().isModLoaded(root.get("required_mod").getAsString())) {
                    continue;
                }

                List<MorphVariants.Variant> variants = parse(root);

                if (!variants.isEmpty()) {
                    DEFINED.put(mob, variants);
                }
            } catch (Exception malformed) {
                // One bad file costs that mob its variants, not the reload.
                Cataclysm.LOGGER.error("[Morph] Could not read variant definition {}", file, malformed);
            }
        }

        // Derived answers are cached per type, and a reload can change them.
        MorphVariants.invalidate();

        if (!DEFINED.isEmpty()) {
            Cataclysm.LOGGER.info("[Morph] Loaded variant definitions for {} mob(s)", DEFINED.size());
        }
    }

    private static List<MorphVariants.Variant> parse(JsonObject root) {
        List<MorphVariants.Variant> variants = new ArrayList<>();

        JsonArray array = root.getAsJsonArray("variants");
        if (array == null) return variants;

        for (JsonElement element : array) {
            JsonObject entry = element.getAsJsonObject();

            String key = entry.get("key").getAsString();
            String name = entry.has("name") ? entry.get("name").getAsString() : key;

            NbtCompound nbt;
            try {
                nbt = StringNbtReader.parse(entry.get("nbt").getAsString());
            } catch (Exception malformed) {
                Cataclysm.LOGGER.error("[Morph] Variant '{}' has unreadable NBT", key, malformed);
                continue;
            }

            variants.add(new MorphVariants.Variant(key, name, nbt));
        }

        return variants;
    }

    /**
     * {@code pack:cataclysm_morph_variants/minecraft/sheep.json} to {@code minecraft:sheep}.
     *
     * <p>The mob's namespace is a directory rather than the file's own namespace, so one pack can
     * define variants for mobs from several mods.</p>
     */
    private static Identifier mobFrom(Identifier file) {
        String path = file.getPath();
        if (!path.startsWith(DIRECTORY + "/") || !path.endsWith(".json")) return null;

        String trimmed = path.substring(DIRECTORY.length() + 1, path.length() - ".json".length());
        int slash = trimmed.indexOf('/');
        if (slash < 0) return null;

        return new Identifier(trimmed.substring(0, slash), trimmed.substring(slash + 1));
    }
}
