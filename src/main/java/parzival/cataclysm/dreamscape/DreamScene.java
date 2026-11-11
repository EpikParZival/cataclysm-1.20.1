package parzival.cataclysm.dreamscape;

import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One dreamscape: a place, built from a structure export, in a dimension of its own.
 *
 * <p>Everything a scene is made of is named after its id. For {@code berlin_street}:</p>
 * <pre>
 * data/cataclysm/dreamscape/scenes/berlin_street.nbt        the export, as Litematica saves it
 * data/cataclysm/dimension/dreamscape/berlin_street.json    the void world it is built in
 * data/cataclysm/dimension_type/dreamscape/berlin_street.json   its time and light
 * data/cataclysm/worldgen/biome/dreamscape/berlin_street.json   its sky, fog and sounds
 * </pre>
 *
 * <p>Positions here (the spawn, the exits) are in the export's own coordinates: block (0, 0, 0) is
 * its corner. {@code /dreamscape where} prints them while standing in the scene.</p>
 */
public final class DreamScene {

    /** How likely a scene is to be dreamt, by where it sits in the story. */
    public enum Tier {
        CURRENT_LOOP(20),
        PREVIOUS_LOOP(8),
        PERFECT_CUT(3),
        ORIGIN(1);

        final int weight;

        Tier(int weight) {
            this.weight = weight;
        }
    }

    /** Where the export's corner is put in its dimension. */
    public static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    private final int number;
    private final String id;
    private final Tier tier;
    private final Vec3d spawn;
    private final float yaw;
    private final List<Box> exits;
    @Nullable
    private final Block cutAway;
    private final Map<Block, Block> replace;
    private final SceneFeature feature;
    private final RegistryKey<World> worldKey;

    private DreamScene(Builder builder) {
        this.number = builder.number;
        this.id = builder.id;
        this.tier = builder.tier;
        this.spawn = builder.spawn;
        this.yaw = builder.yaw;
        this.exits = List.copyOf(builder.exits);
        this.cutAway = builder.cutAway;
        this.replace = Map.copyOf(builder.replace);
        this.feature = builder.feature;
        this.worldKey = RegistryKey.of(RegistryKeys.WORLD, Cataclysm.id("dreamscape/" + id));
    }

    public static Builder builder(int number, String id, Tier tier) {
        return new Builder(number, id, tier);
    }

    public int number() {
        return number;
    }

    public String id() {
        return id;
    }

    public Tier tier() {
        return tier;
    }

    public float yaw() {
        return yaw;
    }

    public SceneFeature feature() {
        return feature;
    }

    public RegistryKey<World> worldKey() {
        return worldKey;
    }

    public Identifier structure() {
        return Cataclysm.id("dreamscape/scenes/" + id + ".nbt");
    }

    @Nullable
    public Block cutAway() {
        return cutAway;
    }

    public Map<Block, Block> replacements() {
        return replace;
    }

    public Vec3d spawnInWorld() {
        return spawn.add(ORIGIN.getX(), ORIGIN.getY(), ORIGIN.getZ());
    }

    public boolean inExit(Box playerBox) {
        for (Box exit : exits) {
            if (exit.offset(ORIGIN).intersects(playerBox)) return true;
        }
        return false;
    }

    /** Everything that changes what gets built, so changing any of it rebuilds the scene. */
    String buildRules() {
        StringBuilder rules = new StringBuilder("cut=").append(cutAway == null ? "-" : Registries.BLOCK.getId(cutAway));
        replace.entrySet().stream()
                .map(entry -> Registries.BLOCK.getId(entry.getKey()) + ">" + Registries.BLOCK.getId(entry.getValue()))
                .sorted()
                .forEach(rule -> rules.append(';').append(rule));
        return rules.toString();
    }

    @Override
    public String toString() {
        return "#" + number + " " + id;
    }

    public static final class Builder {
        private final int number;
        private final String id;
        private final Tier tier;
        private Vec3d spawn = Vec3d.ZERO;
        private float yaw;
        private final List<Box> exits = new ArrayList<>();
        @Nullable
        private Block cutAway;
        private final Map<Block, Block> replace = new LinkedHashMap<>();
        private SceneFeature feature = SceneFeature.NONE;

        private Builder(int number, String id, Tier tier) {
            this.number = number;
            this.id = id;
            this.tier = tier;
        }

        /** Where the dreamer arrives, and which way they face (0 south, -90 east, 90 west, 180 north). */
        public Builder spawn(double x, double y, double z, float yaw) {
            this.spawn = new Vec3d(x, y, z);
            this.yaw = yaw;
            return this;
        }

        /** Walking into this box wakes the dreamer. Corners are inclusive block coordinates. */
        public Builder exit(int x1, int y1, int z1, int x2, int y2, int z2) {
            exits.add(new Box(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                    Math.max(x1, x2) + 1, Math.max(y1, y2) + 1, Math.max(z1, z2) + 1));
            return this;
        }

        /**
         * A marker block the scene was built on: every column whose top block is this is left out
         * entirely, down to the bottom, so the scene ends where the build does.
         */
        public Builder cutAway(Block marker) {
            this.cutAway = marker;
            return this;
        }

        /** Builds {@code with} wherever the export has {@code from}. Applied after the cut. */
        public Builder replace(Block from, Block with) {
            replace.put(from, with);
            return this;
        }

        /** What makes this scene more than a place. */
        public Builder feature(SceneFeature feature) {
            this.feature = feature;
            return this;
        }

        public DreamScene build() {
            return new DreamScene(this);
        }
    }
}
