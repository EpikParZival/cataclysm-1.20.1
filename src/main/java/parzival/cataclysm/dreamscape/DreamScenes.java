package parzival.cataclysm.dreamscape;

import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every dreamscape, numbered as in the story's list.
 *
 * <p>Adding one: put the export and its three JSON files in place (see {@link DreamScene}), then
 * register it here. A scene is built the first time the server starts with it, and again whenever
 * its export or its build rules change.</p>
 */
public final class DreamScenes {

    private static final Map<String, DreamScene> BY_ID = new LinkedHashMap<>();
    private static final Map<RegistryKey<World>, DreamScene> BY_WORLD = new HashMap<>();

    /** #2: a Berlin street at night, under two moons. Built on emerald, which is cut away. */
    public static final DreamScene BERLIN_STREET = register(DreamScene.builder(2, "berlin_street", DreamScene.Tier.CURRENT_LOOP)
            .spawn(92.5, 18, 58.5, -90)
            .cutAway(Blocks.EMERALD_BLOCK)
            .replace(Blocks.EMERALD_BLOCK, Blocks.STONE)
            .replace(Blocks.SPAWNER, Blocks.STONE)
            .build());

    private DreamScenes() {
    }

    private static DreamScene register(DreamScene scene) {
        if (BY_ID.put(scene.id(), scene) != null) {
            throw new IllegalStateException("Two dreamscapes are called " + scene.id());
        }
        BY_WORLD.put(scene.worldKey(), scene);
        return scene;
    }

    public static Collection<DreamScene> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    /** By id, or by its number in the list. */
    @Nullable
    public static DreamScene find(String name) {
        DreamScene scene = BY_ID.get(name);
        if (scene != null) return scene;
        for (DreamScene candidate : BY_ID.values()) {
            if (String.valueOf(candidate.number()).equals(name)) return candidate;
        }
        return null;
    }

    @Nullable
    public static DreamScene byWorld(RegistryKey<World> world) {
        return BY_WORLD.get(world);
    }
}
