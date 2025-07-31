package parzival.cataclysm.mixin;

import dev.doctor4t.arsenal.index.ArsenalItems;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class ArsenalDropFixMixin {

    @Inject(method = "dropEquipment", at = @At("HEAD"))
    private void cataclysm$controlWeaponDrops(DamageSource source, int looting, boolean allowDrops, CallbackInfo ci) {
        LivingEntity entity = (LivingEntity)(Object)this;
        ItemStack mainhand = entity.getEquippedStack(EquipmentSlot.MAINHAND);

        // Trident (Vanilla)
        if (mainhand.isOf(Items.TRIDENT) && entity.getRandom().nextFloat() > 0.085f) {
            entity.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }

        // Anchorblade (Arsenal)
        if (mainhand.isOf(ArsenalItems.ANCHORBLADE) && entity.getRandom().nextFloat() > 0.035f) {
            entity.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }

        // Scythe (Arsenal)
        if (mainhand.isOf(ArsenalItems.SCYTHE) && entity.getRandom().nextFloat() > 0.065f) {
            entity.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }
}

//Add tweakable config later?