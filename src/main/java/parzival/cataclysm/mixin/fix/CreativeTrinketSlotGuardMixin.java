package parzival.cataclysm.mixin.fix;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.compat.TrinketSlotNumbering;

/**
 * A creative-mode write puts an item only into a trinket slot that can hold it. See
 * {@link TrinketSlotNumbering}.
 *
 * <p>Vanilla trusts the creative client's slot number and item completely, and Trinkets extends that trust
 * to its own slots. A refused write leaves the server's slot as it was and sends the client the real
 * inventory, so its view is corrected rather than left showing an item the server does not hold.</p>
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class CreativeTrinketSlotGuardMixin {

    @Shadow
    public ServerPlayerEntity player;

    @WrapOperation(method = "onCreativeInventoryAction",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/screen/slot/Slot;setStack(Lnet/minecraft/item/ItemStack;)V"))
    private void cataclysm$onlyWhereItFits(Slot slot, ItemStack stack, Operation<Void> original) {
        if (TrinketSlotNumbering.accepts(slot, stack)) {
            original.call(slot, stack);
            return;
        }

        Cataclysm.LOGGER.warn("[Trinkets] Refused a creative write of {} into {} for {}: not valid for that slot",
                stack.getItem(), TrinketSlotNumbering.describe(slot), player.getGameProfile().getName());
        player.playerScreenHandler.syncState();
    }
}
