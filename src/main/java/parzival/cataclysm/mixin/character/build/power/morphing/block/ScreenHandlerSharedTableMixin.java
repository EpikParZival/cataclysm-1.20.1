package parzival.cataclysm.mixin.character.build.power.morphing.block;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.screen.ScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormEnchanting;

/**
 * A screen on an enchanting table form's shared slots leaves them where they are when it closes,
 * rather than emptying them into the pockets of whoever closed it — everybody else using the table
 * is still looking at them. See {@link BlockFormEnchanting}.
 *
 * <p>Here rather than in the screen, because the table's screen may be vanilla's or Enchancement's,
 * and both hand their slots back through this one method.</p>
 */
@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerSharedTableMixin {

    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void cataclysm$keepTheTable(PlayerEntity player, Inventory inventory, CallbackInfo ci) {
        if (!BlockFormEnchanting.isShared(inventory)) return;
        BlockFormEnchanting.closed((ScreenHandler) (Object) this, inventory);
        ci.cancel();
    }
}
