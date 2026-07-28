package parzival.cataclysm.mixin.fix.villager;

import net.minecraft.entity.ai.brain.task.FarmerWorkTask;
import net.minecraft.entity.passive.VillagerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops farmers converting their wheat into bread.
 *
 * <p>Vanilla's {@code FarmerWorkTask.craftAndDropBread} turns every 3 wheat into 1 bread while the
 * farmer is stood at its composter, up to 36 bread. That exists because vanilla villagers cannot use
 * wheat for anything — {@code VillagerEntity.ITEM_FOOD_VALUES} only scores bread, potato, carrot and
 * beetroot, so unconverted wheat is worth nothing to them and would never be shared.</p>
 *
 * <p>That reasoning does not hold here. Wheat is in
 * {@code cataclysm:villager_shareable_food}, so the sharing pass already values it and throws it
 * directly, and a crop farm wants the raw wheat as its output rather than bread. Left enabled, the
 * conversion quietly eats 3 wheat per loaf before the farm ever sees it.</p>
 *
 * <p>Cancelling at HEAD leaves the rest of the work task untouched — the farmer still walks to its
 * composter and still composts seeds as normal; it simply stops baking.</p>
 *
 * <p>To get vanilla bread-making back, drop this mixin from {@code cataclysm.mixins.json}.</p>
 */
@Mixin(FarmerWorkTask.class)
public abstract class FarmerNoBreadMixin {

    @Inject(method = "craftAndDropBread", at = @At("HEAD"), cancellable = true)
    private void cataclysm$keepWheatUnbaked(VillagerEntity villager, CallbackInfo ci) {
        ci.cancel();
    }
}
