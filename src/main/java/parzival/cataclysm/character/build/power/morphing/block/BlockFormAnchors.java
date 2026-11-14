package parzival.cataclysm.character.build.power.morphing.block;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.RedstoneLampBlock;
import net.minecraft.block.RedstoneTorchBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.TrappedChestBlock;
import net.minecraft.block.WallRedstoneTorchBlock;
import net.minecraft.block.enums.WallShape;
import net.minecraft.block.enums.WireConnection;
import parzival.cataclysm.mixin.character.build.power.morphing.block.RedstoneWireRenderConnectionInvoker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;

/**
 * A block form standing in for a placed block where the world can feel it.
 *
 * <p>Snapped onto a block's centre, a form is <b>anchored</b> there: the one place the world treats
 * it as the block it is. Walking off un-anchors it and puts everything back. Three things follow.
 * A walking form is anchored too, at the block its middle is in, for the redstone half of this: a
 * power source powers what it walks up against, and a lamp, door, dust, TNT or dispenser reads the
 * power wherever it walks — sliding over powered dust, or touching a powered block or a lever
 * anywhere its box reaches.</p>
 *
 * <h2>Real blocks join up to it</h2>
 * <p>The form's own drawing already reaches for walls and fences around it; now they reach back.
 * Each horizontal neighbour with sides that connect (walls, fences, panes, bars) is asked, with
 * vanilla's own neighbour update, what it would do if this block were really next to it, and only its
 * sides are taken from the answer. Checked every tick, so a wall built next to an anchored form
 * joins it too, and anything that resets the wall is undone a tick later. Un-anchored, each is asked
 * again about what is really there.</p>
 *
 * <h2>It gives off redstone</h2>
 * <p>A redstone block, a flicked lever, a pressed button, a lit redstone torch, a trapped chest being
 * looked into: anchored, each powers what is around it exactly as the placed block would — the lever
 * strongly powering the block it is mounted on, the torch not powering the block it stands on. The
 * world asks a block for its power through its state ({@code BlockStateFormPowerMixin}), and at an
 * anchored form's position the form answers as well. Anything that changes that — anchoring,
 * un-anchoring, the lever flicking — tells the blocks around it, as placing the block would.</p>
 *
 * <h2>Redstone reaches it</h2>
 * <p>Read every tick while anchored:</p>
 * <ul>
 *   <li><b>Dust</b> carries the strongest power beside it, one less for each dust it comes through.</li>
 *   <li><b>Doors, trapdoors, gates</b> open when power arrives and close when it goes, and a
 *       <b>redstone lamp</b> lights. On the edge, as vanilla does it: a powered door you close by hand
 *       stays closed until the power changes again.</li>
 *   <li>A <b>redstone torch</b> goes out while the block it is mounted on is powered.</li>
 * </ul>
 * <p>The form's own power is left out while it reads its input, or dust would feed on itself through
 * the block it lies on. Real dust beside a dust form takes the form's power less one
 * ({@code RedstoneWireFormPowerMixin}), so a line runs through a dust form as through placed dust.</p>
 *
 * <p>Walking off, what only the power was doing stops ({@link #settle}): dust goes dark, and a lamp,
 * door or torch that power switched switches back.</p>
 */
public final class BlockFormAnchors {

    /**
     * Where one wearer is, and as what.
     *
     * @param setDown whether they are set down on the grid; a walking form is only anchored for
     *                redstone, giving off power and reading it, and joins nothing and frames nothing
     */
    private record Anchor(ServerWorld world, BlockPos pos, BlockState state, boolean setDown) {}

    private static final Map<UUID, Anchor> ANCHORS = new HashMap<>();

    /** Anchored forms that give off power, by world and position, for the power hook. */
    private static final Map<ServerWorld, Long2ObjectMap<Emitter>> EMITTERS = new IdentityHashMap<>();

    private record Emitter(UUID wearer, BlockState state) {}

