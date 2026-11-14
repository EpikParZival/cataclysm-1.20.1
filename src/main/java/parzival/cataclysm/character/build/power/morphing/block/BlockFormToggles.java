package parzival.cataclysm.character.build.power.morphing.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CocoaBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NetherWartBlock;
import net.minecraft.block.PitcherCropBlock;
import net.minecraft.block.RedstoneTorchBlock;
import net.minecraft.block.SeaPickleBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StemBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.block.enums.WallMountLocation;
import net.minecraft.block.enums.WireConnection;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphTargets;

/**
 * What sneak does to a block form that has been set down, and what is left for the picker.
 *
 * <h2>One action per block</h2>
 * <p>Sneak does the one thing the wearer would do to the real block: open the door, light the
 * candle, grow the crop, move the torch to the wall. A first version stepped through every
 * combination of everything a block could be — a door went open, then hinged the other way, then open
 * again — which is not using a door, it is browsing it. So each block has one <b>main switch</b>, the
 * first of these it has:</p>
 * <ol>
 *   <li><b>Open</b> — doors, trapdoors, fence gates, barrels.</li>
 *   <li><b>Lit</b> — candles, campfires, furnaces, lamps. Not a redstone torch: redstone lights it.</li>
 *   <li><b>Alive</b> — a sea pickle glowing in water or dry and dead.</li>
 *   <li><b>Eye</b> — an end portal frame with its eye in or out.</li>
 *   <li><b>Slab</b> — bottom and top.</li>
 *   <li><b>Half</b> — stairs the right way up and upside down.</li>
 *   <li><b>Placement</b> — the blocks sharing this one's item (torch and wall torch, sign and wall
 *       sign, banner, head) and a hanging sign's chains. Only placements that could really stand
 *       where the wearer is are offered, each turned to face something it can hang on
 *       ({@link BlockFormShape#orient(BlockState, float, WorldView, BlockPos)}): no wall torch where
 *       there is no wall. Not a lever or button: where one is mounted follows where it is (floor,
 *       wall or ceiling), and sneak works it instead.</li>
 *   <li><b>Growth</b> — a crop's age.</li>
 *   <li><b>Layers</b> — snow, one layer more each press.</li>
 *   <li><b>Shape</b> — dust (redstone, Bewitchment's salt, placed gunpowder): dot, line, corner, T,
 *       cross.</li>
 * </ol>
 *
 * <p>Other people's hands flick a lever form and press a button form ({@link #byHand}); set down, its
 * wearer does it with sneak ({@code BlockFormActions#onSneak}), since where it is mounted is no longer
 * sneak's to choose.</p>
 *
 * <h2>The rest are set up in the picker</h2>
 * <p>Whatever a block has beyond its main switch — a door's hinge side, a trapdoor at the top of its
 * block — is how it was set up, not something done to it, so the picker offers those
 * ({@link #setupsOf}) and sneak leaves them alone.</p>
 *
 * <p>Common code and worked out on the server from the worn state, so a client pressing sneak can
 * only ever switch what it is already wearing.</p>
 */
public final class BlockFormToggles {

    private enum Switch { OPEN, LIT, ALIVE, EYE, SLAB, HALF, PLACEMENT, GROWTH, LAYERS, SHAPE }

    /** Where a set-down form is, for the switches that care: which placements could stand there. */
    public record Place(WorldView world, BlockPos pos, float yaw) {}

    private BlockFormToggles() {}

    /**
     * The state after {@code worn} under its main switch, or {@code worn} if it has none.
     *
     * @param place where the form stands, or null to switch without regard to the world
     */
    public static BlockState next(BlockState worn, @Nullable Place place) {
        Switch main = mainSwitch(worn);
        if (main == null) return worn;

        List<BlockState> cycle = main == Switch.PLACEMENT && place != null
                ? possiblePlacements(worn, place)
                : valuesOf(worn, main);
        if (cycle.size() < 2) return worn;

        int at = main == Switch.PLACEMENT ? indexOfMount(cycle, worn) : cycle.indexOf(worn);
        return cycle.get((at + 1) % cycle.size());
    }

