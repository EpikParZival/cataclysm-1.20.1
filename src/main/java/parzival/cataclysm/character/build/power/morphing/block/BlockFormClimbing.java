package parzival.cataclysm.character.build.power.morphing.block;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * A block form clings to walls and ceilings.
 *
 * <p>Walk a block form into a wall and it goes up it; once on the wall, forward is up, back is
 * down, and left and right go along it. Nothing pulls it back down: let go of the keys and it stays
 * where it is, stuck to the wall like a block built into it, rather than sliding like a player on a
 * ladder. Steps are steady and stop dead, with no drift and no momentum, because a block does not
 * glide.</p>
 *
 * <p>Up the wall to a ceiling, and it can go on across the ceiling: face away from the wall and walk,
 * and it crawls along underneath, every way the keys say, the way it walks on the floor. It only
 * takes to a ceiling it climbed onto, never one it jumped into, so a jump in a low tunnel is still
 * a jump. Off the ceiling's edge, or holding jump, it lets go and drops.</p>
 *
 * <p>It takes a wall to cling to. Standing on the ground next to one, the form walks as normal
 * unless it walks <em>into</em> the wall; off the top edge, it is on the ground again. Sneak on a
 * wall or a ceiling sets it down there, square with the blocks around it ({@code BlockMorphHandler}).</p>
 *
 * <p>Movement is the client's to work out, so the move itself happens there
 * ({@code PlayerEntityBlockFormClimbMixin}); the server only clears the fall it would otherwise
 * count up on the way down ({@code BlockMorphHandler}), which it tracks separately.</p>
 */
public final class BlockFormClimbing {

    /** Blocks per tick along the wall: a steady walk. */
    private static final double SPEED = 0.12D;

    /** How hard the form is held against the wall, so it stays touching it. */
    private static final double GRIP = 0.02D;

    /** How close a wall has to be to count as touching. */
    private static final double REACH = 0.05D;

    /** Who clung to something last tick, on the side that moves them: only they can take to a ceiling. */
    private static final Set<PlayerEntity> CLINGING = Collections.newSetFromMap(new WeakHashMap<>());

    private BlockFormClimbing() {}

    /** Whether this player's box is up against a wall on any side. */
    public static boolean isOnWall(PlayerEntity player) {
        return wallOf(player, null) != null;
    }

    /**
     * Which side a wall touches, preferring the one the player faces; null if none. Only the box's
     * sides are probed, a sliver in from the top and bottom, so a floor or ceiling is not a wall.
     */
    @Nullable
    public static Direction wallOf(PlayerEntity player, @Nullable Direction preferred) {
        Box box = player.getBoundingBox();
        Direction found = null;
        for (Direction side : Direction.Type.HORIZONTAL) {
            Box sliver = switch (side) {
                case EAST -> new Box(box.maxX, box.minY + 0.01D, box.minZ + 0.01D, box.maxX + REACH, box.maxY - 0.01D, box.maxZ - 0.01D);
                case WEST -> new Box(box.minX - REACH, box.minY + 0.01D, box.minZ + 0.01D, box.minX, box.maxY - 0.01D, box.maxZ - 0.01D);
                case SOUTH -> new Box(box.minX + 0.01D, box.minY + 0.01D, box.maxZ, box.maxX - 0.01D, box.maxY - 0.01D, box.maxZ + REACH);
                default -> new Box(box.minX + 0.01D, box.minY + 0.01D, box.minZ - REACH, box.maxX - 0.01D, box.maxY - 0.01D, box.minZ);
            };
            if (player.getWorld().isSpaceEmpty(player, sliver)) continue;
            if (side == preferred) return side;
            if (found == null) found = side;
        }
        return found;
    }

    /** Whether a ceiling is right over this player's box, probed a sliver in from its sides. */
    public static boolean isUnderCeiling(PlayerEntity player) {
        Box box = player.getBoundingBox();
        Box sliver = new Box(box.minX + 0.01D, box.maxY, box.minZ + 0.01D, box.maxX - 0.01D, box.maxY + REACH, box.maxZ - 0.01D);
        return !player.getWorld().isSpaceEmpty(player, sliver);
    }

    /** Whether this player hangs from a ceiling: under one, with nothing under their feet. */
    public static boolean isOnCeiling(PlayerEntity player) {
        return !player.isOnGround() && isUnderCeiling(player);
    }

    /**
     * One tick of clinging, if the player is on a wall or a ceiling: moves them and returns true, or
     * returns false and leaves the tick to vanilla.
     *
     * @param input the movement keys as vanilla hands them to {@code travel}: sideways, up, forward
     */
    public static boolean travel(PlayerEntity player, Vec3d input) {
        boolean clung = clinging(player, input);
        if (clung) {
            CLINGING.add(player);
        } else {
            CLINGING.remove(player);
        }
        return clung;
    }

    private static boolean clinging(PlayerEntity player, Vec3d input) {
        Direction facing = player.getHorizontalFacing();
        Direction wall = wallOf(player, facing);

        // A ceiling it climbed onto, not one it jumped into; and facing the wall it came up, forward
        // is still up that wall.
        if (CLINGING.contains(player) && isOnCeiling(player) && wall != facing) {
            if (player.jumping) return false;
            crawl(player, input);
            return true;
        }
        if (wall == null) return false;

        // On the ground, a wall beside you is just a wall; it is walking into it that climbs.
        boolean into = input.z > 0.01D && wall == facing;
        if (player.isOnGround() && !into) return false;

        double up = Math.abs(input.z) > 0.01D ? Math.signum(input.z) * SPEED : 0.0D;

        Vec3d along = Vec3d.ZERO;
        if (Math.abs(input.x) > 0.01D) {
            float yaw = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            Vec3d left = new Vec3d(MathHelper.cos(yaw), 0.0D, MathHelper.sin(yaw)).multiply(Math.signum(input.x));
            Vec3d normal = new Vec3d(wall.getOffsetX(), 0.0D, wall.getOffsetZ());
            Vec3d flat = left.subtract(normal.multiply(left.dotProduct(normal)));
            if (flat.lengthSquared() > 1.0E-4D) along = flat.normalize().multiply(SPEED);
        }

        hold(player, new Vec3d(along.x + wall.getOffsetX() * GRIP, up, along.z + wall.getOffsetZ() * GRIP));
        return true;
    }

    /** Across a ceiling, the way the keys walk the floor: forward is where the wearer looks. */
    private static void crawl(PlayerEntity player, Vec3d input) {
        Vec3d along = Vec3d.ZERO;
        if (Math.abs(input.x) > 0.01D || Math.abs(input.z) > 0.01D) {
            float yaw = player.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            float sin = MathHelper.sin(yaw);
            float cos = MathHelper.cos(yaw);
            // Vanilla's own turn from keys to a direction (Entity#movementInputToVelocity).
            Vec3d way = new Vec3d(input.x * cos - input.z * sin, 0.0D, input.z * cos + input.x * sin);
            if (way.lengthSquared() > 1.0E-4D) along = way.normalize().multiply(SPEED);
        }
        hold(player, new Vec3d(along.x, GRIP, along.z));
    }

    /** A steady step that stops dead: no drift, no momentum, no fall counted. */
    private static void hold(PlayerEntity player, Vec3d step) {
        player.move(MovementType.SELF, step);
        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.updateLimbs(false);
    }
}
