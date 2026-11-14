package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.util.ActionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;

/**
 * And a paw does not build.
 *
 * <p>At {@link BlockItem} rather than at the use-block event, because the event cannot tell placing from
 * interacting. Refusing every right-click while holding a block would also refuse opening the chest you
 * were holding it over, which is not the rule — the rule is about what a wolf can do with a stack of
 * stone, not about whether it can open a door.</p>
 *
 * <p>Foliage is exempt by the same tag the mining is, so an animal can still plant a sapling but not wall
 * itself in. Anything that places a block without being a {@code BlockItem} — a bucket, a boat, an item
 * frame — is out of scope on purpose: this is about building, and drawing the line at the class vanilla
 * uses for building keeps it somewhere explicable.</p>
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMorphPlacementMixin {

    @Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
    private void cataclysm$pawsDoNotBuild(ItemUsageContext context,
                                          CallbackInfoReturnable<ActionResult> cir) {
        if (context.getPlayer() == null) return;

        BlockItem self = (BlockItem) (Object) this;
        if (!MorphTraits.mayDisturb(context.getPlayer(), self.getBlock().getDefaultState())) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }
}
