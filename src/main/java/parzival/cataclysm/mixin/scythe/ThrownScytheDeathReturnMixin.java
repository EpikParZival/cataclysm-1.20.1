package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(ServerPlayerEntity.class)
public abstract class ThrownScytheDeathReturnMixin {
    private static final double DEATH_SCYTHE_SEARCH_RANGE = 1024.0D;

    @Inject(method = "onDeath", at = @At("HEAD"))
    private void cataclysm$restoreThrownScythesBeforeDeathDrops(DamageSource damageSource, CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        ScytheBackSlotHelper.restoreThrownStacksForDeath(player);
        cataclysm$discardOwnedThrownScythes(player);
    }

    private void cataclysm$discardOwnedThrownScythes(ServerPlayerEntity player) {
        if (player == null || player.getWorld().isClient) return;

        Box searchBox = player.getBoundingBox().expand(DEATH_SCYTHE_SEARCH_RANGE);
        for (ThrownScytheEntity scythe : player.getWorld().getEntitiesByClass(ThrownScytheEntity.class, searchBox, entity -> {
            if (!(entity.getOwner() instanceof PlayerEntity owner)) return false;
            return owner.getUuid().equals(player.getUuid()) && ScytheBackSlotHelper.isThrownDisabledStack(entity.getStack());
        })) {
            scythe.discard();
        }
    }
}