    /**
     * {@code worn} as it can stand at {@code place}: turned to face something it can hang on, and,
     * if its placement cannot stand there at all (a wall torch set down in the open), the first one
     * that can.
     */
    public static BlockState settle(BlockState worn, Place place) {
        BlockState oriented = BlockFormShape.orient(worn, place.yaw(), place.world(), place.pos());
        if (BlockFormShape.canStand(oriented, place.world(), place.pos()) || mainSwitch(worn) != Switch.PLACEMENT) {
            return oriented;
        }
        List<BlockState> possible = possiblePlacements(worn, place);
        return possible.isEmpty() ? oriented : possible.get(0);
    }

    /**
     * {@code worn} standing on what is under a walking wearer: the first placement that could stand
     * at {@code place} — the floor one, for anything that has one — or {@code worn} if it already is
     * that, or has nothing else to be.
     */
    public static BlockState grounded(BlockState worn, Place place) {
        if (mainSwitch(worn) != Switch.PLACEMENT) return worn;
        for (BlockState possible : possiblePlacements(worn, place)) {
            // On a wall or a ceiling only by touching it: that is hangOn's and hangUnder's, not this.
            if (isWallVariant(possible) || isCeilingVariant(possible)) continue;
            return indexOfMount(List.of(possible), worn) == 0 ? worn : possible;
        }
        return worn;
    }

    /**
     * {@code worn}'s placement that hangs on {@code wall}, facing out from it, if one could stand at
     * {@code place}: a button pressed against a wall becomes that wall's button. Null if the block
     * has none, or none could hang there.
     */
    @Nullable
    public static BlockState hangOn(BlockState worn, net.minecraft.util.math.Direction wall, Place place) {
        if (mainSwitch(worn) != Switch.PLACEMENT || !wall.getAxis().isHorizontal()) return null;
        for (BlockState candidate : placementValues(worn)) {
            if (!isWallVariant(candidate)) continue;
            Property<net.minecraft.util.math.Direction> facing = facingOf(candidate);
            if (facing == null || !facing.getValues().contains(wall.getOpposite())) continue;
            BlockState hung = candidate.with(facing, wall.getOpposite());
            if (MorphTargets.isAllowed(hung) && BlockFormShape.canStand(hung, place.world(), place.pos())) return hung;
        }
        return null;
    }

    /**
     * {@code worn}'s placement that hangs from a ceiling, if one could hang at {@code place}: a lever
     * or button crawling along under a ceiling becomes that ceiling's lever or button. Null if the
     * block has none, or none could hang there.
     */
    @Nullable
    public static BlockState hangUnder(BlockState worn, Place place) {
        if (mainSwitch(worn) != Switch.PLACEMENT) return null;
        for (BlockState candidate : placementValues(worn)) {
            if (!isCeilingVariant(candidate)) continue;
            BlockState hung = BlockFormShape.orient(candidate, place.yaw());
            if (MorphTargets.isAllowed(hung) && BlockFormShape.canStand(hung, place.world(), place.pos())) return hung;
        }
        return null;
    }

    /** Whether this is a lever or button mounted on a ceiling. */
    public static boolean isCeilingVariant(BlockState state) {
        Property<WallMountLocation> face = propertyOfType(state, WallMountLocation.class);
        return face != null && state.get(face) == WallMountLocation.CEILING;
    }

    /**
     * Whether this is a block's wall placement: a lever or button mounted on a wall, or a block placed
     * on a wall by another block's item — a wall torch, wall sign, wall banner, wall head.
     */
    public static boolean isWallVariant(BlockState state) {
        Property<WallMountLocation> face = propertyOfType(state, WallMountLocation.class);
        if (face != null) return state.get(face) == WallMountLocation.WALL;
        Item item = state.getBlock().asItem();
        return item instanceof BlockItem owner && owner.getBlock() != state.getBlock() && facingOf(state) != null;
    }

