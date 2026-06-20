package parzival.cataclysm.mixin.scythe;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.index.CataclysmEnchants;
import parzival.cataclysm.scythe.CataclysmScytheTags;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

@Mixin(Item.class)
public abstract class TaggedHurlingWeaponMixin {

    @Unique
    private static boolean cataclysm$canHurl(ItemStack stack) {
        return !stack.isEmpty()
                && stack.isIn(CataclysmScytheTags.HURLING_WEAPONS)
                && EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0;
    }

    @Unique
    private static int cataclysm$getHurlingLevel(ItemStack stack) {
        return EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack);
    }

    @Inject(method = "getUseAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getUseAction(ItemStack stack, CallbackInfoReturnable<UseAction> cir) {
        if (cataclysm$canHurl(stack)) {
            cir.setReturnValue(UseAction.SPEAR);
        }
    }

    @Inject(method = "getMaxUseTime", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getMaxUseTime(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cataclysm$canHurl(stack)) {
            cir.setReturnValue(72000);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cataclysm$use(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        ItemStack stack = user.getStackInHand(hand);
        if (cataclysm$canHurl(stack)) {
            user.setCurrentHand(hand);
            cir.setReturnValue(TypedActionResult.consume(stack));
        }
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks, CallbackInfo ci) {
        if (!(user instanceof PlayerEntity player)) return;
        if (!cataclysm$canHurl(stack)) return;

        int useTicks = 72000 - remainingUseTicks;
        if (useTicks < 10) return;

        if (!world.isClient) {
            ItemStack thrownStack = stack.copy();
            thrownStack.setCount(1);

            ThrownScytheEntity entity = new ThrownScytheEntity(world, player, thrownStack);
            int level = cataclysm$getHurlingLevel(stack);
            float speed = 2.4F + (0.25F * level);
            entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, speed, 1.0F);

            Hand activeHand = player.getActiveHand();
            if (activeHand == Hand.OFF_HAND) {
                entity.setReturnSlot(-2);
            }

            if (player.getAbilities().creativeMode) {
                entity.pickupType = ThrownScytheEntity.PickupPermission.CREATIVE_ONLY;
            }

            world.spawnEntity(entity);
            world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1f, 1f);

            if (!player.getAbilities().creativeMode) {
                player.setStackInHand(activeHand, ItemStack.EMPTY);
            }
        }

        ci.cancel();
    }
}
