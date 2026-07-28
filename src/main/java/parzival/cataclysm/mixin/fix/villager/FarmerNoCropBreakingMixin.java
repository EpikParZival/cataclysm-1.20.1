package parzival.cataclysm.mixin.fix.villager;

import net.minecraft.entity.ai.brain.task.FarmerVillagerTask;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stops villagers breaking and re-sowing crops.
 *
 * <p>Vanilla's {@code FarmerVillagerTask} destroys a mature crop block outright and then replants
 * from a <b>hardcoded</b> seed table — wheat_seeds, potato, carrot, beetroot_seeds and the two 1.20
 * additions. Nothing else exists in that table, so when a farmer breaks a modded crop it replants
 * whatever vanilla seed happens to be in its inventory instead. That is why a tomato plant comes
 * back as an onion or a carrot: the break is indiscriminate, the replant is not.</p>
 *
 * <p>It also loses the crop's real drops through the loot table rather than handing them to the
 * villager, and consumes a seed on every cycle.</p>
 *
 * <p>{@code isSuitableTarget} is what nominates a block for that whole routine — mature crop to
 * break, or empty farmland to sow. Returning {@code false} means the task never acquires a target,
 * so no crop is ever broken and no seed is ever placed. Harvesting is left entirely to
 * {@code VillagerCropTending}, which resets the crop to age 0 in place so it simply regrows.</p>
 *
 * <p>This does mean vanilla crops are no longer farmed by the vanilla routine either — which is the
 * point, since the in-place harvest covers them and does not destroy anything. Bone-mealing is a
 * separate task and is unaffected.</p>
 *
 * <p>To restore vanilla farming, drop this entry from {@code cataclysm.mixins.json}.</p>
 */
@Mixin(FarmerVillagerTask.class)
public abstract class FarmerNoCropBreakingMixin {

    @Inject(method = "isSuitableTarget", at = @At("HEAD"), cancellable = true)
    private void cataclysm$neverBreakOrSow(BlockPos pos, ServerWorld world,
                                           CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}
