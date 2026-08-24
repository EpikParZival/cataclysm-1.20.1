package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.morph.client.render.MorphDrawnBackItem;

/**
 * Draws the borrowed back-slot weapon in a disguise's hand, in third person.
 *
 * <p>The item genuinely held is still the wearer's own and still behaves as it should — see
 * {@link MorphDrawnBackItem} for why this one piece of the disguise stops at the model.</p>
 *
 * <p>{@code @ModifyVariable} on the stack argument rather than a redirect on whatever produced it: the
 * held stack arrives here already resolved, and rewriting the argument reaches every path that leads to
 * this renderer without needing to know which of them did the resolving.</p>
 */
@Mixin(HeldItemFeatureRenderer.class)
public class HeldItemMorphAppearanceMixin {

    /**
     * The main hand only. {@code renderItem} is called once per hand, and substituting without asking
     * which put the drawn back weapon in both — a borrowed spyglass appeared in the off-hand of a
     * disguise whose off-hand was empty.
     *
     * <p>Resolved against the entity's handedness rather than assumed, for the same reason the slot
     * marker is: a left-handed player's main hand is the left arm, and assuming otherwise swaps the two.</p>
     */
    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack cataclysm$drawnBackWeapon(ItemStack held, LivingEntity entity, ItemStack stack,
                                                ModelTransformationMode mode, Arm arm) {
        if (!(entity instanceof PlayerEntity player)) return held;
        if (arm != entity.getMainArm()) return held;

        return MorphDrawnBackItem.substitute(player, held);
    }
}
