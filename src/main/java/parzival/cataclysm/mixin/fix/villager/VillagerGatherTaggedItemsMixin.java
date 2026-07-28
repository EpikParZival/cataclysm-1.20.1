package parzival.cataclysm.mixin.fix.villager;

import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.fix.villager.VillagerFarmTags;

/**
 * Lets villagers pick up modded crops.
 *
 * <p>Vanilla's {@code VillagerEntity.canGather} is:</p>
 * <pre>
 * return (GATHERABLE_ITEMS.contains(item) || profession.gatherableItems().contains(item))
 *         &amp;&amp; getInventory().canInsert(stack);
 * </pre>
 *
 * <p>Both of those are fixed sets baked in at class-init, so anything a content mod adds — flax,
 * oat, and the rest — is invisible to villagers regardless of what the mod itself declares. The
 * item is not "wanted", so the villager will not walk to it, will not pick it up, and consequently
 * has nothing to replant or hand over. It just lies on the ground until something else grabs it or
 * it despawns.</p>
 *
 * <p>This widens the check to anything in {@link VillagerFarmTags#FARM_PRODUCE}. The inventory-space
 * condition is kept, because dropping it would let villagers "want" items they cannot hold and
 * leave them pathing at a stack forever.</p>
 *
 * <p>Additive only — it can turn a {@code false} into {@code true} and never the reverse, so no
 * vanilla gathering behaviour changes.</p>
 */
@Mixin(VillagerEntity.class)
public abstract class VillagerGatherTaggedItemsMixin {

    @Inject(method = "canGather", at = @At("HEAD"), cancellable = true)
    private void cataclysm$gatherTaggedFarmProduce(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!VillagerFarmTags.isFarmProduce(stack)) return;

        VillagerEntity self = (VillagerEntity) (Object) this;
        if (self.getInventory().canInsert(stack)) {
            cir.setReturnValue(true);
        }
    }
}
