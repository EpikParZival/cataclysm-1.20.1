package parzival.cataclysm.mixin.fix;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.Cataclysm;

/**
 * Stops WilderNature's Bounty Board from throwing on the client, which froze world streaming.
 *
 * <h2>The bug</h2>
 * <p>{@code BountyBoardBlockEntity.getRandomContract()} is a one-line funnel to
 * {@code ContractReloader.getRandomContractOfTier(tier)}. That reloader is populated from
 * <em>data</em>, so on a multiplayer client its table is empty and the call throws
 * {@code RuntimeException: No contracts available for tier: wildernature:tier1}.</p>
 *
 * <p>Vanilla never serialises a block entity client-side, so this normally lies dormant.
 * <b>Bobby</b> does: it caches real chunks to disk as they leave view distance, and that runs
 * inside the handler for {@code ChunkRenderDistanceCenterS2CPacket} — the packet that moves
 * the client's chunk-map centre as the player walks. So:</p>
 * <ol>
 *   <li>Player walks; server sends a new chunk-map centre.</li>
 *   <li>Handling it unloads the chunks that just left range.</li>
 *   <li>Bobby saves each one, serialising its block entities.</li>
 *   <li>A Bounty Board in one of them throws.</li>
 *   <li>The exception escapes the packet handler, so <b>the centre is never updated</b>.</li>
 * </ol>
 *
 * <p>From then on the client's view-range window is stuck at the old position: the server keeps
 * streaming chunks for where the player actually is and the client discards every one with
 * "Ignoring chunk since it's not in the view range". The world stops loading and stays stopped
 * until a reconnect resets {@code ClientChunkManager}. Observed as 25 throws over eight seconds
 * followed by 364 rejected chunks. It recurs "in the same places" because it needs a Bounty
 * Board, and those sit at fixed positions.</p>
 *
 * <h2>Why this targets getRandomContract</h2>
 * <p>An earlier version of this mixin cancelled the client-side {@code writeNbt} instead. That
 * did stop the freeze, but it was the wrong layer: with no {@code contracts} key in the cached
 * NBT, {@code readNbt} takes its else-branch and calls {@code fillWithRandomContracts()} — which
 * reaches the same throw from the <em>load</em> side. Same exception, new call path.</p>
 *
 * <p>{@code getRandomContract()} is the single point every path funnels through — the NBT write,
 * the NBT read's fill, {@code getContracts()}'s per-slot top-up, and {@code tryReroll()}. Guarding
 * it once covers all of them, and it is less invasive than suppressing the write: real contract
 * data still round-trips through Bobby's cache whenever the client actually has it.</p>
 *
 * <p>The placeholder is only ever reachable client-side, where contracts are cosmetic — the block
 * entity renderer never reads them, and opening the board goes through a server-side menu with
 * authoritative data. A fake (Bobby) chunk cannot be interacted with at all.</p>
 *
 * <p>Guarded twice over: registered client-side only, and the body still checks
 * {@link World#isClient()} so a single-player integrated server — same JVM, contract data present
 * — keeps generating real contracts.</p>
 *
 * <p>{@code remap = false} is correct here for two reasons: the target is a third-party class, and
 * {@code getRandomContract} is WilderNature's own method name, not a mapped Minecraft one.</p>
 */
@Pseudo
@Mixin(targets = "net.satisfy.wildernature.block.entity.BountyBoardBlockEntity")
public class BountyBoardClientNbtMixin {

    /** Stands in for a contract the client has no data to choose. Never leaves the client. */
    private static final Identifier CATACLYSM$CLIENT_PLACEHOLDER =
            new Identifier(Cataclysm.MOD_ID, "unavailable_client_contract");

    @Inject(method = "getRandomContract", at = @At("HEAD"), cancellable = true, remap = false)
    private void cataclysm$dontGenerateContractsClientSide(CallbackInfoReturnable<Identifier> cir) {
        World world = ((BlockEntity) (Object) this).getWorld();

        if (world != null && world.isClient()) {
            cir.setReturnValue(CATACLYSM$CLIENT_PLACEHOLDER);
        }
    }
}
