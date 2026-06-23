package parzival.cataclysm.mixin.scythe;

import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.scythe.PinnedScytheAccess;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(ServerPlayerInteractionManager.class)
public abstract class PinnedPlayerInteractionManagerMixin {
    @Shadow @Final protected ServerPlayerEntity player;

    @Inject(method = "processBlockBreakingAction", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$blockBreakInputWhilePinned(BlockPos pos, PlayerActionC2SPacket.Action action, Direction direction, int worldHeight, int sequence, CallbackInfo ci) {
        if (ScythePinning.isPlayerPinned(player) || cataclysm$isProtectedPinnedScytheBlock(pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "tryBreakBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$tryBreakBlockWhilePinned(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (ScythePinning.isPlayerPinned(player) || cataclysm$isProtectedPinnedScytheBlock(pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$interactBlockWhilePinned(ServerPlayerEntity player, World world, ItemStack stack, Hand hand, BlockHitResult hitResult, CallbackInfoReturnable<ActionResult> cir) {
        if (ScythePinning.isPlayerPinned(player)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$interactItemWhilePinned(ServerPlayerEntity player, World world, ItemStack stack, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (ScythePinning.isPlayerPinned(player)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    private boolean cataclysm$isProtectedPinnedScytheBlock(BlockPos pos) {
        if (pos == null || player == null || player.getWorld().isClient) {
            return false;
        }

        double range = Math.max(8.0D, ScytheHurlingConfig.get().escape.pinnedScytheSearchRange);
        Box searchBox = new Box(pos).expand(range);

        for (ThrownScytheEntity scythe : player.getWorld().getEntitiesByClass(
                ThrownScytheEntity.class,
                searchBox,
                candidate -> candidate != null && !candidate.isRemoved() && candidate.hasPinnedEntities()
        )) {
            if (scythe instanceof PinnedScytheAccess access && access.cataclysm$isProtectingPinnedBlock(pos)) {
                return true;
            }
        }

        return false;
    }
}
