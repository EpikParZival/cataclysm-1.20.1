package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormUse;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A screen opened on a block form is answered by {@code BlockFormUse} wherever the server asks
 * whether a screen is still usable before acting on a click: slots, buttons (the enchanting table's,
 * the stonecutter's), the recipe book, the anvil's name field, the beacon's chosen powers.
 *
 * <p>The containers and workstations themselves check that their block is still in the world,
 * which a form never is; everything else about them is left as it is.</p>
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerScreenFormUseMixin {

    @WrapOperation(method = {"onClickSlot", "onButtonClick", "onCraftRequest", "onRenameItem", "onUpdateBeacon"},
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/screen/ScreenHandler;canUse(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean cataclysm$formScreenStillUsable(ScreenHandler handler, PlayerEntity player,
                                                    Operation<Boolean> original) {
        Boolean form = BlockFormUse.canUse(handler, player);
        return form != null ? form : original.call(handler, player);
    }
}
