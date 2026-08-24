package parzival.cataclysm.morph.block;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphManager;
import parzival.cataclysm.morph.MorphState;

/**
 * What is different about being a block, as opposed to being a mob: you are solid enough to stand
 * on, nothing can shove you, and someone hitting you breaks you back into yourself.
 *
 * <p><b>There is no lock.</b> An earlier version froze the player in place after five seconds and
 * made that the condition for all three behaviours. It was removed: a player who wants to pass for
 * scenery can simply stop moving, and taking the choice away — with no way out until somebody found
 * and broke them — turned a power into a trap. Everything here is now keyed on <em>being a block</em>
 * rather than on holding still, so a block morph is solid and breakable while it walks.</p>
 *
 * <p>That leaves nothing to tick, nothing to freeze, and nothing to sync beyond the form itself:
 * every client already learns the form from {@code cataclysm:morph_sync}, so the two collision hooks
 * can read it straight off {@link MorphHolder} on both sides.</p>
 */
public final class BlockMorphHandler {

    private BlockMorphHandler() {}

    public static void register() {
        // "Breaking" a block morph is really an attack on an entity, since there is no block there.
        AttackEntityCallback.EVENT.register((attacker, world, hand, target, hitResult) ->
                onAttack(world, target));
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

        MorphState state = MorphManager.get(victim.getUuid());
        BlockPos pos = victim.getBlockPos();

        MorphManager.clear(victim);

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
}
