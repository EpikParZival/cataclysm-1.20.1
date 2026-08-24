package parzival.cataclysm.mixin.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import parzival.cataclysm.morph.client.render.MorphDrawnBackItem;

/**
 * The same borrowed back-slot model, in the wearer's own view.
 *
 * <p>Separate from the third-person mixin because first person is an entirely different renderer with
 * its own arm handling — vanilla shares no code between them — and a disguise that only its audience
 * could see would be a strange half of the feature.</p>
 */
@Mixin(HeldItemRenderer.class)
public class FirstPersonMorphBackItemMixin {

    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack cataclysm$drawnBackWeapon(ItemStack held, AbstractClientPlayerEntity player,
                                                float tickDelta, float pitch, Hand hand) {
        // Main hand only: the off-hand is its own borrowed slot and must not be handed the back weapon.
        return hand == Hand.MAIN_HAND ? MorphDrawnBackItem.substitute(player, held) : held;
    }
}
