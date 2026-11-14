package parzival.cataclysm.character.build.power.morphing.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationPropertyHelper;
import net.minecraft.util.math.Vec3i;
import org.jetbrains.annotations.Nullable;
import team.lodestar.lodestone.systems.multiblock.IMultiBlockCore;
import team.lodestar.lodestone.systems.multiblock.MultiBlockStructure;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.CactusBlock;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CobwebBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.WitherRoseBlock;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;

/**
 * What a worn block is made of and how much room it takes: its parts, its box, its eyes, and which
 * way it faces.
 *
 * <h2>A form is every block the thing is made of</h2>
 * <p>One block state is often only part of what you see in the world, and drawing just that part
 * gave half a door. So a form is a list of parts, each a state at an offset from the wearer's own
 * block:</p>
 * <ul>
 *   <li><b>Doors and tall plants</b> — anything with a {@link DoubleBlockHalf} property. The lower
 *       half is the form; the upper half is one block above it. Found by the property's type, not by
 *       vanilla's instance, so a modded block with its own half property (Malum's tall calcified
 *       blight) comes along.</li>
 *   <li><b>Beds</b> — beds, coffins, sleeping bags: the other half one block along the facing. Again
 *       found by type: the sleeping bag declares its own part property rather than vanilla's.</li>
 *   <li><b>Lodestone multiblocks</b> — Malum's crucible, catalyzer, pylon and obelisks. The core
 *       block's entity knows its own structure, and every piece of it is at its offset.</li>
 *   <li><b>Camping's tent</b> — four pieces, each two tall; see {@link #tentPieces}.</li>
 * </ul>
 * <p>The upper-half rule is applied to every piece, not just the first, so a multi-piece thing made
 * of two-tall pieces comes out whole.</p>
 *
 * <h2>The body is the whole thing</h2>
 * <p>The box, the eyes and the camera follow the parts. A one-block box under a two-block door let
 * the wearer walk under a one-high ledge with the door's top in the ceiling; a one-block box under a
 * bed let its other half slide through walls. So a form's box is the cells its parts fill
 * ({@link #boxFor}), turned the way the form is turned — which is why a form wider than one block
 * turns in quarter steps rather than smoothly: a box cannot be turned by thirty degrees, and a bed
 * that did would poke through whatever its box said was not there.</p>
 *
 * <h2>Facing</h2>
 * <p>A form's front is the wearer's front ({@link #orient}): a furnace's face, a chest's latch, a
 * sign's writing point where the wearer looks, and a wall torch hangs on the wall behind them. Set
 * down on the grid, a block is turned by its own state, the way a placed one is, and the server
 * writes that into the worn state when the form is set down, so every client and the server agree
 * which way a bed lies, and so its box does too. Walking, the form is drawn from its unturned state
 * ({@link #unoriented}) and turned with the wearer's head instead.</p>
 *
 * <p>Common, because the server sizes the box. Cached per state, since none of it changes.</p>
 */
public final class BlockFormShape {

    /** One block of a form: a state, and where it sits relative to the form's own block. */
    public record Part(BlockState state, int dx, int dy, int dz) {}

    /** A player's eyes sit at 1.62 of 1.8; a tall form keeps the same proportion. */
    private static final float EYE_FRACTION = 0.81F;

    /** How far a form may reach from the wearer's block, so a modded structure cannot make a box of a room. */
    private static final int REACH = 2;

    private static final Map<BlockState, List<Part>> PARTS = new ConcurrentHashMap<>();
    private static final Map<BlockState, Box> FOOTPRINTS = new ConcurrentHashMap<>();

    private BlockFormShape() {}

    // -------------------------------------------------------------------------
    // Size
    // -------------------------------------------------------------------------

    /** Blocks tall. */
    public static int heightOf(BlockState state) {
        return Math.max(1, MathHelper.ceil(footprintOf(state).maxY));
    }

    /**
     * Where the eyes go: the middle of a one-block form — looking out of its top edge reads as
     * floating — and, for anything taller, a player's eye height in proportion, so a door sees from
     * about where a person would.
     */
    public static float eyeHeightOf(BlockState state) {
        int height = heightOf(state);
        return height <= 1 ? 0.5F : height * EYE_FRACTION;
    }

