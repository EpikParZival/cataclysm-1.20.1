package parzival.cataclysm.morph.illusion;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.Items;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

/**
 * Milk from a cow that isn't a cow.
 *
 * <p>Looks like milk, is named "Milk Bucket", drinks like milk, and does nothing whatsoever — it
 * clears no effects, and no recipe will take it.</p>
 *
 * <p><b>A separate item, not marked-up milk.</b> The obvious approach is an NBT flag on a real
 * {@code minecraft:milk_bucket}, and it fails at the first hurdle: vanilla recipes match on the
 * <em>item</em> and ignore NBT, so faked milk would still craft into cake. Blocking that would mean
 * mixing into recipe matching — reaching into every recipe in the game to special-case one stack.
 * Its own item can't be crafted with because no recipe has ever heard of it, which is the same
 * result for none of the risk. The lang entry deliberately reads "Milk Bucket" so nothing in the
 * tooltip gives it away.</p>
 */
public class FakeMilkBucketItem extends Item {

    public FakeMilkBucketItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return ItemUsage.consumeHeldItem(world, user, hand);
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (user instanceof PlayerEntity player) {
            player.incrementStat(Stats.USED.getOrCreateStat(this));
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
            }
        }

        // Deliberately absent: LivingEntity#clearStatusEffects, which is the entire point of real
        // milk. Drinking this is a swallow and an empty bucket.
        return stack.isEmpty() ? new ItemStack(Items.BUCKET) : stack;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 32;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.DRINK;
    }
}
