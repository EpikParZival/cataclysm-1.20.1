package parzival.cataclysm.mixin.loyalty;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

@Mixin(ServerPlayerEntity.class)
public abstract class LoyaltyDeathReturnMixin {
    @Inject(method = "onDeath", at = @At("HEAD"))
    private void cataclysm$restoreThrownLoyaltyItemsBeforeDeathDrops(DamageSource damageSource, CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        LoyaltySlotReturnHelper.restoreThrownPlaceholdersForDeath(player);
        LoyaltySlotReturnHelper.discardOwnedProjectilesForDeath(player);
    }
}
