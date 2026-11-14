package parzival.cataclysm.mixin.character.build.power.morphing;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Equipment;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.character.build.power.morphing.MorphEquipmentSync;

/**
 * Right-clicking armour or an elytra swaps it with what is really worn, not with the borrowed piece.
 *
 * <p>{@code equipAndSwap} reads the slot, empties what it read into the hand, and writes the new piece to
 * the slot. Under a disguise the read was the borrowed chestplate, so one click put a copy of somebody
 * else's chestplate in the hand and wrote the elytra over the wearer's own, deleting it. Clicking the copy
 * then deleted the elytra the same way. See {@link PlayerEntityMorphEquipmentMixin}.</p>
 *
 * <p>Every armour item, the elytra and any modded item using vanilla's {@code Equipment} swap passes
 * through this one default method. Common, because the client predicts the same swap.</p>
 */
@Mixin(Equipment.class)
public interface EquipmentSwapRealArmourMixin {

    @Redirect(method = "equipAndSwap",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerEntity;getEquippedStack(Lnet/minecraft/entity/EquipmentSlot;)Lnet/minecraft/item/ItemStack;"))
    private ItemStack cataclysm$swapWithRealArmour(PlayerEntity player, EquipmentSlot slot) {
        return MorphEquipmentSync.underneath(player, slot);
    }
}
