package parzival.cataclysm.mixin.dreamscape;

import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.dreamscape.Dreamscape;

/** Gravel and sand in a dream hang where they were built, over the void or not. */
@Mixin(FallingBlock.class)
public abstract class FallingBlockDreamMixin {

    @Inject(method = "scheduledTick", at = @At("HEAD"), cancellable = true)
    private void cataclysm$stillInDreams(BlockState state, ServerWorld world, BlockPos pos, Random random, CallbackInfo ci) {
        if (Dreamscape.isDreamWorld(world)) ci.cancel();
    }
}
