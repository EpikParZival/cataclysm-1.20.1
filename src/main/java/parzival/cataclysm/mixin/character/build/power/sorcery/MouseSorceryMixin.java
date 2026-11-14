package parzival.cataclysm.mixin.character.build.power.sorcery;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Mouse;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryClient;
import parzival.cataclysm.character.build.power.telekinesis.client.TelekinesisClient;

/**
 * The wheel sizes Sorcery's bolt while middle mouse is held on its slot, and moves what telekinesis holds closer
 * or further on its; the hotbar stays put.
 * Any other time the wheel scrolls the hotbar as ever. A condition on the call rather than a cancel
 * of the method, so another mod wrapping the same call still gets it.
 */
@Mixin(Mouse.class)
public abstract class MouseSorceryMixin {

    @WrapWithCondition(method = "onMouseScroll",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;scrollInHotbar(D)V"))
    private boolean cataclysm$sizeBolt(PlayerInventory inventory, double amount) {
        return !SorceryClient.scroll(amount) && !TelekinesisClient.scroll(amount);
    }
}
