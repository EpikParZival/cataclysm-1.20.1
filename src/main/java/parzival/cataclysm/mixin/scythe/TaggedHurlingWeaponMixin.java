package parzival.cataclysm.mixin.scythe;

import com.google.common.collect.Multimap;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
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

import java.util.Collection;
import java.util.UUID;

@Mixin(Item.class)
public abstract class TaggedHurlingWeaponMixin {
    @Unique
    private boolean cataclysm$canHurl(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && !ScytheBackSlotHelper.isThrownDisabledStack(stack)
                && stack.isIn(CataclysmScytheTags.HURLING_WEAPONS)
                && EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0;
    }

    @Unique
    private ItemStack cataclysm$getUsableHurlingStack(PlayerEntity player, Hand hand) {
        ItemStack handStack = player.getStackInHand(hand);
        if (cataclysm$canHurl(handStack)) {
            return handStack;
        }

        if (ScytheBackSlotHelper.isHoldingBackWeapon(player)) {
            ItemStack backStack = ScytheBackSlotHelper.getBackWeapon(player);
            if (cataclysm$canHurl(backStack)) {
                return backStack;
            }
        }

        return ItemStack.EMPTY;
    }

    @Unique
    private boolean cataclysm$shouldRecallInstead(PlayerEntity player, Hand hand) {
        ItemStack handStack = player.getStackInHand(hand);
        if (ScytheBackSlotHelper.isThrownDisabledStack(handStack)) {
            return true;
        }

        return ScytheBackSlotHelper.isHoldingBackWeapon(player) && ScytheBackSlotHelper.isBackWeaponDisabled(player);
    }

    @Inject(method = "getUseAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getHurlingUseAction(ItemStack stack, CallbackInfoReturnable<UseAction> cir) {
        if (cataclysm$canHurl(stack) || ScytheBackSlotHelper.isThrownDisabledStack(stack)) {
            cir.setReturnValue(UseAction.SPEAR);
        }
    }

    @Inject(method = "getMaxUseTime", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getHurlingUseTime(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cataclysm$canHurl(stack) || ScytheBackSlotHelper.isThrownDisabledStack(stack)) {
            cir.setReturnValue(72000);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cataclysm$startHurlOrRecall(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        ItemStack handStack = user.getStackInHand(hand);
        if (cataclysm$shouldRecallInstead(user, hand)) {
            if (!world.isClient) {
                ScytheRecallNetworking.recallOwnedScythes(user);
            }

            user.setCurrentHand(hand);
            cir.setReturnValue(TypedActionResult.consume(handStack));
            return;
        }

        ItemStack usableStack = cataclysm$getUsableHurlingStack(user, hand);
        if (!usableStack.isEmpty()) {
            user.setCurrentHand(hand);
            cir.setReturnValue(TypedActionResult.consume(handStack));
        }
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void cataclysm$throwHurlingWeapon(ItemStack stack, World world, LivingEntity user, int remainingUseTicks, CallbackInfo ci) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }

        Hand activeHand = player.getActiveHand();
        ItemStack sourceStack = cataclysm$getUsableHurlingStack(player, activeHand);
        if (sourceStack.isEmpty()) {
            return;
        }

        int useTicks = this.cataclysm$getUseTicks(sourceStack, remainingUseTicks);
        if (useTicks < 10) {
            return;
        }

        ci.cancel();
        player.clearActiveItem();

        if (world.isClient) {
            return;
        }

        boolean fromBackSlot = ScytheBackSlotHelper.isHoldingSameBackWeapon(player, sourceStack);
        UUID throwId = UUID.randomUUID();
        ItemStack originalStack = sourceStack;

        ScytheBackSlotHelper.markStackThrown(originalStack, throwId);
        if (fromBackSlot) {
            ScytheBackSlotHelper.disableBackWeapon(player, originalStack);
        } else {
            player.setStackInHand(activeHand, originalStack);
        }

        ItemStack thrownStack = originalStack.copy();
        thrownStack.setCount(1);
        ScytheBackSlotHelper.markStackThrown(thrownStack, throwId);

        ThrownScytheEntity entity = new ThrownScytheEntity(world, player, thrownStack);
        entity.setDamage(cataclysm$getThrownScytheDamage(originalStack));
        entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, 2.5F, 1.0F);

        if (fromBackSlot) {
            entity.setReturnSlot(ScytheBackSlotHelper.BACK_SLOT_RETURN_SLOT);
        } else if (activeHand == Hand.OFF_HAND) {
            entity.setReturnSlot(-2);
        } else {
            entity.setReturnSlot(player.getInventory().selectedSlot);
        }

        entity.pickupType = ThrownScytheEntity.PickupPermission.DISALLOWED;
        world.spawnEntity(entity);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1f, 1f);
    }

    @Unique
    private int cataclysm$getUseTicks(ItemStack stack, int remainingUseTicks) {
        return stack.getMaxUseTime() - remainingUseTicks;
    }

    @Unique
    private double cataclysm$getThrownScytheDamage(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 2.0D;
        }

        Multimap<EntityAttribute, EntityAttributeModifier> modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
        Collection<EntityAttributeModifier> damageModifiers = modifiers.get(EntityAttributes.GENERIC_ATTACK_DAMAGE);

        double damage = 1.0D;
        for (EntityAttributeModifier modifier : damageModifiers) {
            if (modifier.getOperation() == EntityAttributeModifier.Operation.ADDITION) {
                damage += modifier.getValue();
            }
        }

        double damageBeforeMultipliers = damage;
        for (EntityAttributeModifier modifier : damageModifiers) {
            if (modifier.getOperation() == EntityAttributeModifier.Operation.MULTIPLY_BASE) {
                damage += damageBeforeMultipliers * modifier.getValue();
            }
        }

        for (EntityAttributeModifier modifier : damageModifiers) {
            if (modifier.getOperation() == EntityAttributeModifier.Operation.MULTIPLY_TOTAL) {
                damage *= 1.0D + modifier.getValue();
            }
        }

        return Math.max(1.0D, damage) + 1.0D;
    }
}
