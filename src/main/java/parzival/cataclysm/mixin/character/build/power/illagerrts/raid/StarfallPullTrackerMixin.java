package parzival.cataclysm.mixin.character.build.power.illagerrts.raid;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallGravity;

/** Included in the initial vanilla entity snapshot, then sent only when the mark changes. */
@Mixin(LivingEntity.class)
abstract class StarfallPullTrackerMixin implements StarfallGravity.Holder {
    @Unique private static final TrackedData<Boolean> CATACLYSM_STARFALL_PULL =
            DataTracker.registerData(LivingEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    @Inject(method="initDataTracker", at=@At("TAIL"))
    private void cataclysm$initStarfallPull(CallbackInfo ci) {
        ((LivingEntity)(Object)this).getDataTracker().startTracking(CATACLYSM_STARFALL_PULL, false);
    }

    @Override public TrackedData<Boolean> cataclysm$starfallPullKey() { return CATACLYSM_STARFALL_PULL; }
}
