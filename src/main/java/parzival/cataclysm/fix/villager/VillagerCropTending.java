package parzival.cataclysm.fix.villager;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import parzival.cataclysm.mixin.fix.villager.CropBlockAccessor;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets villagers tend modded crops, by harvesting in place rather than breaking and replanting.
 *
 * <h2>Why harvest-in-place</h2>
 * <p>Vanilla's {@code FarmerVillagerTask} breaks a mature crop and then replants from a
 * <em>hardcoded</em> seed if-chain — wheat_seeds, potato, carrot, beetroot_seeds and the two 1.20
 * additions. There is no hook and no tag, so a modded crop can never be replanted by it, and a
 * farmer that breaks one just leaves bare farmland behind.</p>
 *
 * <p>Right-click style harvesting sidesteps that entirely: collect the drops and reset the crop to
 * age 0, leaving the plant standing. Nothing needs replanting, so the hardcoded seed table stops
 * mattering, and it works for any {@link CropBlock} — including modded ones — without knowing
 * anything about the mod.</p>
 *
 * <h2>How a crop is recognised</h2>
 * <p>The driving tag is an <em>item</em> tag, but crops are blocks, so there is no direct lookup.
 * Rather than maintain a block→item mapping, this rolls the crop's own loot and asks whether any of
 * it is in {@link VillagerFarmTags#FARM_PRODUCE}. That is both the check and the payload — the same
 * roll produces the items handed to the farmer — and it stays correct for modded crops whose drops
 * are decided by their own loot table.</p>
 *
 * <p>One seed is withheld, matching what a right-click harvest does: the plant survives, so the
 * replacement seed should not also be paid out.</p>
 *
 * <h2>Planting</h2>
 * <p>Harvesting keeps existing rows going; planting is only needed to fill genuinely empty farmland.
 * If the farmer is carrying a tagged item that is a {@link BlockItem} whose block is a
 * {@code CropBlock} — which is how vanilla and most modded seeds are built — it gets placed. Vanilla
 * seeds are untouched here and keep being planted by the vanilla task as normal.</p>
 *
 * <p><b>To let villagers plant a modded crop, put its seed item in the tag.</b> Harvesting only needs
 * the produce tagged; planting needs the seed.</p>
 *
 * <p>Runs at most one action per villager per pass, off the shared farmer sweep, so it costs one
 * small block scan rather than a second entity query.</p>
 */
public final class VillagerCropTending {

    /**
     * Normal reach, in blocks. Kept to roughly arm's length so a farmer has to actually walk to a
     * plot rather than clearing everything around itself from a standstill.
     */
    private static final int TEND_RADIUS = 2;

    /**
     * Reach allowed for crops standing in water, e.g. Farmer's Delight rice.
     *
     * <p>Villagers will not path into water, so a rice paddy is unreachable by walking no matter how
     * long they try. Rather than leave it unharvestable, water crops get a longer arm so the farmer
     * can work them from the bank.</p>
     */
    private static final int WATER_TEND_RADIUS = 4;

    /**
     * Whether farmers may sow bare farmland.
     *
     * <p>Off, because sowing is what puts the <em>wrong</em> crop in a plot: the farmer places
     * whatever tagged seed it happens to be carrying, so a gap where a tomato stood comes back as an
     * onion. With breaking disabled as well, crops are never destroyed in the first place, so bare
     * farmland only exists where a player made it and there is nothing to repair.</p>
     *
     * <p>Set true to let farmers fill empty plots again.</p>
     */
    private static final boolean SOW_EMPTY_FARMLAND = false;

    /** Vertical reach, enough to cover a step up or down between plots. */
    private static final int TEND_HEIGHT = 1;

    private VillagerCropTending() {
    }

    /**
     * Performs at most one tending action: harvest a mature tagged crop, else plant on empty
     * farmland. Harvest is tried first so a full field keeps producing before anything is sown.
     */
    public static void tend(ServerWorld world, VillagerEntity farmer) {
        BlockPos origin = farmer.getBlockPos();

        for (BlockPos pos : BlockPos.iterate(
                origin.add(-WATER_TEND_RADIUS, -TEND_HEIGHT, -WATER_TEND_RADIUS),
                origin.add(WATER_TEND_RADIUS, TEND_HEIGHT, WATER_TEND_RADIUS))) {
            if (withinReach(world, origin, pos) && canReach(world, farmer, pos) && tryHarvest(world, farmer, pos.toImmutable())) return;
        }

        if (!SOW_EMPTY_FARMLAND) return;

        for (BlockPos pos : BlockPos.iterate(
                origin.add(-TEND_RADIUS, -TEND_HEIGHT, -TEND_RADIUS),
                origin.add(TEND_RADIUS, TEND_HEIGHT, TEND_RADIUS))) {
            if (canReach(world, farmer, pos) && tryPlant(world, farmer, pos.toImmutable())) return;
        }
    }

    private static boolean tryHarvest(ServerWorld world, VillagerEntity farmer, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop)) return false;
        if (!crop.isMature(state)) return false;

        List<ItemStack> drops = new ArrayList<>(Block.getDroppedStacks(state, world, pos, null));
        if (drops.stream().noneMatch(VillagerFarmTags::isFarmProduce)) return false;

        // The plant stays standing, so do not also pay out the seed that would have replanted it —
        // unless the seed IS the whole yield. Farmer's Delight rice panicles are the case that
        // matters: their seed item is the rice they drop, so withholding it unconditionally left
        // nothing to harvest and the crop was skipped entirely.
        if (totalCount(drops) > 1) {
            withholdOneSeed(drops, ((CropBlockAccessor) crop).cataclysm$getSeedsItem().asItem());
        }
        if (drops.isEmpty()) return false;

        // Reset age on the STATE, not via withAge() — that rebuilds from the default state and
        // drops every other property, which destroyed Farm & Charm's BIG/GIANT lettuce and onion.
        world.setBlockState(pos,
                state.with(((CropBlockAccessor) crop).cataclysm$getAgeProperty(), 0),
                Block.NOTIFY_LISTENERS);

        for (ItemStack drop : drops) {
            ItemStack remainder = farmer.getInventory().addStack(drop);
            if (!remainder.isEmpty()) {
                // No room left — the ground sweep or a collection system can take it from here.
                Block.dropStack(world, pos, remainder);
            }
        }

        world.playSound(null, pos, SoundEvents.BLOCK_CROP_BREAK, SoundCategory.BLOCKS, 0.6F, 1.0F);
        return true;
    }


    /** Distance gate: arm's length normally, longer for crops standing in water. */
    private static boolean withinReach(ServerWorld world, BlockPos origin, BlockPos pos) {
        double distSq = origin.getSquaredDistance(pos);
        if (distSq <= TEND_RADIUS * TEND_RADIUS) return true;

        return isWaterCrop(world, pos) && distSq <= WATER_TEND_RADIUS * WATER_TEND_RADIUS;
    }

    private static boolean isWaterCrop(ServerWorld world, BlockPos pos) {
        return !world.getFluidState(pos).isEmpty() || !world.getFluidState(pos.down()).isEmpty();
    }

    private static int totalCount(List<ItemStack> stacks) {
        int total = 0;
        for (ItemStack stack : stacks) total += stack.getCount();
        return total;
    }

    /**
     * Rejects blocks the villager could not plausibly reach — through a wall, a floor, or across a
     * channel. The tending box is a plain cube, so without this a farmer three blocks away on the
     * far side of stone would still harvest, which reads as crops resetting on their own with no
     * villager anywhere near them.
     *
     * <p>Crops have no collision, so the ray is tested for anything solid landing <em>before</em>
     * the target rather than for hitting the crop itself.</p>
     */
    private static boolean canReach(ServerWorld world, VillagerEntity farmer, BlockPos pos) {
        Vec3d eye = farmer.getEyePos();
        Vec3d target = Vec3d.ofCenter(pos);

        BlockHitResult hit = world.raycast(new RaycastContext(
                eye, target, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, farmer));

        if (hit.getType() == HitResult.Type.MISS) return true;
        if (hit.getBlockPos().equals(pos)) return true;

        // Something solid was hit: only blocking if it sits between the villager and the crop.
        return hit.getPos().squaredDistanceTo(eye) + 0.25D >= target.squaredDistanceTo(eye);
    }

    private static void withholdOneSeed(List<ItemStack> drops, Item seed) {
        for (ItemStack drop : drops) {
            if (!drop.isOf(seed)) continue;

            drop.decrement(1);
            if (drop.isEmpty()) drops.remove(drop);
            return;
        }
    }

    private static boolean tryPlant(ServerWorld world, VillagerEntity farmer, BlockPos pos) {
        if (!world.getBlockState(pos).isAir()) return false;
        if (!world.getBlockState(pos.down()).isOf(Blocks.FARMLAND)) return false;

        for (int slot = 0; slot < farmer.getInventory().size(); slot++) {
            ItemStack stack = farmer.getInventory().getStack(slot);
            if (!VillagerFarmTags.isFarmProduce(stack)) continue;
            if (!(stack.getItem() instanceof BlockItem seedItem)) continue;
            if (!(seedItem.getBlock() instanceof CropBlock)) continue;

            BlockState sown = seedItem.getBlock().getDefaultState();
            if (!sown.canPlaceAt(world, pos)) continue;

            world.setBlockState(pos, sown, Block.NOTIFY_LISTENERS);
            stack.decrement(1);
            world.playSound(null, pos, SoundEvents.ITEM_CROP_PLANT, SoundCategory.BLOCKS, 0.6F, 1.0F);
            return true;
        }
        return false;
    }
}
