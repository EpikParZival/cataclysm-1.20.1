package parzival.cataclysm.morph.illusion;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import parzival.cataclysm.index.CataclysmItems;
import parzival.cataclysm.morph.MorphTraits;

/**
 * Letting other people treat a morph like the animal it looks like.
 *
 * <p>Half the fun of wearing a cow is somebody walking up with a bucket, and the disguise only holds
 * if that <em>works</em> — a cow that can't be milked is a person in a cow suit. So the interactions
 * are wired up and, like everything else here, they hand back nothing of value.</p>
 *
 * <p>Runs before {@link parzival.cataclysm.morph.MorphRiding} in registration order and returns
 * {@code SUCCESS} when it handles something, so milking a rideable morph can never also mount it.</p>
 */
public final class MorphInteractions {

    private MorphInteractions() {}

    public static void register() {
        UseEntityCallback.EVENT.register((user, world, hand, target, hitResult) -> {
            if (world.isClient || !(target instanceof ServerPlayerEntity morphed)) {
                return ActionResult.PASS;
            }

            ItemStack held = user.getStackInHand(hand);

            if (held.isOf(Items.BUCKET) && MorphTraits.has(morphed, MorphTraits.Trait.MILKABLE)) {
                return milk(user, hand, held, morphed);
            }

            if (held.isOf(Items.SHEARS) && MorphTraits.has(morphed, MorphTraits.Trait.SHEARABLE)) {
                return shear(user, hand, held, morphed);
            }

            return ActionResult.PASS;
        });
    }

    /**
     * Fills the bucket with something that is not milk.
     *
     * <p>It is a real, drinkable bucket of nothing — see {@link FakeMilkBucketItem}. The person who
     * milked you finds out when they try to cure a poison with it, which is later and funnier than
     * finding out now.</p>
     */
    private static ActionResult milk(PlayerEntity user, Hand hand, ItemStack bucket,
                                     ServerPlayerEntity morphed) {
        user.getWorld().playSoundFromEntity(null, morphed, SoundEvents.ENTITY_COW_MILK,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);

        bucket.decrement(1);
        ItemStack fakeMilk = new ItemStack(CataclysmItems.FAKE_MILK_BUCKET);

        if (bucket.isEmpty()) {
            user.setStackInHand(hand, fakeMilk);
        } else if (!user.getInventory().insertStack(fakeMilk)) {
            user.dropItem(fakeMilk, false);
        }

        return ActionResult.SUCCESS;
    }

    /**
     * Shears the costume. There is no wool.
     *
     * <p>Dropping real wool would make a sheep morph an infinite wool farm, which is the one place a
     * joke turns into an exploit. You get the sound, the shorn look, and nothing in your hands.</p>
     */
    private static ActionResult shear(PlayerEntity user, Hand hand, ItemStack shears,
                                      ServerPlayerEntity morphed) {
        if (MorphWool.isSheared(morphed)) {
            return ActionResult.PASS;
        }

        MorphWool.setSheared(morphed, true);
        user.getWorld().playSoundFromEntity(null, morphed, SoundEvents.ENTITY_SHEEP_SHEAR,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
        shears.damage(1, user, wielder -> wielder.sendToolBreakStatus(hand));

        return ActionResult.SUCCESS;
    }
}
