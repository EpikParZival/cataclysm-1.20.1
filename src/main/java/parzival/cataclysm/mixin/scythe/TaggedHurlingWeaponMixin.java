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
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;
import parzival.cataclysm.scythe.network.ScytheRecallNetworking;

import java.util.UUID;

@Mixin(Item.class)
public abstract class TaggedHurlingWeaponMixin {
    @Unique
    private static boolean cataclysm$canHurl(ItemStack stack) {
        return !stack.isEmpty()
                && !ScytheBackSlotHelper.isThrownDisabledStack(stack)
                && stack.isIn(CataclysmScytheTags.HURLING_WEAPONS)
                && EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0;
    }

    @Unique
    private static boolean cataclysm$isDisabledScythe(ItemStack stack) {
        return ScytheBackSlotHelper.isThrownDisabledStack(stack)
                && stack.isIn(CataclysmScytheTags.HURLING_WEAPONS);
    }

    @Unique
    private static int cataclysm$getHurlingLevel(ItemStack stack) {
        return EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack);
    }

    @Unique
    private static ItemStack cataclysm$getUsableHurlingStack(PlayerEntity player, ItemStack handStack) {
        if (cataclysm$canHurl(handStack)) {
            return handStack;
        }

        ItemStack backStack = ScytheBackSlotHelper.getBackWeapon(player);
        if (ScytheBackSlotHelper.isHoldingBackWeapon(player)
                && !ScytheBackSlotHelper.isBackWeaponDisabled(player)
                && cataclysm$canHurl(backStack)) {
            return backStack;
        }

        return ItemStack.EMPTY;
    }

    @Unique
    private static boolean cataclysm$shouldRecallInstead(PlayerEntity player, ItemStack handStack) {
        if (cataclysm$isDisabledScythe(handStack)) {
            return true;
        }

        ItemStack backStack = ScytheBackSlotHelper.getBackWeapon(player);
        return ScytheBackSlotHelper.isHoldingBackWeapon(player)
                && cataclysm$isDisabledScythe(backStack);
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

        if (cataclysm$shouldRecallInstead(user, stack)) {
            if (!world.isClient) {
                ScytheRecallNetworking.recallOwnedScythes(user);
            }
            cir.setReturnValue(TypedActionResult.consume(stack));
            return;
        }

        ItemStack usableStack = cataclysm$getUsableHurlingStack(user, stack);
        if (!usableStack.isEmpty()) {
            user.setCurrentHand(hand);
            cir.setReturnValue(TypedActionResult.consume(stack));
        }
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks, CallbackInfo ci) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }

        ItemStack sourceStack = stack;
        ItemStack backStack = ScytheBackSlotHelper.getBackWeapon(player);
        boolean fromBackSlot = ScytheBackSlotHelper.isHoldingBackWeapon(player)
                && !ScytheBackSlotHelper.isBackWeaponDisabled(player)
                && cataclysm$canHurl(backStack)
                && (stack.isEmpty() || ScytheBackSlotHelper.sameItemAndNbt(backStack, stack));

        if (fromBackSlot) {
            sourceStack = backStack;
        }

        if (!cataclysm$canHurl(sourceStack)) {
            return;
        }

        int useTicks = 72000 - remainingUseTicks;
        if (useTicks < 10) {
            return;
        }

        if (!world.isClient) {
            UUID throwId = UUID.randomUUID();
            ItemStack originalStack = sourceStack;

            if (!player.getAbilities().creativeMode) {
                ScytheBackSlotHelper.markStackThrown(originalStack, throwId);
                if (fromBackSlot) {
                    ScytheBackSlotHelper.disableBackWeapon(player, originalStack);
                } else {
                    Hand activeHand = player.getActiveHand();
                    player.setStackInHand(activeHand, originalStack);
                }
            }

            ItemStack thrownStack = originalStack.copy();
            thrownStack.setCount(1);
            if (!player.getAbilities().creativeMode) {
                ScytheBackSlotHelper.markStackThrown(thrownStack, throwId);
            }

            ThrownScytheEntity entity = new ThrownScytheEntity(world, player, thrownStack);
            int level = cataclysm$getHurlingLevel(originalStack);
            float speed = 2.4F + (0.25F * level);
            entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, speed, 1.0F);

            Hand activeHand = player.getActiveHand();
            if (fromBackSlot) {
                entity.setReturnSlot(ScytheBackSlotHelper.BACK_SLOT_RETURN_SLOT);
            } else if (activeHand == Hand.OFF_HAND) {
                entity.setReturnSlot(-2);
            } else {
                entity.setReturnSlot(player.getInventory().selectedSlot);
            }

            if (player.getAbilities().creativeMode) {
                entity.pickupType = ThrownScytheEntity.PickupPermission.CREATIVE_ONLY;
            }

            world.spawnEntity(entity);
            world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1f, 1f);
        }

        ci.cancel();
    }
}