    /** Every anchored form, by world and position, for anything that reads blocks and should see one. */
    private static final Map<ServerWorld, Long2ObjectMap<UUID>> PLACED = new IdentityHashMap<>();

    /**
     * The block form set down at {@code pos}, as it is worn right now, or null. Read by the nether
     * portal's frame check and by block patterns (the end portal's ring), so a form can complete
     * either.
     */
    @Nullable
    public static BlockState formAt(BlockView view, BlockPos pos) {
        if (PLACED.isEmpty() || !(view instanceof ServerWorld world)) return null;
        Long2ObjectMap<UUID> here = PLACED.get(world);
        UUID wearer = here == null ? null : here.get(pos.asLong());
        if (wearer == null) return null;
        MorphState worn = MorphManager.get(wearer);
        return worn.kind() == MorphState.Kind.BLOCK ? worn.blockState() : null;
    }

    /** What each receiving form last read, so doors and lamps act on a change rather than a level. */
    private static final Map<UUID, Boolean> LAST_INPUT = new HashMap<>();

    /** The form reading its own input, whose power is left out meanwhile. */
    @Nullable
    private static UUID reading;

    /** Set while a form's power is being worked out, so asking it cannot come back round to here. */
    private static boolean answering;

    private static final Set<String> SIDES = Set.of("north", "east", "south", "west", "up");

