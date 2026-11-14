package parzival.cataclysm.mixin.character.build.power.morphing.block;

import net.minecraft.block.AbstractBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.block.BlockFormAnchors;

/**
 * Where the world asks a position for redstone power, a set-down block form there answers too.
 *
 * <p>Every power query in vanilla (dust, repeaters, pistons, doors, lamps) comes down to asking the
 * state at a position for its weak or strong power toward a side. At an anchored form's position
 * that state is air, or the grass the wearer is standing in, so the form's own power is added here:
 * the higher of the two wins. See {@code BlockFormAnchors}.</p>
 *
 * <p>Called constantly, so it is one empty-map check whenever nobody is set down as a power source.</p>
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class BlockStateFormPowerMixin {

    @Inject(method = "getWeakRedstonePower", at = @At("RETURN"), cancellable = true)
    private void cataclysm$formWeakPower(BlockView world, BlockPos pos, Direction direction,
                                         CallbackInfoReturnable<Integer> cir) {
        int form = BlockFormAnchors.weakPowerAt(world, pos, direction);
        if (form > cir.getReturnValueI()) cir.setReturnValue(form);
    }

    @Inject(method = "getStrongRedstonePower", at = @At("RETURN"), cancellable = true)
    private void cataclysm$formStrongPower(BlockView world, BlockPos pos, Direction direction,
                                           CallbackInfoReturnable<Integer> cir) {
        int form = BlockFormAnchors.strongPowerAt(world, pos, direction);
        if (form > cir.getReturnValueI()) cir.setReturnValue(form);
    }
}
