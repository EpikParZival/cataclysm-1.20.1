package parzival.cataclysm.mixin.character.build.power.morphing.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormUse;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The once-a-tick checks that close a screen whose block has gone, answered for screens opened on a
 * block form. See {@code ServerScreenFormUseMixin}.
 *
 * <p><b>Two of them.</b> {@code ServerPlayerEntity.tick} checks, and so does
 * {@code PlayerEntity.tick} on the server side. Only the first was answered at first, so the second
 * shut every form screen whose own check fails a tick after it opened: the crafting table, furnace
 * and shulker box flashed and closed, while a chest, whose check passes anyway, stayed.</p>
 */
@Mixin({PlayerEntity.class, ServerPlayerEntity.class})
public abstract class ServerPlayerFormScreenMixin {

    @WrapOperation(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/screen/ScreenHandler;canUse(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean cataclysm$formScreenStillOpen(ScreenHandler handler, PlayerEntity player,
                                                  Operation<Boolean> original) {
        Boolean form = BlockFormUse.canUse(handler, player);
        return form != null ? form : original.call(handler, player);
    }
}
