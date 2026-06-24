package parzival.cataclysm.mixin.loyalty;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.TridentItem;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.loyalty.LoyaltySlotReturnHelper;

import java.util.UUID;

@Mixin(TridentItem.class)
public abstract class LoyaltyThrowingItemMixin extends Item {
    private LoyaltyThrowingItemMixin(Settings settings) {
        super(settings);
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cataclysm$recallThrownLoyaltyPlaceholder(
            World world,
            PlayerEntity user,
            Hand hand,
            CallbackInfoReturnable<TypedActionResult<ItemStack>> cir
    ) {
        ItemStack stack = user.getStackInHand(hand);
        if (!LoyaltySlotReturnHelper.isThrownPlaceholder(stack)) {
            return;
        }

        if (LoyaltySlotReturnHelper.isThrownPlaceholderReturning(stack)) {
            cir.setReturnValue(TypedActionResult.fail(stack));
            return;
        }

        boolean requestedReturn = world.isClient || LoyaltySlotReturnHelper.requestImmediateReturn(world, user, stack);
        cir.setReturnValue(requestedReturn ? TypedActionResult.success(stack, world.isClient) : TypedActionResult.fail(stack));
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$throwLoyaltyItemFromOriginalSlot(
            ItemStack stack,
            World world,
            LivingEntity user,
            int remainingUseTicks,
            CallbackInfo ci
    ) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }
        if (!LoyaltySlotReturnHelper.shouldUseSlotReturn(stack)) {
            return;
        }

        int useTicks = this.getMaxUseTime(stack) - remainingUseTicks;
        if (useTicks < 10) {
            return;
        }

        int riptideLevel = EnchantmentHelper.getRiptide(stack);
        if (riptideLevel > 0) {
            return;
        }

        ci.cancel();

        Hand activeHand = player.getActiveHand();
        boolean fromBackSlot = LoyaltySlotReturnHelper.isHoldingSameBackWeapon(player, stack);
        int returnSlot = fromBackSlot
                ? LoyaltySlotReturnHelper.BACK_SLOT_RETURN_SLOT
                : activeHand == Hand.OFF_HAND
                ? LoyaltySlotReturnHelper.OFF_HAND_RETURN_SLOT
                : player.getInventory().selectedSlot;

        stack.damage(1, player, brokenPlayer -> brokenPlayer.sendToolBreakStatus(activeHand));

        if (world.isClient) {
            return;
        }

        UUID throwId = UUID.randomUUID();
        ItemStack projectileStack = stack.copy();
        projectileStack.setCount(1);
        LoyaltySlotReturnHelper.markProjectileStack(projectileStack, throwId, returnSlot);

        if (fromBackSlot) {
            LoyaltySlotReturnHelper.markBackWeaponThrown(player, stack, throwId);
        } else {
            LoyaltySlotReturnHelper.markThrownPlaceholder(stack, throwId, returnSlot);
            if (activeHand == Hand.OFF_HAND) {
                player.setStackInHand(Hand.OFF_HAND, stack);
            } else {
                player.getInventory().setStack(player.getInventory().selectedSlot, stack);
            }
        }

        TridentEntity tridentEntity = new TridentEntity(world, player, projectileStack);
        tridentEntity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, 2.5F, 1.0F);
        tridentEntity.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        world.spawnEntity(tridentEntity);

        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1.0F, 1.0F);
        player.incrementStat(Stats.USED.getOrCreateStat(this));
    }
}