    /** Which way this state faces round the horizon, or null if it faces nowhere there. */
    @Nullable
    public static Property<net.minecraft.util.math.Direction> facingOf(BlockState state) {
        if (state.contains(Properties.HORIZONTAL_FACING)) return Properties.HORIZONTAL_FACING;
        if (state.contains(Properties.FACING) && state.get(Properties.FACING).getAxis().isHorizontal()) {
            return Properties.FACING;
        }
        return null;
    }

    /**
     * What somebody else's hand does to this block, or null if a hand does nothing to it.
     *
     * <p>What a real block answers a click with: a wooden door or trapdoor opens, a fence gate
     * swings, a lever flicks, a button goes in, a note block goes up a note. An iron door does not,
     * and nor does anything a hand cannot throw — nobody lights a candle by touching it.</p>
     */
    @Nullable
    public static BlockState byHand(BlockState worn) {
        Block block = worn.getBlock();
        if (worn.contains(Properties.OPEN)) {
            boolean handy = (block instanceof DoorBlock && DoorBlock.canOpenByHand(worn))
                    || (block instanceof TrapdoorBlock trapdoor
                            && trapdoor.blockSetType.canOpenByHand())
                    || block instanceof FenceGateBlock;
            return handy ? worn.cycle(Properties.OPEN) : null;
        }
        if (block instanceof LeverBlock && worn.contains(Properties.POWERED)) {
            return worn.cycle(Properties.POWERED);
        }
        if (block instanceof ButtonBlock && worn.contains(Properties.POWERED) && !worn.get(Properties.POWERED)) {
            return worn.with(Properties.POWERED, true);
        }
        if (block instanceof net.minecraft.block.NoteBlock && worn.contains(net.minecraft.block.NoteBlock.NOTE)) {
            return worn.cycle(net.minecraft.block.NoteBlock.NOTE);
        }
        return null;
    }

    /** Whether a button form is in, so something knows to let it back out. */
    public static boolean isPressedButton(BlockState state) {
        return state.getBlock() instanceof ButtonBlock && state.contains(Properties.POWERED)
                && state.get(Properties.POWERED);
    }

    /**
     * The ways this block can be set up besides its main switch, itself first: every combination
     * of its other switches, and a door's hinge side. For the picker.
     */
    public static List<BlockState> setupsOf(BlockState state) {
        Switch main = mainSwitch(state);

        List<BlockState> combined = List.of(state);
        for (Switch other : Switch.values()) {
            if (other == main || !has(state, other)) continue;
            combined = expand(combined, base -> valuesOf(base, other));
        }
        if (state.contains(Properties.DOOR_HINGE)) {
            combined = expand(combined, base -> every(base, Properties.DOOR_HINGE));
        }
        return combined;
    }

    /** Whether this property is the block's main switch, so the picker leaves it to sneak. */
    public static boolean isMainSwitch(BlockState state, Property<?> property) {
        Switch main = mainSwitch(state);
        return (main == Switch.GROWTH && property == ageOf(state))
                || (main == Switch.LAYERS && property == layersOf(state));
    }

    private static Switch mainSwitch(BlockState state) {
        for (Switch candidate : Switch.values()) {
            if (has(state, candidate)) return candidate;
        }
        return null;
    }

    private static boolean has(BlockState state, Switch which) {
        Block block = state.getBlock();
        return switch (which) {
            case OPEN -> state.contains(Properties.OPEN);
            // Not a redstone torch, which redstone drives; and nothing lights under water.
            case LIT -> state.contains(Properties.LIT) && !(block instanceof RedstoneTorchBlock)
                    && !(state.contains(Properties.WATERLOGGED) && state.get(Properties.WATERLOGGED)
                            && (block instanceof net.minecraft.block.CampfireBlock
                                    || block instanceof net.minecraft.block.AbstractCandleBlock));
            case ALIVE -> block instanceof SeaPickleBlock && state.contains(Properties.WATERLOGGED);
            case EYE -> block instanceof EndPortalFrameBlock && state.contains(EndPortalFrameBlock.EYE);
            case SLAB -> block instanceof SlabBlock;
            case HALF -> propertyOfType(state, BlockHalf.class) != null;
            case PLACEMENT -> placementsOf(block).size() > 1
                    || propertyOfType(state, WallMountLocation.class) != null
                    || state.contains(Properties.ATTACHED);
            case GROWTH -> ageOf(state) != null;
            case LAYERS -> layersOf(state) != null;
            case SHAPE -> !dustShapesOf(state).isEmpty();
        };
    }

