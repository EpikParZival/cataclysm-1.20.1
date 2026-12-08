package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.StarfallSoulSink;
import parzival.cataclysm.character.build.power.illagerrts.raid.StarfallGravity;

@Mixin(LivingEntity.class)
abstract class StarfallSoulTrackerMixin {
    @Inject(method="onTrackedDataSet",at=@At("TAIL"))
    private void cataclysm$markSoulSink(TrackedData<?> key, CallbackInfo ci) {
        var e=(LivingEntity)(Object)this;
        if(e.getWorld() instanceof ClientWorld && StarfallGravity.isPullTracker(e,key)) StarfallSoulSink.track(e);
    }
}
