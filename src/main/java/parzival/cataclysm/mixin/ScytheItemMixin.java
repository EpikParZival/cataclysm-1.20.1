package parzival.cataclysm.mixin;

import dev.doctor4t.arsenal.item.ScytheItem;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.UseAction;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.entity.ThrownScytheEntity;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.index.CataclysmEnchants;

@Mixin(ScytheItem.class)
public abstract class ScytheItemMixin {

    public UseAction getUseAction(ItemStack stack) {
        if (EnchantmentHelper.getLevel(CataclysmEnchants.THROW, stack) > 0) {
            return UseAction.SPEAR;
        }
        return UseAction.NONE;
    }

    @Unique
    public int getMaxUseTime(ItemStack stack) {
        if (EnchantmentHelper.getLevel(CataclysmEnchants.THROW, stack) > 0) {
            return 72000;
        }
        return 0;
    }

    /**
     * @author Parzival
     * @reason CumShot
     */
    @Overwrite
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (EnchantmentHelper.getLevel(CataclysmEnchants.THROW, stack) > 0) {
            user.setCurrentHand(hand);
            return TypedActionResult.consume(stack);
        }
        return TypedActionResult.pass(stack);
    }

    @Unique
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!(user instanceof PlayerEntity player)) return;

        if (EnchantmentHelper.getLevel(CataclysmEnchants.THROW, stack) > 0) {
            int useTicks = getMaxUseTime(stack) - remainingUseTicks;
            if (useTicks < 10) return;

            if (!world.isClient) {
                ThrownScytheEntity entity = new ThrownScytheEntity(CataclysmEntities.THROWN_SCYTHE, player, stack.copy(), world);
                entity.setVelocity(player, player.getPitch(), player.getYaw(), 0.0F, 2.5F, 1.0F);

                if (player.getAbilities().creativeMode) {
                    entity.pickupType = ThrownScytheEntity.PickupPermission.CREATIVE_ONLY;
                }

                world.spawnEntity(entity);
                world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 1f, 1f);

                if (!player.getAbilities().creativeMode) {
                    player.setStackInHand(player.getActiveHand(), ItemStack.EMPTY); // safe clear
                }
            }
        }
    }
}
