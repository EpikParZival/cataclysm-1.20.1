package parzival.cataclysm.mixin.dreamscape;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.dreamscape.Dreamscape;

/** A dream world: every block a visit changes remembered, and weather of its own. */
@Mixin(World.class)
public abstract class WorldDreamSceneMixin {

    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z", at = @At("HEAD"))
    private void cataclysm$rememberScene(BlockPos pos, BlockState state, int flags, int maxUpdateDepth,
                                         CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerWorld world) Dreamscape.beforeBlockChange(world, pos);
    }

    /**
     * A dream world shares the overworld's weather in vanilla, so rain outside would fade a scene's moons
     * and darken its sky. Never raining here, on either side: no rain, no storm, no lightning.
     */
    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noRain(float delta, CallbackInfoReturnable<Float> cir) {
        if (Dreamscape.isDreamWorld((World) (Object) this)) cir.setReturnValue(0.0F);
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if (Dreamscape.isDreamWorld((World) (Object) this)) cir.setReturnValue(0.0F);
    }
}
