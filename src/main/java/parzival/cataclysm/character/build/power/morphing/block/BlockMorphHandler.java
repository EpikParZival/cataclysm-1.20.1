package parzival.cataclysm.character.build.power.morphing.block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.PlantBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphManager;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import parzival.cataclysm.Cataclysm;

/**
 * What is different about being a block, as opposed to being a mob: you are solid enough to stand
 * on, nothing can shove you, someone hitting you breaks you back into yourself, and a tap of sneak
 * sets you down on the grid like a placed block.
 *
 * <p>What a set-down block does from there is elsewhere: sneak's switch in {@link BlockFormActions},
 * other people's clicks in {@link BlockFormUse}, redstone and neighbours in {@link BlockFormAnchors}.</p>
 *
 * <p><b>There is no lock.</b> An earlier version froze the player in place after five seconds and
 * made that the condition for all three behaviours. It was removed: a player who wants to pass for
 * scenery can simply stop moving, and taking the choice away — with no way out until somebody found
 * and broke them — turned a power into a trap. Everything here is now keyed on <em>being a block</em>
 * rather than on holding still, so a block morph is solid and breakable while it walks.</p>
 *
 * <h2>Snapping into place, then switching</h2>
 * <p>A block form turns smoothly with its wearer, which gives it away the moment it stands next to
 * real blocks. Pressing sneak once moves the wearer onto the centre of the block they are in: the
 * renderer reads "standing exactly on a block centre" as snapped ({@link #isSnapped}) and squares the
 * form up to the facing a placed one would have, and the body stops turning so looking around does
 * not turn it back. Walking off the centre un-snaps it. So the only state is the player's position,
 * which every client already has.</p>
 *
 * <p>Every press after that, while still snapped, switches the form through what that block does in
 * place — open and shut, lit and out, top and bottom ({@link BlockFormToggles}) — or works it: a
 * lever flicks, a button goes in, a pressure plate is stepped on ({@link BlockFormActions#onSneak}).</p>
 *
 * <p>Only on the press, not while sneak is held, and never into anything solid: if the centre of the
 * block cannot take the wearer's box, the press does nothing rather than pushing them into a wall.</p>
 */
public final class BlockMorphHandler {

    /** Who was sneaking last tick, so a press can be told from a hold. */
    private static final Set<UUID> WAS_SNEAKING = new HashSet<>();

    private BlockMorphHandler() {}

