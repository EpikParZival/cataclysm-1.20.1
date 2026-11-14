package parzival.cataclysm.mixin.character.build.power.morphing.block;

import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormAnchors;

/**
 * Real dust carries power on from a dust form beside it.
 *
 * <p>Dust does not ask other dust for power the way everything else does: it switches wire power
 * off, asks for the rest, and then looks at the dust blocks beside it and takes theirs less one. A
 * dust form is not a block, so the line stopped at it: the form lit up from the dust on one side and
 * the dust on the other side stayed dark. This adds the forms beside it to what it looked at.</p>
 */
@Mixin(RedstoneWireBlock.class)
public abstract class RedstoneWireFormPowerMixin {

    @Inject(method = "getReceivedRedstonePower", at = @At("RETURN"), cancellable = true)
    private void cataclysm$fromDustForms(World world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int form = BlockFormAnchors.dustPowerInto(world, pos);
        if (form > cir.getReturnValueI()) cir.setReturnValue(form);
    }
}
