package parzival.cataclysm.mixin.character.build.power.illagerrts.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.illagerrts.client.IllusionerCaptainVisuals;

@Mixin(ClientWorld.class)
abstract class StarfallTerrainMixin {
    @Inject(method = "scheduleBlockRerenderIfNeeded", at = @At("HEAD"))
    private void cataclysm$markChangedSurface(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        if (before != after) IllusionerCaptainVisuals.blockChanged((ClientWorld) (Object) this, pos);
    }
}
