package parzival.cataclysm.mixin;

import dev.doctor4t.arsenal.cca.ArsenalComponents;
import dev.doctor4t.arsenal.cca.BackWeaponComponent;
import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralTextContent;
import net.minecraft.text.Text;
import net.minecraft.util.UseAction;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.entity.ThrownScytheEntity;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmEnchants;
import parzival.cataclysm.index.CataclysmKeybinds;

import java.util.List;

@Mixin(Item.class)
public abstract class ScytheItemMixin {

    @Inject(method = "getUseAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getUseAction(ItemStack stack, CallbackInfoReturnable<UseAction> cir) {
        if ((Object)this instanceof ScytheItem &&
                EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0) {
            cir.setReturnValue(UseAction.SPEAR);
        }
    }

    @Inject(method = "getMaxUseTime", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getMaxUseTime(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if ((Object)this instanceof ScytheItem &&
                EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0) {
            cir.setReturnValue(72000);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cataclysm$use(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        ItemStack stack = user.getStackInHand(hand);
        if ((Object)this instanceof ScytheItem &&
                EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0) {
            user.setCurrentHand(hand);
            cir.setReturnValue(TypedActionResult.consume(stack));
        }
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"))
    private void cataclysm$onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks, CallbackInfo ci) {
        if (!(user instanceof PlayerEntity player)) return;

        if ((Object)this instanceof ScytheItem &&
                EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0) {

            int useTicks = 72000 - remainingUseTicks;
            if (useTicks < 10) return;

            if (!world.isClient) {
                // Spawn thrown scythe entity
                ThrownScytheEntity entity = new ThrownScytheEntity(
                        CataclysmEntities.THROWN_SCYTHE, player, stack.copy(), world
                );
                entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, 2.5F, 1.0F);

                if (player.getAbilities().creativeMode) {
                    entity.pickupType = ThrownScytheEntity.PickupPermission.CREATIVE_ONLY;
                }

                world.spawnEntity(entity);
                world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_THROW,
                        SoundCategory.PLAYERS, 1f, 1f);

                if (!player.getAbilities().creativeMode) {
                    // Check if the scythe came from backslot
                    BackWeaponComponent backSlot = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
                    if (backSlot != null && ItemStack.areItemsEqual(backSlot.getBackWeaponInventory().getStack(0), stack)) {
                        backSlot.setBackWeapon(ItemStack.EMPTY);
                    } else {
                        player.setStackInHand(player.getActiveHand(), ItemStack.EMPTY);
                    }
                }
            }
        }
    }
}
