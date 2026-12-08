package parzival.cataclysm.mixin.character.build.domain.vampire;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.domain.overlay.vampire.ThresholdCurse;
import parzival.cataclysm.character.build.domain.overlay.vampire.threshold.ThresholdBarriers;

/**
 * Placing a block, for the threshold curse.
 *
 * <ul>
 *   <li><b>After</b>: a door or trapdoor placed by a player becomes theirs. Fabric has no block-placed
 *       event on this version, and every door item is a {@code BlockItem}, so this is the one place that
 *       sees them all.</li>
 *   <li><b>Before</b>: Scott may not build inside a home that bars him. Otherwise he could reach through
 *       an open door and set down a door of his own inside, and a home with his threshold in it counts as
 *       his. Checked on his own client too, from the homes the server sent it, so the block is never
 *       predicted there and then taken back.</li>
 * </ul>
 *
 * <p>{@code context.getBlockPos()} is where the block goes: {@code place} only swaps the context through
 * {@code getPlacementContext}, which no door or trapdoor item overrides.</p>
 */
@Mixin(BlockItem.class)
public abstract class BlockItemThresholdMixin {

    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At("HEAD"), cancellable = true)
    private void cataclysm$noBuildingInBarredHomes(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> cir) {
        PlayerEntity placer = context.getPlayer();
        if (placer instanceof ServerPlayerEntity player) {
            if (!ThresholdCurse.mayPlace(player, context.getBlockPos())) {
                // In case the client placed it in its own world anyway: put the slot right.
                player.playerScreenHandler.syncState();
                cir.setReturnValue(ActionResult.FAIL);
            }
        } else if (placer != null && context.getWorld().isClient()
                && ThresholdBarriers.covers(ThresholdBarriers.homesFor(placer), context.getBlockPos())) {
            // Scott's own client knows the homes too, and does not predict a block the server will refuse.
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At("RETURN"))
    private void cataclysm$recordThresholdOwner(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (!cir.getReturnValue().isAccepted()) return;
        if (context.getWorld() instanceof ServerWorld world && context.getPlayer() instanceof ServerPlayerEntity player) {
            ThresholdCurse.onBlockPlaced(world, context.getBlockPos(), player);
        }
    }
}