    /**
     * The cells the form's parts fill, around the wearer: across the ground from the middle of the
     * wearer's own block, up from their feet. A single block's is the one-block box every block form
     * used to have.
     */
    public static Box footprintOf(BlockState state) {
        Box cached = FOOTPRINTS.get(state);
        if (cached != null) return cached;
        // Not computeIfAbsent: measuring reads the parts, which fill a map of their own.
        Box measured = measure(state);
        FOOTPRINTS.put(state, measured);
        return measured;
    }

    /** Whether the form covers more than one block of ground, and so turns in quarter steps. */
    public static boolean isWide(BlockState state) {
        Box footprint = footprintOf(state);
        return footprint.getXLength() > 1.0D + 1.0E-6D || footprint.getZLength() > 1.0D + 1.0E-6D;
    }

    private static Box measure(BlockState state) {
        double minX = -0.5D, minY = 0.0D, minZ = -0.5D, maxX = 0.5D, maxY = 1.0D, maxZ = 0.5D;
        for (Part part : partsOf(state)) {
            int dx = MathHelper.clamp(part.dx(), -REACH, REACH);
            int dy = MathHelper.clamp(part.dy(), 0, REACH);
            int dz = MathHelper.clamp(part.dz(), -REACH, REACH);
            minX = Math.min(minX, dx - 0.5D);
            maxX = Math.max(maxX, dx + 0.5D);
            minY = Math.min(minY, dy);
            maxY = Math.max(maxY, dy + 1.0D);
            minZ = Math.min(minZ, dz - 0.5D);
            maxZ = Math.max(maxZ, dz + 0.5D);
        }
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * How a form stands: the state it is drawn from and its quarter turn, which the box, the aim and
     * the drawing all take from here so they cannot disagree.
     *
     * <ul>
     *   <li><b>Set down</b> — the worn state, already turned by its facing ({@link #orient}), square.</li>
     *   <li><b>Hung on a wall</b> while walking (a wall button, a wall torch) — the worn state too,
     *       facing away from the wall it is on, and not turned: it stays on that wall whichever way
     *       the wearer looks.</li>
     *   <li><b>Anything else walking</b> — the unturned state, its box turned by the quarter nearest
     *       the wearer's view. The view, because it is exactly what the client sends, so every side
     *       lands on the same box. A box cannot stand crooked, so a one-block form drawn turning
     *       smoothly with the head stands a little crooked in its box between quarters
     *       ({@code BlockFormRenderer}); a wider one is drawn in quarters, like its box.</li>
     * </ul>
     */
    public record Stance(BlockState shown, int quarter) {}

    public static Stance stanceOf(PlayerEntity player, BlockState worn) {
        if (BlockMorphHandler.isSnapped(player) || BlockFormToggles.isWallVariant(worn)) return new Stance(worn, 0);
        return new Stance(unoriented(worn), quarterOf(freeTurn(worn, player.getYaw())));
    }

    /**
     * The form's body, across the ground: what its blocks' outlines cover, from the wearer's feet to
     * the form's height. A full block's is its whole block space; a button's is a button's worth,
     * at whichever edge of the block space the button sits, so a button form goes flat against a
     * wall and a torch fits through where a torch would. Never thinner than two pixels, so nothing
     * becomes a sliver that slips between blocks.
     */
    public static Box bodyOf(BlockState state) {
        Box cached = BODIES.get(state);
        if (cached != null) return cached;

        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Part part : partsOf(state)) {
            net.minecraft.util.shape.VoxelShape shape;
            try {
                shape = part.state().getOutlineShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                shape = net.minecraft.util.shape.VoxelShapes.fullCube();
            }
            Box piece = shape.isEmpty() ? new Box(0, 0, 0, 1, 1, 1) : shape.getBoundingBox();
            int dx = MathHelper.clamp(part.dx(), -REACH, REACH);
            int dz = MathHelper.clamp(part.dz(), -REACH, REACH);
            minX = Math.min(minX, piece.minX + dx - 0.5D);
            maxX = Math.max(maxX, piece.maxX + dx - 0.5D);
            minZ = Math.min(minZ, piece.minZ + dz - 0.5D);
            maxZ = Math.max(maxZ, piece.maxZ + dz - 0.5D);
        }
        double widen = MIN_BODY / 2.0D;
        if (maxX - minX < MIN_BODY) {
            double middle = (minX + maxX) / 2.0D;
            minX = middle - widen;
            maxX = middle + widen;
        }
        if (maxZ - minZ < MIN_BODY) {
            double middle = (minZ + maxZ) / 2.0D;
            minZ = middle - widen;
            maxZ = middle + widen;
        }
        Box body = new Box(minX, 0.0D, minZ, maxX, heightOf(state), maxZ);
        BODIES.put(state, body);
        return body;
    }

    private static final Map<BlockState, Box> BODIES = new ConcurrentHashMap<>();
    private static final double MIN_BODY = 0.125D;

    /**
     * How wide the form is to the game's own checks that measure out from the wearer's middle rather
     * than reading the box: the client pushing a player out of a block they are stuck in, and
     * suffocating in one. The narrower side of the body, so it stays inside the body.
     *
     * <p>Every form used to be a whole block wide to those checks. A button pressed flat against a
     * wall has its middle an eighth of a block from it, so the push-out check, feeling a third of a
     * block out from that middle, found the wall and shoved the button back off it every tick, which
     * is also what kept it from hanging there or climbing.</p>
     */
    public static float widthOf(BlockState state) {
        Box body = bodyOf(state);
        return (float) Math.min(1.0D, Math.min(body.getXLength(), body.getZLength()));
    }

    /** The wearer's box: the form's body, stood as {@link #stanceOf} stands it, at the wearer's feet. */
    public static Box boxFor(PlayerEntity player, BlockState worn) {
        Stance stance = stanceOf(player, worn);
        return turned(bodyOf(stance.shown()), stance.quarter()).offset(player.getX(), player.getY(), player.getZ());
    }

    /**
     * What there is of the form to aim at: the bounds of its parts' outline shapes, placed and turned
     * as the form is drawn. A button is a button's worth of box, not the whole block it is in, so the
     * crosshair goes past it to the wall behind, the way it does past a placed button.
     */
    public static Box outlineBoxFor(PlayerEntity player, BlockState worn) {
        Stance stance = stanceOf(player, worn);
        BlockState shown = stance.shown();
        int quarter = stance.quarter();

        Box union = null;
        for (Part part : partsOf(shown)) {
            net.minecraft.util.shape.VoxelShape shape;
            try {
                shape = part.state().getOutlineShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                shape = net.minecraft.util.shape.VoxelShapes.fullCube();
            }
            if (shape.isEmpty()) continue;
            Box piece = shape.getBoundingBox().offset(part.dx() - 0.5D, part.dy(), part.dz() - 0.5D);
            union = union == null ? piece : union.union(piece);
        }
        if (union == null) return player.getBoundingBox();
        return turned(union, quarter).offset(player.getX(), player.getY(), player.getZ());
    }

    /** The box a state would have set down at {@code x, y, z}, already turned. */
    public static Box boxAt(BlockState oriented, double x, double y, double z) {
        return footprintOf(oriented).offset(x, y, z);
    }

    /**
     * A box turned about the wearer by {@code quarter} quarter turns, the same way the renderer turns
     * the form ({@code RotationAxis.POSITIVE_Y}, which is {@code Vec3d#rotateY}).
     */
    public static Box turned(Box box, int quarter) {
        return switch (Math.floorMod(quarter, 4)) {
            case 1 -> new Box(box.minZ, box.minY, -box.maxX, box.maxZ, box.maxY, -box.minX);
            case 2 -> new Box(-box.maxX, box.minY, -box.maxZ, -box.minX, box.maxY, -box.minZ);
            case 3 -> new Box(-box.maxZ, box.minY, box.minX, -box.minZ, box.maxY, box.maxX);
            default -> box;
        };
    }

    // -------------------------------------------------------------------------
    // Facing
    // -------------------------------------------------------------------------

    /**
     * {@code state} turned so its front is the wearer's front: a furnace's face, a chest's latch, a
     * pumpkin's carving, a sign's writing all point the way the wearer looks along {@code yaw}.
     * Stairs climb that way, a bed's head lies that way, a door and a gate face it. Anything with
     * nothing to face comes back as it was.
     *
     * <p>Not the placer's rule. A placed furnace faces the person who put it down, but a worn one
     * has no such person: the wearer <em>is</em> the furnace, and what they look out of is its
     * front. The first version used the placer's rule, and every form stood facing backwards.</p>
     */
    public static BlockState orient(BlockState state, float yaw) {
        Direction look = Direction.fromRotation(yaw);
        if (state.contains(Properties.HORIZONTAL_FACING)) {
            return state.with(Properties.HORIZONTAL_FACING, look);
        }
        if (state.contains(Properties.FACING) && state.get(Properties.FACING).getAxis().isHorizontal()) {
            return state.with(Properties.FACING, look);
        }
        if (state.contains(Properties.ROTATION)) {
            // Rotation 0 faces south, which is yaw 0; the writing faces the way the wearer looks.
            return state.with(Properties.ROTATION, RotationPropertyHelper.fromYaw(yaw));
        }
        return state;
    }

    /**
     * {@link #orient}, and then, for a block that has to hang on something (a wall torch, a wall
     * sign, a button on a wall), the nearest facing that has something to hang on: the wall behind
     * the wearer first, since that one leaves them looking out into the room, then either side,
     * then in front. If none has, the plain answer.
     */
    public static BlockState orient(BlockState state, float yaw, net.minecraft.world.WorldView world, BlockPos pos) {
        BlockState oriented = orient(state, yaw);
        if (canStand(oriented, world, pos)) return oriented;

        Property<Direction> facing = state.contains(Properties.HORIZONTAL_FACING) ? Properties.HORIZONTAL_FACING
                : state.contains(Properties.FACING) && state.get(Properties.FACING).getAxis().isHorizontal()
                        ? Properties.FACING : null;
        if (facing == null) return oriented;

        Direction look = Direction.fromRotation(yaw);
        for (Direction candidate : new Direction[] {look.rotateYClockwise(), look.rotateYCounterclockwise(),
                look.getOpposite()}) {
            BlockState turned = oriented.with(facing, candidate);
            if (canStand(turned, world, pos)) return turned;
        }
        return oriented;
    }

    /** Whether a real one could stand here: vanilla's own placement test, safe against modded throws. */
    public static boolean canStand(BlockState state, net.minecraft.world.WorldView world, BlockPos pos) {
        try {
            return state.canPlaceAt(world, pos);
        } catch (RuntimeException failed) {
            return true;
        }
    }

    /** {@code state} facing the way the free turn is measured from: north, or rotation zero. */
    public static BlockState unoriented(BlockState state) {
        if (state.contains(Properties.HORIZONTAL_FACING)) {
            return state.with(Properties.HORIZONTAL_FACING, Direction.NORTH);
        }
        if (state.contains(Properties.FACING) && state.get(Properties.FACING).getAxis().isHorizontal()) {
            return state.with(Properties.FACING, Direction.NORTH);
        }
        if (state.contains(Properties.ROTATION)) {
            return state.with(Properties.ROTATION, 0);
        }
        return state;
    }

    /** Whether setting this block down turns it by its state rather than by turning the drawing. */
    public static boolean isOriented(BlockState state) {
        return state.contains(Properties.HORIZONTAL_FACING)
                || (state.contains(Properties.FACING) && state.get(Properties.FACING).getAxis().isHorizontal())
                || state.contains(Properties.ROTATION);
    }

    /**
     * How far the unturned form is turned while walking, in degrees, for a wearer facing {@code yaw}.
     *
     * <p>Chosen to draw exactly what {@link #orient} gives at the same yaw, so settling onto the
     * grid never jumps. The unturned state faces north, and {@code 180 - yaw} points north along the
     * view; a rotation block's unturned state faces south, which {@code -yaw} points along it.</p>
     */
    public static float freeTurn(BlockState state, float yaw) {
        return state.contains(Properties.ROTATION) ? -yaw : 180.0F - yaw;
    }

    // -------------------------------------------------------------------------
    // Collision
    // -------------------------------------------------------------------------

    /**
     * Whether a form stops nothing: dust, flowers, torches, anything whose placed block has no
     * collision. Nobody bumps into it or stands on it, as with the real one.
     */
    public static boolean isPassable(BlockState state) {
        return PASSABLE.computeIfAbsent(state, key -> {
            for (Part part : partsOf(key)) {
                try {
                    if (!part.state().getCollisionShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN).isEmpty()) {
                        return false;
                    }
                } catch (RuntimeException failed) {
                    return false;
                }
            }
            return true;
        });
    }

    private static final Map<BlockState, Boolean> PASSABLE = new ConcurrentHashMap<>();

    /**
     * What an entity moving through {@code box} bumps into: vanilla's answer ({@code gathered}), and
     * every block form in the way as the blocks it is — its blocks' collision shapes, on the grid
     * when set down and placed and turned as its box is while walking — and a form of something
     * with no collision (dust, a flower) not at all. Returned as it is when there is no block form in the way, which is almost always.
     *
     * <p>Block forms are <em>only</em> solid here, in movement, and not as entities the world
     * counts as solid. The first version made them solid entities, and the world then counted each
     * as a full block everywhere else it asks — including the server's check of whether a player's
     * move is allowed, which saw a walker on a stair form standing inside a solid cube and threw
     * them back, again and again.</p>
     */
    public static java.util.List<net.minecraft.util.shape.VoxelShape> entityCollisions(
            net.minecraft.world.World world, net.minecraft.entity.Entity self, Box box,
            java.util.List<net.minecraft.util.shape.VoxelShape> gathered) {
        Box reach = box.expand(1.0E-7D);
        java.util.List<net.minecraft.util.shape.VoxelShape> shapes = null;
        // The player list, not an entity search: this runs for every moving entity, and a handful of
        // players is far cheaper to walk than a search of the chunk.
        for (PlayerEntity player : world.getPlayers()) {
            if (player == self || player.isSpectator() || !BlockMorphHandler.isBlockMorph(player)) continue;
            if (!reachOf(player).intersects(reach) || self.isConnectedThroughVehicle(player)) continue;

            for (Box solid : solidBoxesOf(player)) {
                if (!solid.intersects(reach)) continue;
                if (shapes == null) shapes = new java.util.ArrayList<>(gathered);
                shapes.add(net.minecraft.util.shape.VoxelShapes.cuboid(solid));
            }
        }
        return shapes == null ? gathered : shapes;
    }

    /** The boxes another block form is solid as: its blocks' collision set down, its box walking. */
    private static java.util.List<Box> solidBoxesOf(PlayerEntity form) {
        BlockState worn = ((parzival.cataclysm.character.build.power.morphing.MorphHolder) form).cataclysm$getMorph().blockState();
        if (isPassable(worn)) return java.util.List.of();
        if (BlockMorphHandler.isSnapped(form)) return collisionAt(worn, form.getBlockPos()).getBoundingBoxes();

        // Walking: the same shapes, placed and turned as the box is.
        Stance stance = stanceOf(form, worn);
        java.util.List<Box> local = localCollisionOf(stance.shown());
        java.util.List<Box> placed = new java.util.ArrayList<>(local.size());
        for (Box piece : local) {
            placed.add(turned(piece, stance.quarter()).offset(form.getX(), form.getY(), form.getZ()));
        }
        return placed;
    }

    /**
     * The form's blocks' own collision shapes about the wearer, unturned: what a walking form is
     * solid as. Its box is its body's outline and at least a block tall, which is right for the form
     * moving itself, but other people walked on a campfire form a block up, stepped over a fence form
     * a fence could not be stepped over, and stood on the top half of a slab. Now they meet what the
     * placed block would put in their way: a campfire's low top, a fence's block and a half, a slab's
     * half.
     */
    private static java.util.List<Box> localCollisionOf(BlockState state) {
        java.util.List<Box> cached = LOCAL_COLLISION.get(state);
        if (cached != null) return cached;
        java.util.List<Box> boxes = new java.util.ArrayList<>();
        for (Part part : partsOf(state)) {
            net.minecraft.util.shape.VoxelShape piece;
            try {
                piece = part.state().getCollisionShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                piece = net.minecraft.util.shape.VoxelShapes.fullCube();
            }
            for (Box box : piece.getBoundingBoxes()) {
                boxes.add(box.offset(part.dx() - 0.5D, part.dy(), part.dz() - 0.5D));
            }
        }
        java.util.List<Box> made = java.util.List.copyOf(boxes);
        LOCAL_COLLISION.put(state, made);
        return made;
    }

    private static final Map<BlockState, java.util.List<Box>> LOCAL_COLLISION = new ConcurrentHashMap<>();

    /**
     * Everywhere a form's collision can reach: its box, and the half block above it a fence or wall
     * stands up into. Checked before working out the shapes themselves.
     */
    public static Box reachOf(PlayerEntity form) {
        return form.getBoundingBox().stretch(0.0D, 0.5D, 0.0D);
    }

    /** Whether any block form but {@code self} is solid anywhere in {@code box}. */
    public static boolean formsIn(net.minecraft.world.World world, net.minecraft.entity.Entity self, Box box) {
        for (PlayerEntity player : world.getPlayers()) {
            if (player == self || player.isSpectator() || !BlockMorphHandler.isBlockMorph(player)) continue;
            if (!reachOf(player).intersects(box)) continue;
            for (Box solid : solidBoxesOf(player)) {
                if (solid.intersects(box)) return true;
            }
        }
        return false;
    }

    /** How far up a form that rises under something carries it along, rather than passing through it. */
    private static final double CARRY = 0.75D;

    /** How far a form shoves something out of itself each tick. */
    private static final double SHOVE = 0.1D;

    /**
     * Moves {@code self} out of any block form it finds itself inside, as it would be out of a block.
     *
     * <p>Collision only stops things moving <em>into</em> a shape, and a block form moves too: it can
     * rise under somebody standing on it, climbing a wall, or walk into somebody standing still. In
     * both cases the shapes already overlap and collision lets the other through. So, run before
     * each move on the side that moves {@code self}: standing on a form that has risen into the
     * feet carries them up onto it; overlapping one any other way pushes them out sideways, away from
     * its middle.</p>
     */
    public static void makeRoom(net.minecraft.entity.Entity self) {
        net.minecraft.world.World world = self.getWorld();
        Box box = self.getBoundingBox();
        for (PlayerEntity player : world.getPlayers()) {
            if (player == self || player.isSpectator() || !BlockMorphHandler.isBlockMorph(player)) continue;
            if (!reachOf(player).intersects(box)) continue;

            for (Box solid : solidBoxesOf(player)) {
                if (!solid.intersects(box)) continue;
                double rise = solid.maxY - box.minY;
                if (rise > 0.0D && rise <= CARRY) {
                    Box lifted = box.offset(0.0D, rise, 0.0D);
                    if (world.isSpaceEmpty(self, lifted)) {
                        self.setPosition(self.getX(), self.getY() + rise, self.getZ());
                        net.minecraft.util.math.Vec3d velocity = self.getVelocity();
                        self.setVelocity(velocity.x, Math.max(0.0D, velocity.y), velocity.z);
                        self.setOnGround(true);
                        box = self.getBoundingBox();
                        continue;
                    }
                }
                double awayX = box.getCenter().x - solid.getCenter().x;
                double awayZ = box.getCenter().z - solid.getCenter().z;
                double length = Math.sqrt(awayX * awayX + awayZ * awayZ);
                if (length < 1.0E-4D) {
                    awayX = 1.0D;
                    awayZ = 0.0D;
                    length = 1.0D;
                }
                self.move(net.minecraft.entity.MovementType.SELF,
                        new net.minecraft.util.math.Vec3d(awayX / length * SHOVE, 0.0D, awayZ / length * SHOVE));
                box = self.getBoundingBox();
            }
        }
    }

    /**
     * A set-down form's collision, exactly as the placed blocks would have it, in the world: an open
     * door only as its edge, a slab only as its half, a fence as its post and rails.
     *
     * <p>For a form set down on the grid, where the blocks line up with the world's. A walking
     * form's are the same shapes about the wearer ({@code localCollisionOf}).</p>
     */
    public static net.minecraft.util.shape.VoxelShape collisionAt(BlockState worn, BlockPos at) {
        net.minecraft.util.shape.VoxelShape shape = net.minecraft.util.shape.VoxelShapes.empty();
        for (Part part : partsOf(worn)) {
            net.minecraft.util.shape.VoxelShape piece;
            try {
                piece = part.state().getCollisionShape(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
            } catch (RuntimeException failed) {
                piece = net.minecraft.util.shape.VoxelShapes.fullCube();
            }
            if (piece.isEmpty()) continue;
            shape = net.minecraft.util.shape.VoxelShapes.union(shape, piece.offset(
                    at.getX() + part.dx(), at.getY() + part.dy(), at.getZ() + part.dz()));
        }
        return shape;
    }

    /** The nearest quarter turn to {@code degrees}, counted 0 to 3. */
    public static int quarterOf(float degrees) {
        return Math.floorMod(Math.round(degrees / 90.0F), 4);
    }

    // -------------------------------------------------------------------------
    // Parts
    // -------------------------------------------------------------------------

    /** Every block the form is made of, the form's own first. Cached: none of it changes. */
    public static List<Part> partsOf(BlockState state) {
        List<Part> cached = PARTS.get(state);
        if (cached != null) return cached;
        List<Part> found = findParts(state);
        PARTS.put(state, found);
        return found;
    }

    private static List<Part> findParts(BlockState state) {
        // First every block the thing is laid out from, then each of those's upper half — so a tent
        // piece that is itself two tall is whole along with the rest.
        List<Part> pieces = new ArrayList<>();
        pieces.add(new Part(state, 0, 0, 0));

        Property<BedPart> bedPart = propertyOfType(state, BedPart.class);
        if (bedPart != null && state.contains(Properties.HORIZONTAL_FACING)) {
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            // The head lies one block along the facing from the foot.
            boolean foot = state.get(bedPart) == BedPart.FOOT;
            Direction toOther = foot ? facing : facing.getOpposite();
            pieces.add(new Part(state.with(bedPart, foot ? BedPart.HEAD : BedPart.FOOT),
                    toOther.getOffsetX(), 0, toOther.getOffsetZ()));
        }

        MultiBlockStructure structure = structureOf(state);
        if (structure != null) {
            for (MultiBlockStructure.StructurePiece piece : structure.structurePieces) {
                Vec3i offset = piece.offset;
                pieces.add(new Part(piece.state, offset.getX(), offset.getY(), offset.getZ()));
            }
        }

        pieces.addAll(tentPieces(state));

        List<Part> parts = new ArrayList<>();
        for (Part piece : pieces) {
            parts.add(piece);
            Property<DoubleBlockHalf> half = propertyOfType(piece.state(), DoubleBlockHalf.class);
            if (half != null && piece.state().get(half) == DoubleBlockHalf.LOWER) {
                parts.add(new Part(piece.state().with(half, DoubleBlockHalf.UPPER),
                        piece.dx(), piece.dy() + 1, piece.dz()));
            }
        }
        return List.copyOf(parts);
    }

    /** A Lodestone multiblock's layout, read from a block entity made just to ask. */
    @Nullable
    private static MultiBlockStructure structureOf(BlockState state) {
        if (!(state.getBlock() instanceof BlockEntityProvider provider)) return null;
        try {
            BlockEntity blockEntity = provider.createBlockEntity(BlockPos.ORIGIN, state);
            return blockEntity instanceof IMultiBlockCore core ? core.getStructure() : null;
        } catch (Throwable ignored) {
            // A block entity that cannot be made standing alone is simply its block.
            return null;
        }
    }

    /**
     * The three pieces Camping's tent item places next to the one it is named after.
     *
     * <p>Read out of {@code TentMainBlock.onPlaced}: the head goes behind the main piece, the right
     * piece to its counter-clockwise side, and the right head behind that, all facing the same way.
     * Each is two tall, which the caller adds. Matched by id because Camping is not something this
     * mod builds against, and the ids are all this needs.</p>
     */
    private static List<Part> tentPieces(BlockState state) {
        Identifier id = Registries.BLOCK.getId(state.getBlock());
        String path = id.getPath();
        if (!id.getNamespace().equals("camping") || !path.startsWith("tent_")
                || path.startsWith("tent_head") || path.startsWith("tent_right")
                || !state.contains(Properties.HORIZONTAL_FACING)) {
            return List.of();
        }

        String colour = path.substring("tent_".length());
        Direction facing = state.get(Properties.HORIZONTAL_FACING);
        Direction back = facing.getOpposite();
        // Counter-clockwise: the placement code calls method_10160, which is getCounterClockWise. It
        // was read as clockwise once, and the tent came out with its halves swapped.
        Direction side = facing.rotateYCounterclockwise();

        List<Part> pieces = new ArrayList<>();
        addTentPiece(pieces, "tent_head_" + colour, facing, back.getOffsetX(), back.getOffsetZ());
        addTentPiece(pieces, "tent_right_" + colour, facing, side.getOffsetX(), side.getOffsetZ());
        addTentPiece(pieces, "tent_head_right_" + colour, facing,
                side.getOffsetX() + back.getOffsetX(), side.getOffsetZ() + back.getOffsetZ());
        return pieces;
    }

    private static void addTentPiece(List<Part> pieces, String path, Direction facing, int dx, int dz) {
        Identifier id = new Identifier("camping", path);
        if (!Registries.BLOCK.containsId(id)) return;

        BlockState piece = Registries.BLOCK.get(id).getDefaultState();
        if (piece.contains(Properties.HORIZONTAL_FACING)) {
            piece = piece.with(Properties.HORIZONTAL_FACING, facing);
        }
        pieces.add(new Part(piece, dx, 0, dz));
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <T extends Comparable<T>> Property<T> propertyOfType(BlockState state, Class<T> type) {
        for (Property<?> property : state.getProperties()) {
            if (property.getType() == type) return (Property<T>) property;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly BlockFormShape
    // ------------------------------------------------------------------------------------------------

    /*
     * What a block form does to whatever is inside it, as the placed block does to whatever is inside
     * its block: a cobweb holds you, a berry bush slows and scratches, a lit campfire and a cactus hurt,
     * a wither rose withers, fire sets you alight.
     *
     * <p>The world does this from {@code Entity#checkBlockCollision}, asking each block an entity's box
     * is in, and a form is not a block, so it is asked here as well: each of the form's blocks, as it
     * stands — on the grid when set down, about the wearer while walking — whose block space the
     * entity's box is in. Standing on a campfire form counts, as on a real one, because its top is low
     * enough that your feet are inside its block.</p>
     *
     * <p>Only these, vanilla's own touch effects, which act on the entity and nothing else. Others
     * reach into the world at the block's position — a pressure plate schedules a tick there, powder
     * snow breaks itself, a portal teleports — and there is no block there to do it to.</p>
     */
    /** Called for every entity as the world checks the blocks it is in. Both sides, as vanilla's. */
    public static void touch(Entity self) {
        World world = self.getWorld();
        Box box = self.getBoundingBox();
        for (PlayerEntity player : world.getPlayers()) {
            if (player == self || player.isSpectator() || !BlockMorphHandler.isBlockMorph(player)) continue;
            if (!BlockFormShape.reachOf(player).expand(0.5D).intersects(box)) continue;

            BlockState worn = ((MorphHolder) player).cataclysm$getMorph().blockState();
            BlockFormShape.Stance stance = BlockFormShape.stanceOf(player, worn);
            for (BlockFormShape.Part part : BlockFormShape.partsOf(stance.shown())) {
                if (!touches(part.state())) continue;
                Box space = BlockFormShape.turned(new Box(part.dx() - 0.5D, part.dy(), part.dz() - 0.5D,
                                part.dx() + 0.5D, part.dy() + 1.0D, part.dz() + 0.5D), stance.quarter())
                        .offset(player.getX(), player.getY(), player.getZ());
                if (!space.intersects(box)) continue;
                try {
                    part.state().onEntityCollision(world, BlockPos.ofFloored(space.getCenter()), self);
                } catch (RuntimeException failed) {
                    // A block that wanted more of the world than its own state; it does nothing as a form.
                }
            }
        }
    }

    private static boolean touches(BlockState state) {
        Block block = state.getBlock();
        return block instanceof CobwebBlock || block instanceof SweetBerryBushBlock || block instanceof CampfireBlock
                || block instanceof CactusBlock || block instanceof WitherRoseBlock || block instanceof AbstractFireBlock;
    }
}