    /** Every value of {@code which} for {@code base}, everything else kept, in a fixed order. */
    private static List<BlockState> valuesOf(BlockState base, Switch which) {
        List<BlockState> values = switch (which) {
            case OPEN -> every(base, Properties.OPEN);
            case LIT -> every(base, Properties.LIT);
            case ALIVE -> every(base, Properties.WATERLOGGED);
            case EYE -> every(base, EndPortalFrameBlock.EYE);
            case SLAB -> List.of(base.with(SlabBlock.TYPE, SlabType.BOTTOM), base.with(SlabBlock.TYPE, SlabType.TOP));
            case HALF -> every(base, propertyOfType(base, BlockHalf.class));
            case PLACEMENT -> placementValues(base);
            case GROWTH -> every(base, ageOf(base));
            case LAYERS -> every(base, layersOf(base));
            case SHAPE -> dustShapesOf(base);
        };

        Set<BlockState> allowed = new LinkedHashSet<>();
        for (BlockState value : values) {
            if (MorphTargets.isAllowed(value)) allowed.add(value);
        }
        return List.copyOf(allowed);
    }

    /** Each block sharing the item, mounted each way it can be, with or without its chains. */
    private static List<BlockState> placementValues(BlockState base) {
        List<BlockState> values = new ArrayList<>();
        for (Block placement : placementsOf(base.getBlock())) {
            List<BlockState> mounted = List.of(carriedOver(base, placement.getDefaultState()));
            Property<WallMountLocation> face = propertyOfType(mounted.get(0), WallMountLocation.class);
            if (face != null) mounted = expand(mounted, state -> every(state, face));
            if (mounted.get(0).contains(Properties.ATTACHED)) {
                mounted = expand(mounted, state -> every(state, Properties.ATTACHED));
            }
            values.addAll(mounted);
        }
        return values;
    }

    /** The placements that could really stand at {@code place}, each turned to hang on something. */
    private static List<BlockState> possiblePlacements(BlockState worn, Place place) {
        List<BlockState> possible = new ArrayList<>();
        for (BlockState candidate : placementValues(worn)) {
            BlockState oriented = BlockFormShape.orient(candidate, place.yaw(), place.world(), place.pos());
            if (!MorphTargets.isAllowed(oriented)) continue;
            if (!BlockFormShape.canStand(oriented, place.world(), place.pos())) continue;
            if (indexOfMount(possible, oriented) < 0) possible.add(oriented);
        }
        return possible;
    }

    /**
     * Where {@code worn}'s mounting falls in {@code cycle}: the same block, mounted the same way,
     * whichever way it happens to face — the facing is the world's to choose, not the cycle's.
     */
    private static int indexOfMount(List<BlockState> cycle, BlockState worn) {
        Property<WallMountLocation> face = propertyOfType(worn, WallMountLocation.class);
        for (int i = 0; i < cycle.size(); i++) {
            BlockState candidate = cycle.get(i);
            if (candidate.getBlock() != worn.getBlock()) continue;
            if (face != null && candidate.get(face) != worn.get(face)) continue;
            if (worn.contains(Properties.ATTACHED)
                    && candidate.get(Properties.ATTACHED) != worn.get(Properties.ATTACHED)) continue;
            return i;
        }
        return -1;
    }

    /**
     * A crop's age, for the blocks where growing is what they visibly do. Named rather than any
     * {@code age}: a cactus, sugar cane or kelp has one too, as a hidden growth counter, and sneak
     * would step through sixteen presses of nothing changing.
     */
    private static IntProperty ageOf(BlockState state) {
        Block block = state.getBlock();
        boolean crop = block instanceof CropBlock || block instanceof StemBlock
                || block instanceof NetherWartBlock || block instanceof SweetBerryBushBlock
                || block instanceof CocoaBlock || block instanceof PitcherCropBlock;
        if (!crop) return null;
        return intNamed(state, "age");
    }