    private BlockFormAnchors() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BlockFormAnchors::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                release(handler.getPlayer().getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ANCHORS.clear();
            EMITTERS.clear();
            PLACED.clear();
            LAST_INPUT.clear();
        });
    }

    // -------------------------------------------------------------------------
    // Power, asked by the world
    // -------------------------------------------------------------------------

    /** Weak power from an anchored form at {@code pos} toward {@code direction}, or 0. */
    public static int weakPowerAt(BlockView view, BlockPos pos, Direction direction) {
        return powerAt(view, pos, direction, false);
    }

    /** Strong power, the kind that passes through a solid block. */
    public static int strongPowerAt(BlockView view, BlockPos pos, Direction direction) {
        return powerAt(view, pos, direction, true);
    }

    private static int powerAt(BlockView view, BlockPos pos, Direction direction, boolean strong) {
        if (EMITTERS.isEmpty() || answering || !(view instanceof ServerWorld world)) return 0;
        Long2ObjectMap<Emitter> here = EMITTERS.get(world);
        if (here == null) return 0;
        Emitter emitter = here.get(pos.asLong());
        if (emitter == null || emitter.wearer().equals(reading)) return 0;

        BlockState state = emitter.state();
        if (state.getBlock() instanceof TrappedChestBlock) {
            // Its power is how many are looking in, which it reads from its block entity; a form's
            // viewers are counted by BlockFormUse instead.
            int looking = Math.min(15, BlockFormUse.viewersOf(emitter.wearer()));
            return strong && direction != Direction.UP ? 0 : looking;
        }

        answering = true;
        try {
            // The block's own method rather than the state's, which is what is hooked.
            return strong
                    ? state.getBlock().getStrongRedstonePower(state, world, pos, direction)
                    : state.getBlock().getWeakRedstonePower(state, world, pos, direction);
        } catch (RuntimeException failed) {
            return 0;
        } finally {
            answering = false;
        }
    }

    /** A trapped chest form's viewers changed: its neighbours need to hear it. */
    public static void powerChanged(ServerPlayerEntity wearer) {
        Anchor anchor = ANCHORS.get(wearer.getUuid());
        if (anchor != null) tellNeighbours(anchor);
    }

    // -------------------------------------------------------------------------
    // Anchoring
    // -------------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            Anchor now = anchorOf(player);
            Anchor before = ANCHORS.get(player.getUuid());
            if (!Objects.equals(before, now)) move(player, player.getUuid(), before, now);
            if (now == null) continue;

            if (now.setDown()) joinNeighbours(now);
            if (now.setDown() || receives(now.state())) receive(player, now);
        }
    }

    /**
     * Where the wearer stands in for their block: set down, at their block; walking, at the block
     * their middle is in, but only for a form that gives off power or does something with it — a
     * redstone block, lever or button form powers whatever it walks up against, and a lamp lights
     * sliding over powered dust, not only where it was set down.
     */
    @Nullable
    private static Anchor anchorOf(ServerPlayerEntity player) {
        if (!player.isAlive() || player.isSpectator()) return null;
        MorphState worn = MorphManager.get(player.getUuid());
        if (worn.kind() != MorphState.Kind.BLOCK) return null;
        boolean setDown = BlockMorphHandler.isSnapped(player);
        if (!setDown && !givesPower(worn.blockState()) && !receives(worn.blockState())) return null;
        BlockPos at = setDown ? player.getBlockPos() : BlockPos.ofFloored(player.getBoundingBox().getCenter());
        return new Anchor(player.getServerWorld(), at, worn.blockState(), setDown);
    }

    private static void release(UUID wearer) {
        Anchor before = ANCHORS.get(wearer);
        if (before != null) move(null, wearer, before, null);
    }

    /**
     * @param player the wearer, or null when they are leaving and their form should be left as it is
     */
    private static void move(@Nullable ServerPlayerEntity player, UUID wearer, @Nullable Anchor before,
                             @Nullable Anchor now) {
        boolean moved = before != null && (now == null || before.world() != now.world()
                || !before.pos().equals(now.pos()) || before.setDown() != now.setDown());
        // A form that reads power wherever it is carries on reading it from the new spot, and acts
        // only if the power there is different; nothing is switched back just for moving.
        boolean stillReading = now != null && receives(now.state());
        Boolean lastInput = (moved || now == null) && !stillReading ? LAST_INPUT.remove(wearer) : null;

        if (now == null) {
            ANCHORS.remove(wearer);
        } else {
            ANCHORS.put(wearer, now);
        }

        if (before != null && before.setDown()) {
            Long2ObjectMap<UUID> placed = PLACED.get(before.world());
            if (placed != null && placed.remove(before.pos().asLong()) != null && placed.isEmpty()) {
                PLACED.remove(before.world());
            }
        }
        if (now != null && now.setDown()) {
            PLACED.computeIfAbsent(now.world(), world -> new Long2ObjectOpenHashMap<>()).put(now.pos().asLong(), wearer);
        }

        if (before != null) {
            boolean gave = removeEmitter(before);
            if (gave) tellNeighbours(before);
            boolean leftTheGrid = before.setDown() && (moved || !now.setDown());
            if (leftTheGrid) unjoinNeighbours(before);
            if (before.setDown() && (leftTheGrid || before.state().getBlock() != now.state().getBlock())) {
                recheckPortals(before);
            }
        }
        if (now != null && givesPower(now.state())) {
            EMITTERS.computeIfAbsent(now.world(), world -> new Long2ObjectOpenHashMap<>())
                    .put(now.pos().asLong(), new Emitter(wearer, now.state()));
            tellNeighbours(now);
        }

        if (moved && player != null && !stillReading) settle(player, lastInput);
    }

    /**
     * Walked off the spot: whatever only the power there was doing stops. Dust goes dark, and a lamp,
     * door or torch that power had switched switches back, as it would if its power were cut.
     * Nothing the wearer did themselves is undone; a door opened by hand stays open.
     */
    private static void settle(ServerPlayerEntity wearer, @Nullable Boolean lastInput) {
        MorphState worn = MorphManager.get(wearer.getUuid());
        if (worn.kind() != MorphState.Kind.BLOCK) return;

        BlockState state = worn.blockState();
        BlockState settled = state;
        if (state.getBlock() instanceof RedstoneWireBlock && state.contains(RedstoneWireBlock.POWER)) {
            settled = state.with(RedstoneWireBlock.POWER, 0);
        } else if (Boolean.TRUE.equals(lastInput)) {
            settled = reaction(state, false);
        }
        if (settled != state) BlockFormActions.change(wearer, settled, false);
    }

    /**
     * The power a real dust at {@code pos} takes from dust forms beside it: theirs, less one, as it
     * would from placed dust. Asked by {@code RedstoneWireFormPowerMixin}, because dust counts dust
     * by looking at the blocks beside it rather than by asking for power, and a form is not a block.
     */
    public static int dustPowerInto(BlockView view, BlockPos pos) {
        if (EMITTERS.isEmpty() || !(view instanceof ServerWorld world)) return 0;
        Long2ObjectMap<Emitter> here = EMITTERS.get(world);
        if (here == null) return 0;

        int power = 0;
        for (Direction direction : Direction.Type.HORIZONTAL) {
            Emitter emitter = here.get(pos.offset(direction).asLong());
            if (emitter == null || emitter.wearer().equals(reading)) continue;
            BlockState state = emitter.state();
            if (state.getBlock() instanceof RedstoneWireBlock && state.contains(RedstoneWireBlock.POWER)) {
                power = Math.max(power, state.get(RedstoneWireBlock.POWER) - 1);
            }
        }
        return power;
    }

    private static boolean givesPower(BlockState state) {
        return state.emitsRedstonePower() || state.getBlock() instanceof TrappedChestBlock;
    }

    /**
     * Whether power reaching this block does something to it: dust carrying it, a lamp lighting, a
     * door, trapdoor or gate opening, a note block or bell sounding, a torch going out, TNT lighting,
     * a dispenser firing.
     */
    private static boolean receives(BlockState state) {
        Block block = state.getBlock();
        return block instanceof RedstoneTorchBlock
                || (block instanceof RedstoneLampBlock && state.contains(Properties.LIT))
                || (block instanceof RedstoneWireBlock && state.contains(RedstoneWireBlock.POWER))
                || (state.contains(Properties.POWERED) && !state.emitsRedstonePower())
                || BlockFormRedstone.actsOnPower(state);
    }

    private static boolean removeEmitter(Anchor anchor) {
        Long2ObjectMap<Emitter> here = EMITTERS.get(anchor.world());
        if (here == null || here.remove(anchor.pos().asLong()) == null) return false;
        if (here.isEmpty()) EMITTERS.remove(anchor.world());
        return true;
    }

    /** What placing or removing a power source does: every block it could reach is told. */
    private static void tellNeighbours(Anchor anchor) {
        Block block = anchor.state().getBlock();
        anchor.world().updateNeighborsAlways(anchor.pos(), block);
        for (Direction direction : Direction.values()) {
            anchor.world().updateNeighborsAlways(anchor.pos().offset(direction), block);
        }
    }

    // -------------------------------------------------------------------------
    // Neighbours joining up
    // -------------------------------------------------------------------------

    private static void joinNeighbours(Anchor anchor) {
        for (Direction direction : Direction.Type.HORIZONTAL) {
            reconnect(anchor.world(), anchor.pos(), direction, anchor.state());
        }
    }

    private static void unjoinNeighbours(Anchor anchor) {
        for (Direction direction : Direction.Type.HORIZONTAL) {
            if (!anchor.world().isChunkLoaded(anchor.pos().offset(direction))) continue;
            reconnect(anchor.world(), anchor.pos(), direction, anchor.world().getBlockState(anchor.pos()));
        }
    }

    /** The neighbour on {@code direction}'s side, joined up as if {@code there} stood at {@code pos}. */
    private static void reconnect(ServerWorld world, BlockPos pos, Direction direction, BlockState there) {
        BlockPos neighbourPos = pos.offset(direction);
        BlockState neighbour = world.getBlockState(neighbourPos);
        if (neighbour.getBlock() instanceof RedstoneWireBlock) {
            rewire(world, neighbourPos, neighbour, direction.getOpposite(), there);
            return;
        }
        if (!connectsOn(neighbour, direction.getOpposite())) return;

        BlockState updated;
        try {
            updated = neighbour.getStateForNeighborUpdate(direction.getOpposite(), there, world, neighbourPos, pos);
        } catch (RuntimeException failed) {
            return;
        }
        if (!updated.isOf(neighbour.getBlock())) return;

        BlockState joined = neighbour;
        for (Property<?> property : neighbour.getProperties()) {
            if (isSide(property)) joined = copy(joined, updated, property);
        }
        if (joined != neighbour) {
            // Told to clients, but no further: the wall's own neighbours have nothing to react to.
            world.setBlockState(neighbourPos, joined, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }
    }

    /**
     * Real dust beside a form reaches toward it the way it reaches toward placed dust, a lever, a
     * button, a torch — whatever vanilla's dust connects to. Dust decides its shape by reading the
     * world, where a form is not, so the side is set for it; and when the form goes, the dust is
     * asked to work its shape out again from what is really there.
     */
    private static void rewire(ServerWorld world, BlockPos dustPos, BlockState dust, Direction towardForm,
                               BlockState there) {
        net.minecraft.state.property.EnumProperty<WireConnection> side =
                RedstoneWireBlock.DIRECTION_TO_WIRE_CONNECTION_PROPERTY.get(towardForm);
        if (side == null) return;

        BlockState rewired;
        if (there.isAir() || !net.minecraft.block.RedstoneWireBlock.connectsTo(there, towardForm)) {
            // Nothing to reach for: vanilla's own shape for what is really around it.
            BlockState vanilla;
            try {
                vanilla = Block.postProcessState(dust, world, dustPos);
            } catch (RuntimeException failed) {
                return;
            }
            if (!vanilla.isOf(dust.getBlock())) return;
            rewired = dust;
            for (Direction each : Direction.Type.HORIZONTAL) {
                var property = RedstoneWireBlock.DIRECTION_TO_WIRE_CONNECTION_PROPERTY.get(each);
                rewired = rewired.with(property, vanilla.get(property));
            }
        } else {
            rewired = shapedToward(world, dustPos, dust, towardForm);
            if (rewired == null) return;
        }
        if (rewired != dust) world.setBlockState(dustPos, rewired, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }

    /**
     * The shape vanilla gives dust with a real block where the form is: its real connections, read
     * as vanilla reads them, plus the form's side, then vanilla's rule that dust reaching one way
     * runs straight through. Dust at the end of a line by a lever form turns the corner into the
     * lever rather than keeping its old straight end as well.
     */
    @Nullable
    private static BlockState shapedToward(ServerWorld world, BlockPos dustPos, BlockState dust, Direction towardForm) {
        if (!(dust.getBlock() instanceof RedstoneWireRenderConnectionInvoker wire)) return null;

        Map<Direction, WireConnection> sides = new java.util.EnumMap<>(Direction.class);
        for (Direction each : Direction.Type.HORIZONTAL) {
            WireConnection connection;
            try {
                connection = each == towardForm ? WireConnection.SIDE : wire.cataclysm$connectionTo(world, dustPos, each);
            } catch (RuntimeException failed) {
                return null;
            }
            sides.put(each, connection);
        }

        boolean north = sides.get(Direction.NORTH).isConnected();
        boolean south = sides.get(Direction.SOUTH).isConnected();
        boolean east = sides.get(Direction.EAST).isConnected();
        boolean west = sides.get(Direction.WEST).isConnected();
        boolean noNorthSouth = !north && !south;
        boolean noEastWest = !east && !west;
        if (!west && noNorthSouth) sides.put(Direction.WEST, WireConnection.SIDE);
        if (!east && noNorthSouth) sides.put(Direction.EAST, WireConnection.SIDE);
        if (!north && noEastWest) sides.put(Direction.NORTH, WireConnection.SIDE);
        if (!south && noEastWest) sides.put(Direction.SOUTH, WireConnection.SIDE);

        BlockState shaped = dust;
        for (Direction each : Direction.Type.HORIZONTAL) {
            shaped = shaped.with(RedstoneWireBlock.DIRECTION_TO_WIRE_CONNECTION_PROPERTY.get(each), sides.get(each));
        }
        return shaped;
    }

    /** A nether portal beside where a form stood checks its frame again, as it would for a broken block. */
    private static void recheckPortals(Anchor anchor) {
        ServerWorld world = anchor.world();
        BlockState there = world.getBlockState(anchor.pos());
        for (Direction direction : Direction.values()) {
            BlockPos neighbourPos = anchor.pos().offset(direction);
            if (!world.isChunkLoaded(neighbourPos)) continue;
            BlockState neighbour = world.getBlockState(neighbourPos);
            if (!(neighbour.getBlock() instanceof net.minecraft.block.NetherPortalBlock)) continue;
            BlockState updated = neighbour.getStateForNeighborUpdate(direction.getOpposite(), there, world,
                    neighbourPos, anchor.pos());
            if (updated != neighbour) world.setBlockState(neighbourPos, updated, Block.NOTIFY_ALL);
        }
    }

    private static boolean connectsOn(BlockState state, Direction side) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(side.asString()) && isSide(property)) return true;
        }
        return false;
    }

    /** A fence's, pane's or wall's sides, and a wall's post. */
    private static boolean isSide(Property<?> property) {
        return SIDES.contains(property.getName())
                && (property.getType() == Boolean.class || property.getType() == WallShape.class);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState copy(BlockState into, BlockState from, Property<T> property) {
        return into.with(property, from.get(property));
    }

    // -------------------------------------------------------------------------
    // Redstone reaching the form
    // -------------------------------------------------------------------------

    private static void receive(ServerPlayerEntity wearer, Anchor anchor) {
        BlockState worn = anchor.state();
        Block block = worn.getBlock();
        ServerWorld world = anchor.world();
        BlockPos pos = anchor.pos();

        reading = wearer.getUuid();
        try {
            if (block instanceof RedstoneWireBlock && worn.contains(RedstoneWireBlock.POWER)) {
                int power = dustPowerAt(world, pos);
                // Walking, it is also as lit as any dust it is lying over.
                if (!anchor.setDown()) power = Math.max(power, dustUnder(world, wearer.getBoundingBox()));
                if (power != worn.get(RedstoneWireBlock.POWER)) {
                    BlockFormActions.change(wearer, worn.with(RedstoneWireBlock.POWER, power), false);
                }
                return;
            }

            BlockState reacted = reactionOf(wearer, worn, anchor);
            if (reacted != worn) BlockFormActions.change(wearer, reacted, false);
        } finally {
            reading = null;
        }
    }

    /**
     * What a door, lamp, torch, TNT, note block, bell or dispenser form does about its input
     * changing, or {@code worn} if nothing. The first reading after anchoring only acts on power
     * being there, as placing a block next to a powered one would; it never closes a door the wearer
     * opened. Power arriving also sets off what the block does on it ({@link BlockFormRedstone}).
     */
    private static BlockState reactionOf(ServerPlayerEntity wearer, BlockState worn, Anchor anchor) {
        if (!receives(worn)) return worn;
        ServerWorld world = anchor.world();
        BlockPos pos = anchor.pos();

        boolean input;
        if (worn.getBlock() instanceof RedstoneTorchBlock) {
            input = torchInput(worn, world, pos);
        } else if (anchor.setDown()) {
            input = receiving(worn, world, pos);
        } else {
            input = receivingAnywhere(world, wearer.getBoundingBox());
        }
        Boolean last = LAST_INPUT.put(wearer.getUuid(), input);
        if (last != null ? last == input : !input) return worn;

        if (input) BlockFormRedstone.powered(wearer, worn, pos);
        return reaction(worn, input);
    }

    /** What a door, lamp or torch does when its power arrives ({@code input}) or goes. */
    private static BlockState reaction(BlockState worn, boolean input) {
        Block block = worn.getBlock();
        if (block instanceof RedstoneTorchBlock) {
            return worn.contains(Properties.LIT) ? worn.with(Properties.LIT, !input) : worn;
        }
        if (block instanceof RedstoneLampBlock && worn.contains(Properties.LIT)) {
            return worn.with(Properties.LIT, input);
        }
        if (worn.contains(Properties.TRIGGERED)) return worn.with(Properties.TRIGGERED, input);
        if (!worn.contains(Properties.POWERED) || worn.emitsRedstonePower()) return worn;

        BlockState reacted = worn.with(Properties.POWERED, input);
        return reacted.contains(Properties.OPEN) ? reacted.with(Properties.OPEN, input) : reacted;
    }

    private static boolean receiving(BlockState worn, ServerWorld world, BlockPos pos) {
        // A door is powered through either half.
        return world.isReceivingRedstonePower(pos)
                || (worn.getBlock() instanceof DoorBlock && world.isReceivingRedstonePower(pos.up()));
    }

    /**
     * Whether power reaches anywhere a walking form is: any block its box is in, the way vanilla
     * asks whether a block is powered, or powered dust lying there — which powers nothing beside it
     * that is not a block, but a lamp sliding over it is meant to light.
     */
    private static boolean receivingAnywhere(ServerWorld world, Box box) {
        for (BlockPos cell : cellsOf(box)) {
            if (world.isReceivingRedstonePower(cell)) return true;
            BlockState there = world.getBlockState(cell);
            if (there.getBlock() instanceof RedstoneWireBlock && there.contains(RedstoneWireBlock.POWER)
                    && there.get(RedstoneWireBlock.POWER) > 0) {
                return true;
            }
        }
        return false;
    }

    /** The strongest dust lying where a walking form's box is. */
    private static int dustUnder(ServerWorld world, Box box) {
        int power = 0;
        for (BlockPos cell : cellsOf(box)) {
            BlockState there = world.getBlockState(cell);
            if (there.getBlock() instanceof RedstoneWireBlock && there.contains(RedstoneWireBlock.POWER)) {
                power = Math.max(power, there.get(RedstoneWireBlock.POWER));
            }
        }
        return power;
    }

    private static Iterable<BlockPos> cellsOf(Box box) {
        return BlockPos.iterate(BlockPos.ofFloored(box.minX + 1.0E-3D, box.minY + 1.0E-3D, box.minZ + 1.0E-3D),
                BlockPos.ofFloored(box.maxX - 1.0E-3D, box.maxY - 1.0E-3D, box.maxZ - 1.0E-3D));
    }

    /** Whether the block a redstone torch form is mounted on is powered. */
    private static boolean torchInput(BlockState worn, ServerWorld world, BlockPos pos) {
        if (worn.getBlock() instanceof WallRedstoneTorchBlock && worn.contains(Properties.HORIZONTAL_FACING)) {
            Direction back = worn.get(Properties.HORIZONTAL_FACING).getOpposite();
            return world.isEmittingRedstonePower(pos.offset(back), back);
        }
        return world.isEmittingRedstonePower(pos.down(), Direction.DOWN);
    }

    /** The strongest power beside a dust form, one less through dust. */
    private static int dustPowerAt(ServerWorld world, BlockPos pos) {
        int power = 0;
        for (Direction direction : Direction.values()) {
            BlockPos neighbourPos = pos.offset(direction);
            BlockState neighbour = world.getBlockState(neighbourPos);
            if (neighbour.getBlock() instanceof RedstoneWireBlock && neighbour.contains(RedstoneWireBlock.POWER)) {
                if (direction.getAxis().isHorizontal()) power = Math.max(power, neighbour.get(RedstoneWireBlock.POWER) - 1);
            } else {
                power = Math.max(power, world.getEmittedRedstonePower(neighbourPos, direction));
            }
        }
        return Math.max(0, Math.min(15, power));
    }
}