    public static void register() {
        // "Breaking" a block morph is really an attack on an entity, since there is no block there.
        AttackEntityCallback.EVENT.register((attacker, world, hand, target, hitResult) ->
                onAttack(world, target));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                boolean sneaking = player.isSneaking();
                boolean wasSneaking = sneaking
                        ? !WAS_SNEAKING.add(player.getUuid())
                        : !WAS_SNEAKING.remove(player.getUuid());
                if (isBlockMorph(player)) {
                    // Climbing down a wall is not falling; the server counts falls on its own.
                    if (BlockFormClimbing.isOnWall(player) || BlockFormClimbing.isOnCeiling(player)) {
                        player.fallDistance = 0.0F;
                    }
                    BlockFormActions.keepUp(player);
                }

                if (sneaking && !wasSneaking && isBlockMorph(player)) {
                    // The first press sets the form down; every press after switches it.
                    if (isSnapped(player)) {
                        BlockFormActions.onSneak(player);
                    } else {
                        snapToGrid(player);
                    }
                }
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                WAS_SNEAKING.remove(handler.getPlayer().getUuid()));
    }

    /**
     * Whether this player is standing exactly on a block's centre — snapped into place.
     *
     * <p>Read from the position rather than kept as a flag: the snap puts the player there, every
     * client sees the position, and walking off it is un-snapping. So there is nothing to sync and
     * nothing to go stale. Common, because the server switches on it and the body lock reads it on
     * both sides.</p>
     */
    public static boolean isSnapped(Entity entity) {
        double x = entity.getX() - Math.floor(entity.getX());
        double z = entity.getZ() - Math.floor(entity.getZ());
        return Math.abs(x - 0.5D) < SNAP_TOLERANCE && Math.abs(z - 0.5D) < SNAP_TOLERANCE;
    }

    private static final double SNAP_TOLERANCE = 1.0E-3D;

    /**
     * Moves a block form onto the centre of the block it is standing in, if there is room, and turns
     * it the way a placed one would face ({@link BlockFormShape#orient}).
     *
     * <p>The facing is written into the worn state here, on the server, rather than worked out by
     * each client from how the wearer is turned: a bed's box depends on which way it lies, and every
     * side has to agree on that box.</p>
     */
    private static void snapToGrid(ServerPlayerEntity player) {
        MorphState worn = MorphManager.get(player.getUuid());
        if (worn.kind() != MorphState.Kind.BLOCK) return;
        World world = player.getWorld();

        double x = Math.floor(player.getX()) + 0.5D;
        double z = Math.floor(player.getZ()) + 0.5D;
        // Hanging on a wall or from a ceiling, the form settles into a whole block of it, up and down too.
        double y = !player.isOnGround() && (BlockFormClimbing.isOnWall(player) || BlockFormClimbing.isUnderCeiling(player))
                ? Math.round(player.getY())
                : player.getY();

        BlockPos at = BlockPos.ofFloored(x, y + 1.0E-3D, z);
        BlockState oriented = BlockFormToggles.settle(worn.blockState(),
                new BlockFormToggles.Place(world, at, player.getYaw()));

        Box there = BlockFormShape.boxAt(oriented, x, y, z);
        if (!world.isSpaceEmpty(player, there)) return;

        List<BlockPos> clearing = new ArrayList<>();
        if (!roomFor(world, oriented, at, y, clearing)) return;
        for (BlockPos plant : clearing) {
            // Grass is simply replaced, as a placed block replaces it; a flower is knocked out whole.
            world.breakBlock(plant, !world.getBlockState(plant).isReplaceable(), player);
        }

        player.setVelocity(Vec3d.ZERO);
        player.requestTeleport(x, y, z);
        MorphManager.switchBlock(player, oriented);
    }

    /**
     * Whether every block the form would fill can take it, the way a block could be placed there:
     * empty, water, or something a placed block would push aside — grass and flowers, which are
     * gathered into {@code clearing} to be knocked out. Anything else there refuses the form: it
     * does not settle into a redstone line, a torch or a door, which a real block could not either.
     *
     * <p>A block the wearer is standing <em>on</em> is not in the way even when it shares their
     * block space: a carpet, a slab, a path is under the form, not inside it.</p>
     */
    private static boolean roomFor(World world, BlockState oriented, BlockPos at, double feetY, List<BlockPos> clearing) {
        for (BlockFormShape.Part part : BlockFormShape.partsOf(oriented)) {
            BlockPos cell = at.add(part.dx(), part.dy(), part.dz());
            BlockState there = world.getBlockState(cell);
            if (there.isAir() || there.getBlock() instanceof FluidBlock) continue;

            VoxelShape collision = there.getCollisionShape(world, cell);
            if (!collision.isEmpty() && collision.getMax(Direction.Axis.Y) + cell.getY() <= feetY + 1.0E-3D) continue;

            boolean plant = there.getBlock() instanceof PlantBlock || there.isIn(BlockTags.FLOWERS);
            if (there.isReplaceable() || (plant && collision.isEmpty())) {
                clearing.add(cell);
                continue;
            }
            return false;
        }
        return true;
    }

    /**
     * Whether this player is currently wearing a block form.
     *
     * <p>Read from {@code Entity#isCollidable} and {@code LivingEntity#isPushable}, which are common
     * and called for every candidate entity on every movement step, so it stays a type check and a
     * field read.</p>
     */
    public static boolean isBlockMorph(Entity entity) {
        return entity instanceof MorphHolder holder
                && holder.cataclysm$getMorph().kind() == MorphState.Kind.BLOCK;
    }

    /**
     * Turns a punch at a block morph into a revert instead of damage.
     *
     * <p>Returns PASS on the client so the attack packet is still sent — the client half of
     * {@code AttackEntityCallback} suppresses the packet on any non-PASS result, which would mean
     * the server never hears the hit and the block could never be broken.</p>
     */
    private static ActionResult onAttack(World world, Entity target) {
        if (!(target instanceof ServerPlayerEntity victim) || !isBlockMorph(victim)) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            return ActionResult.PASS;
        }

        // Already on the way back out: a second hit breaks nothing more.
        if (((MorphHolder) victim).cataclysm$getTransition().isRunning()) return ActionResult.SUCCESS;

        MorphState state = MorphManager.get(victim.getUuid());
        BlockPos pos = victim.getBlockPos();

        // Knocked out of it: the transformation back, rim and all, but over in a moment, because a
        // broken block is the wearer being thrown out of it rather than choosing to leave.
        MorphManager.eject(victim);

        // 2001 is vanilla's block-broken event: the break sound plus the block's own particles, so
        // it reads as the block giving way rather than as someone being punched.
        world.syncWorldEvent(2001, pos, Block.getRawIdFromState(state.blockState()));

        return ActionResult.SUCCESS;
    }

    /**
     * Transitional cleanup for the removed lock.
     *
     * <p>The lock used to set {@code NoGravity}, and vanilla persists that flag in player NBT — so
     * anyone who logged out while locked under the previous build would rejoin weightless with
     * nothing left in the world that knows to turn it off, and no vanilla command that can reach a
     * player's entity data to fix it. Scoped to block morphs so it cannot stomp another system's
     * flag. Safe to delete once no save predates the lock's removal.</p>
     */
    public static void onJoin(ServerPlayerEntity player) {
        if (MorphManager.get(player.getUuid()).kind() == MorphState.Kind.BLOCK) {
            player.setNoGravity(false);
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Formerly BlockMorphHandler
    // ------------------------------------------------------------------------------------------------

    /*
     * A block has no hands.
     *
     * <p>As a block form you cannot break or place anything, hit anyone, use an item, or work anything
     * with a click — a door, a lever, a chest, another player. What a block form does, it does as the
     * block: by sneak once set down ({@code BlockFormActions}), by redstone, or by somebody else's hand
     * on it ({@code BlockFormUse}). Its own inventory key still opens its own panel.</p>
     *
     * <p>Refused on both sides, so the client never swings at, mines or places anything only to have the
     * server undo it, and in a phase ahead of everything else listening, so no other use of a click — a
     * morph being ridden, a form being opened — runs first. Breaking is refused on the server as well,
     * in case a client gets a break through anyway.</p>
     */
    private static final Identifier FIRST = Cataclysm.id("block_forms_have_no_hands");


    public static void registerHands() {
        AttackBlockCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        AttackBlockCallback.EVENT.register(FIRST, (player, world, hand, pos, direction) -> refuse(player));

        AttackEntityCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(FIRST, (player, world, hand, entity, hit) -> refuse(player));

        UseBlockCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(FIRST, (player, world, hand, hit) -> refuse(player));

        UseEntityCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(FIRST, (player, world, hand, entity, hit) -> refuse(player));

        UseItemCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(FIRST, (player, world, hand) -> isHandless(player)
                ? TypedActionResult.fail(player.getStackInHand(hand))
                : TypedActionResult.pass(player.getStackInHand(hand)));

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> !isHandless(player));
    }

    /** Whether this player is a block, and so can do nothing with their hands. */
    public static boolean isHandless(PlayerEntity player) {
        return !player.isSpectator() && BlockMorphHandler.isBlockMorph(player);
    }

    private static ActionResult refuse(PlayerEntity player) {
        return isHandless(player) ? ActionResult.FAIL : ActionResult.PASS;
    }
}