    /** Snow's layers, or any modded pile that counts them the same way. */
    private static IntProperty layersOf(BlockState state) {
        return intNamed(state, "layers");
    }

    private static IntProperty intNamed(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntProperty number && property.getName().equals(name)) return number;
        }
        return null;
    }

    /**
     * Dot, line, corner, T and cross, for anything that lies on the ground and joins up like redstone:
     * four wire-connection sides named for the compass. Empty for anything else.
     *
     * <p>Set down next to dust or redstone, the drawing joins up to what is there instead, the way
     * placed dust does; the shape chosen here is what stands when there is nothing to join.</p>
     */
    public static List<BlockState> dustShapesOf(BlockState state) {
        Property<WireConnection> north = side(state, "north");
        Property<WireConnection> east = side(state, "east");
        Property<WireConnection> south = side(state, "south");
        Property<WireConnection> west = side(state, "west");
        if (north == null || east == null || south == null || west == null) return List.of();

        boolean[][] shapes = {
                {false, false, false, false},   // dot
                {true, false, true, false},     // line
                {true, true, false, false},     // corner
                {true, true, true, false},      // T
                {true, true, true, true},       // cross
        };
        List<BlockState> result = new ArrayList<>();
        for (boolean[] shape : shapes) {
            result.add(state
                    .with(north, shape[0] ? WireConnection.SIDE : WireConnection.NONE)
                    .with(east, shape[1] ? WireConnection.SIDE : WireConnection.NONE)
                    .with(south, shape[2] ? WireConnection.SIDE : WireConnection.NONE)
                    .with(west, shape[3] ? WireConnection.SIDE : WireConnection.NONE));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Property<WireConnection> side(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name) && property.getType() == WireConnection.class) {
                return (Property<WireConnection>) property;
            }
        }
        return null;
    }

    /** The block, and every other block its item places, the item's own block first. */
    private static List<Block> placementsOf(Block block) {
        Item item = block.asItem();
        if (item == Items.AIR) return List.of(block);

        List<Block> placements = new ArrayList<>();
        for (Map.Entry<Block, Item> entry : Item.BLOCK_ITEMS.entrySet()) {
            if (entry.getValue() == item) placements.add(entry.getKey());
        }
        if (placements.isEmpty()) return List.of(block);

        Block owner = item instanceof BlockItem blockItem ? blockItem.getBlock() : block;
        placements.sort(Comparator.<Block>comparingInt(candidate -> candidate == owner ? -1 : 0)
                .thenComparingInt(Registries.BLOCK::getRawId));
        return placements;
    }

    /** {@code target} with every property it shares with {@code base} copied across, bar where it is mounted. */
    private static BlockState carriedOver(BlockState base, BlockState target) {
        BlockState result = target;
        for (Property<?> property : target.getProperties()) {
            if (property.getType() == WallMountLocation.class || property == Properties.ATTACHED) continue;
            if (base.contains(property)) result = with(result, property, base.get(property));
        }
        return result;
    }

    private static <T extends Comparable<T>> List<BlockState> every(BlockState base, Property<T> property) {
        List<BlockState> values = new ArrayList<>();
        for (T value : property.getValues()) values.add(base.with(property, value));
        return values;
    }

    private static List<BlockState> expand(List<BlockState> states, Function<BlockState, List<BlockState>> each) {
        List<BlockState> out = new ArrayList<>();
        for (BlockState state : states) {
            for (BlockState value : each.apply(state)) {
                if (!out.contains(value)) out.add(value);
            }
        }
        // The state itself stays first, so the picker's default is the one it was built from.
        if (!states.isEmpty() && out.remove(states.get(0))) out.add(0, states.get(0));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> Property<T> propertyOfType(BlockState state, Class<T> type) {
        for (Property<?> property : state.getProperties()) {
            if (property.getType() == type) return (Property<T>) property;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, Object value) {
        return state.with(property, (T) value);
    }
}
