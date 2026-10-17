package parzival.cataclysm.mixin.fix;

import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.compat.TrinketSlotNumbering;

/**
 * Settles the inventory screen's slot numbering once a player exists, on both sides. See
 * {@link TrinketSlotNumbering}.
 *
 * <p>Here rather than in the screen handler's own constructor, because Arsenal and Trinkets both add their
 * slots at that constructor's return and which goes first is not fixed. By the time the player's
 * constructor returns, both have.</p>
 */
@Mixin(PlayerEntity.class)
public abstract class TrinketSlotNumberingMixin {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void cataclysm$settleTrinketSlots(CallbackInfo ci) {
        TrinketSlotNumbering.settle(((PlayerEntity) (Object) this).playerScreenHandler);
    }
}
