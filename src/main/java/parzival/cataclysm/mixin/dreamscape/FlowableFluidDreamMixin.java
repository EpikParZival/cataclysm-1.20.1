package parzival.cataclysm.mixin.dreamscape;

import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.dreamscape.Dreamscape;

/** Water and lava in a dream stay as they were built: a scene's cut edges would otherwise pour into the void. */
@Mixin(FlowableFluid.class)
public abstract class FlowableFluidDreamMixin {

    @Inject(method = "onScheduledTick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$stillInDreams(World world, BlockPos pos, FluidState state, CallbackInfo ci) {
        if (Dreamscape.isDreamWorld(world)) ci.cancel();
    }
}
