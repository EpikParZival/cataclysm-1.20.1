package parzival.cataclysm.mixin.hurling;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.index.CataclysmEnchants;
import parzival.cataclysm.hurling.CataclysmHurlingTags;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;
import parzival.cataclysm.hurling.network.HurlingRecallNetworking;

import java.util.UUID;

@Mixin(Item.class)
public abstract class TaggedHurlingWeaponMixin {
    // Aim assist: purely crosshair-based — how far off the crosshair (in
    // degrees of view angle) a target may be to get locked. The cone widens up
    // close (a nearby target fills more of the screen) and the range cap only
    // bounds the entity search; within it, distance never disqualifies.
    private static final double AIM_ASSIST_MAX_ANGLE_DEGREES = 8.0D;
    private static final double AIM_ASSIST_CLOSE_BONUS_DEGREES = 15.0D;
    private static final double AIM_ASSIST_CLOSE_RANGE = 12.0D;
    private static final double AIM_ASSIST_RANGE = 64.0D;

    private boolean cataclysm$canHurl(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && !HurlingBackSlotHelper.isThrownDisabledStack(stack)
                && stack.isIn(CataclysmHurlingTags.HURLING_WEAPONS)
                && EnchantmentHelper.getLevel(CataclysmEnchants.HURLING, stack) > 0;
    }

    private ItemStack cataclysm$getUsableHurlingStack(PlayerEntity player, Hand hand) {
        ItemStack handStack = player.getStackInHand(hand);
        if (cataclysm$canHurl(handStack)) {
            return handStack;
        }

        if (HurlingBackSlotHelper.isHoldingBackWeapon(player)) {
            ItemStack backStack = HurlingBackSlotHelper.getBackWeapon(player);
            if (cataclysm$canHurl(backStack)) {
                return backStack;
            }
        }

        return ItemStack.EMPTY;
    }

    private boolean cataclysm$shouldRecallInstead(PlayerEntity player, Hand hand) {
        ItemStack handStack = player.getStackInHand(hand);
        if (HurlingBackSlotHelper.isThrownDisabledStack(handStack)) {
            return true;
        }

        return HurlingBackSlotHelper.isHoldingBackWeapon(player) && HurlingBackSlotHelper.isBackWeaponDisabled(player);
    }

