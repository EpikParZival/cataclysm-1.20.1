package parzival.cataclysm.mixin.scythe;

import com.google.common.collect.Multimap;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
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
    private boolean cataclysm$canHurl(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && !ScytheBackSlotHelper.isThrownDisabledStack(stack)
                && stack.isIn(CataclysmScytheTags.HURLING_WEAPONS)
                && EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0;
    }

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

        int useTicks = cataclysm$getUseTicks(sourceStack, remainingUseTicks);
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

        double thrownDamage = cataclysm$getThrownScytheDamage(originalStack);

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
        entity.setDamage(thrownDamage);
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
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    private int cataclysm$getUseTicks(ItemStack stack, int remainingUseTicks) {
        return stack.getMaxUseTime() - remainingUseTicks;
    }

    private double cataclysm$getThrownScytheDamage(ItemStack stack) {
        double damage = 0.0D;
        Multimap<EntityAttribute, EntityAttributeModifier> modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);

        for (EntityAttribute attribute : modifiers.keySet()) {
            if (cataclysm$isDamageAttribute(attribute)) {
                damage += cataclysm$getAttributeDamage(attribute, modifiers);
            }
        }

        damage += EnchantmentHelper.getAttackDamage(stack, EntityGroup.DEFAULT);
        return Math.max(1.0D, damage + 1.0D);
    }

    private boolean cataclysm$isDamageAttribute(EntityAttribute attribute) {
        if (attribute == EntityAttributes.GENERIC_ATTACK_DAMAGE) {
            return true;
        }

        Identifier id = Registries.ATTRIBUTE.getId(attribute);
        if (id == null) {
            return false;
        }

        String path = id.getPath();
        return path.equals("attack_damage")
                || path.endsWith(".attack_damage")
                || path.endsWith("_attack_damage")
                || path.contains("attack_damage")
                || path.endsWith(".damage")
                || path.endsWith("_damage");
    }

    private double cataclysm$getAttributeDamage(EntityAttribute attribute, Multimap<EntityAttribute, EntityAttributeModifier> modifiers) {
        double base = attribute == EntityAttributes.GENERIC_ATTACK_DAMAGE ? 1.0D : 0.0D;
        double damage = base;
        double multiplyBase = 0.0D;
        double multiplyTotal = 1.0D;

        for (EntityAttributeModifier modifier : modifiers.get(attribute)) {
            switch (modifier.getOperation()) {
                case ADDITION -> damage += modifier.getValue();
                case MULTIPLY_BASE -> multiplyBase += modifier.getValue();
                case MULTIPLY_TOTAL -> multiplyTotal *= 1.0D + modifier.getValue();
            }
        }

        damage += base * multiplyBase;
        damage *= multiplyTotal;
        return Math.max(0.0D, damage);
    }
}
