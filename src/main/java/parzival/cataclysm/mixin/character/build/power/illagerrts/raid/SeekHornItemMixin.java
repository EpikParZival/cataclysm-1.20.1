package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.GoatHornItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;

@Mixin(GoatHornItem.class)
public abstract class SeekHornItemMixin {
    @Inject(method = "use", at = @At("RETURN"))
    private void cataclysm$callRaid(World world, PlayerEntity player, Hand hand,
                                    CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        if (player instanceof ServerPlayerEntity serverPlayer && cir.getReturnValue().getResult().isAccepted()) {
            SeekHornRaid.soundHorn(serverPlayer, cir.getReturnValue().getValue());
        }
    }
}