    @Inject(method = "getUseAction", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getHurlingUseAction(ItemStack stack, CallbackInfoReturnable<UseAction> cir) {
        if (cataclysm$canHurl(stack) || HurlingBackSlotHelper.isThrownDisabledStack(stack)) {
            cir.setReturnValue(UseAction.SPEAR);
        }
    }

    @Inject(method = "getMaxUseTime", at = @At("HEAD"), cancellable = true)
    private void cataclysm$getHurlingUseTime(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (cataclysm$canHurl(stack) || HurlingBackSlotHelper.isThrownDisabledStack(stack)) {
            cir.setReturnValue(72000);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cataclysm$startHurlOrRecall(World world, PlayerEntity user, Hand hand, CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        ItemStack handStack = user.getStackInHand(hand);

        if (cataclysm$shouldRecallInstead(user, hand)) {
            if (!world.isClient) {
                HurlingRecallNetworking.recallOwnedHurledWeapons(user);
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

        // Vanilla cooldowns only gate STARTING a use. Holding right-click
        // through a recall keeps the use active across the weapon's return,
        // which would convert into a throw the moment the button is released
        // — bypassing the fresh post-recall cooldown. Gate the release too.
        if (player.getItemCooldownManager().isCoolingDown(sourceStack.getItem())) {
            return;
        }

        // Scythes throw almost instantly: 1 tick instead of the trident's 10.
        int useTicks = cataclysm$getUseTicks(sourceStack, remainingUseTicks);
        if (useTicks < 1) {
            return;
        }

        ci.cancel();
        player.clearActiveItem();

        if (world.isClient) {
            return;
        }

        boolean fromBackSlot = HurlingBackSlotHelper.isHoldingSameBackWeapon(player, sourceStack);
        UUID throwId = UUID.randomUUID();
        ItemStack originalStack = sourceStack;

        HurlingBackSlotHelper.markStackThrown(originalStack, throwId);

        if (fromBackSlot) {
            HurlingBackSlotHelper.disableBackWeapon(player, originalStack);
        } else {
            player.setStackInHand(activeHand, originalStack);
        }

        ItemStack thrownStack = originalStack.copy();
        thrownStack.setCount(1);
        HurlingBackSlotHelper.markStackThrown(thrownStack, throwId);

        HurledWeaponEntity entity = new HurledWeaponEntity(world, player, thrownStack);
        entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, 2.5F, 1.0F);
        entity.setThrowArm(activeHand == Hand.OFF_HAND ? player.getMainArm().getOpposite() : player.getMainArm());
        entity.setInitialTarget(cataclysm$findAimAssistTarget(player, world));

        if (fromBackSlot) {
            entity.setReturnSlot(HurlingBackSlotHelper.BACK_SLOT_RETURN_SLOT);
        } else if (activeHand == Hand.OFF_HAND) {
            entity.setReturnSlot(-2);
        } else {
            entity.setReturnSlot(player.getInventory().selectedSlot);
        }

        entity.pickupType = HurledWeaponEntity.PickupPermission.DISALLOWED;
        world.spawnEntity(entity);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    private int cataclysm$getUseTicks(ItemStack stack, int remainingUseTicks) {
        return stack.getMaxUseTime() - remainingUseTicks;
    }

    /**
     * Screen-space aim assist: picks the entity whose position is angularly
     * closest to the crosshair — "how far from the crosshair it looks on
     * screen" is exactly the angle off the look direction. The target's
     * apparent size is subtracted first, so close or wide targets are more
     * forgiving than a distant sliver, and only targets the thrower can
     * actually see (line of sight) qualify. Players count 25% closer than
     * mobs; dropped items rank well below anything living, so aiming into a
     * fight never fetches litter instead of hitting the mob.
     */
    private Entity cataclysm$findAimAssistTarget(PlayerEntity player, World world) {
        Vec3d start = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0F);

        Entity best = null;
        double bestScore = 1.0D;
        Box searchBox = player.getBoundingBox().stretch(look.multiply(AIM_ASSIST_RANGE)).expand(8.0D);
        for (Entity candidate : world.getOtherEntities(player, searchBox,
                c -> c.isAlive() && !c.isSpectator()
                        && (c instanceof LivingEntity || c instanceof ItemEntity))) {
            Vec3d toTarget = candidate.getBoundingBox().getCenter().subtract(start);
            double distance = toTarget.length();
            if (distance < 0.001D || distance > AIM_ASSIST_RANGE) continue;

            double angle = Math.toDegrees(Math.acos(MathHelper.clamp(
                    toTarget.multiply(1.0D / distance).dotProduct(look), -1.0D, 1.0D)));
            double apparentRadius = Math.toDegrees(Math.atan((candidate.getWidth() * 0.5D + 0.25D) / distance));
            double offAngle = Math.max(0.0D, angle - apparentRadius);
            if (candidate instanceof PlayerEntity) offAngle *= 0.75D;
            if (candidate instanceof ItemEntity) offAngle *= 3.0D;

            // The allowed cone widens as the target gets closer; comparing the
            // normalized score keeps near and far candidates ranked fairly.
            double maxAngle = AIM_ASSIST_MAX_ANGLE_DEGREES + AIM_ASSIST_CLOSE_BONUS_DEGREES
                    * MathHelper.clamp((AIM_ASSIST_CLOSE_RANGE - distance) / AIM_ASSIST_CLOSE_RANGE, 0.0D, 1.0D);
            double score = offAngle / maxAngle;

            if (score >= bestScore) continue;
            if (!cataclysm$hasThrowLineOfSight(world, player, start, candidate)) continue;

            bestScore = score;
            best = candidate;
        }
        return best;
    }

    private boolean cataclysm$hasThrowLineOfSight(World world, PlayerEntity player, Vec3d start, Entity target) {
        return world.raycast(new RaycastContext(
                start,
                target.getBoundingBox().getCenter(),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                player
        )).getType() == HitResult.Type.MISS;
    }
}
