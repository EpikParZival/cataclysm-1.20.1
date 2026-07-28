package parzival.cataclysm.fix.villager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import parzival.cataclysm.mixin.fix.villager.ItemEntityThrowerAccessor;

import java.util.List;
import java.util.Map;

/**
 * Forces the villager food hand-off that vanilla almost never performs.
 *
 * <h2>Why this exists</h2>
 * <p>Automatic crop farms rely on a farmer harvesting, banking food, then <em>throwing</em> it to
 * another villager — the thrown items are what a collection system actually picks up. In practice
 * that hand-off nearly never fires, and the farmer just accumulates crops forever. Observed in the
 * wild: a farmer holding <b>72 carrots</b> that had thrown nothing.</p>
 *
 * <p>The transfer logic is not the problem. Reading {@code GatherItemsVillagerTask}, every
 * downstream condition passes for a stocked farmer — {@code wantsToStartBreeding()} is literally
 * {@code getAvailableFood() >= 24}, and the profession branch short-circuits on {@code == FARMER},
 * so the receiver's job and hunger are never evaluated at all (employed or unemployed makes no
 * difference). What blocks it is <em>reaching</em> that code: the task only exists in the IDLE and
 * MEET activities, needs an {@code INTERACTION_TARGET} pairing, and needs
 * {@code squaredDistanceTo(target) <= 5.0} — about <b>2.24 blocks</b>. A farmer with a job site
 * lives in WORK, not IDLE, so those conditions rarely line up.</p>
 *
 * <h2>What this does</h2>
 * <p>Bypasses the activity and pairing requirements: on a slow tick, any farmer holding at least
 * {@link #FOOD_THRESHOLD} food throws its surplus at the nearest eligible villager. It never
 * touches the brain, so it cannot fight the AI or leave stale memories behind.</p>
 *
 * <p>Two rules keep it from behaving unlike a real villager:</p>
 * <ul>
 *   <li><b>Range.</b> It only throws inside {@link #THROW_RANGE}. Throwing from across the field
 *       just dropped food short of the target — the toss has to be able to actually cover the gap.</li>
 *   <li><b>Line of sight.</b> {@code canSee} is required, so farmers no longer lob crops through
 *       walls at a villager they cannot see.</li>
 * </ul>
 *
 * <p>The throw is lobbed rather than flat: velocity scales with distance and the arc is solved
 * against item gravity so it lands <em>on</em> the target instead of at their feet.</p>
 *
 * <h2>Adding your own crops</h2>
 * <p>What counts as throwable is the item tag {@value #TAG_PATH} — see
 * {@code data/cataclysm/tags/items/villager_shareable_food.json}. It ships with the vanilla crops
 * listed directly plus the {@code c:} convention crop and food tags, so modded produce is picked up
 * automatically.</p>
 *
 * <p><b>Every modded entry is marked {@code "required": false}</b>, and any you add should be too.
 * A tag that references something absent does not simply skip it — the <em>whole tag</em> fails to
 * load and resolves empty, which would silently switch this feature off with one line in the log.
 * Optional entries are skipped individually instead:</p>
 * <pre>
 * { "replace": false, "values": [
 *     "minecraft:bread",
 *     { "id": "farmersdelight:pie_crust", "required": false },
 *     { "id": "#c:foods/vegetables",      "required": false }
 * ]}
 * </pre>
 *
 * <p>Vanilla crops are listed as plain ids rather than via {@code #c:crops}, because the convention
 * sub-tags for wheat/carrot/potato/beetroot are contributed by a client-only mod in this pack — the
 * umbrella tag resolves much thinner server-side, which is where this code runs.</p>
 *
 * <p>A datapack can override the tag without touching the mod. Each item's weight toward
 * {@link #FOOD_THRESHOLD} is vanilla's value where one exists, otherwise its own hunger value,
 * otherwise 1 — so a modded crop contributes something sensible without needing to be configured.
 * Breadth here is safe: the tag only decides what <em>may</em> be thrown, and a farmer can still
 * only throw what it actually managed to pick up.</p>
 *
 * <p>Deliberately conservative on cost — this mod has already had to unpick per-tick entity scans
 * once. The sweep is driven off online players rather than a global villager iteration, is
 * throttled to {@link #SCAN_INTERVAL_TICKS}, and staggers players across ticks via their differing
 * {@code age}.</p>
 */
public final class VillagerFoodSharing {

    static final String TAG_PATH = "villager_shareable_food";

    /**
     * Radius in which a farmer will forcibly hoover up tagged produce lying on the ground.5
     *
     * <p>Even once {@code canGather} accepts an item, vanilla's
     * {@code WalkToNearestVisibleWantedItemTask} is unreliable about actually collecting it — the
     * crop often sits on the farmland until the villager wanders back over it by chance, or it
     * despawns. This is a short-range backstop, not a replacement for that task.</p>
     */
    private static final double GROUND_PICKUP_RADIUS = 2.5D;

    /** Food points a farmer must hold before it will throw. Matches vanilla's own share threshold. */
    private static final int FOOD_THRESHOLD = 4;

    /**
     * How close the farmer must be to throw. Vanilla's own give only fires inside ~2.24 blocks;
     * this is a little roomier, but still short enough that the toss reliably reaches.
     */
    private static final double THROW_RANGE = 3.5D;

    /** Radius around each online player that is swept for farmers. */
    private static final double PLAYER_SWEEP_RADIUS = 68.0D;

    /** One sweep every this many ticks. Hand-offs are not time-critical. */
    private static final int SCAN_INTERVAL_TICKS = 60;

    /** Per-tick downward acceleration applied to a dropped item, used to solve the arc. */
    private static final double ITEM_GRAVITY = 0.04D;

    /** Weights vanilla uses in {@code VillagerEntity.ITEM_FOOD_VALUES}, kept for parity. */
    private static final Map<Item, Integer> VANILLA_FOOD_VALUES = Map.of(
            Items.BREAD, 4,
            Items.POTATO, 1,
            Items.CARROT, 1,
            Items.BEETROOT, 1
    );

    private static boolean registered = false;

    private VillagerFoodSharing() {
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(VillagerFoodSharing::tick);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            // Player ages differ, so this spreads the sweep across ticks instead of doing
            // every player on the same one.
            if (player.age % SCAN_INTERVAL_TICKS != 0) continue;

            ServerWorld world = player.getServerWorld();
            Box sweep = player.getBoundingBox().expand(PLAYER_SWEEP_RADIUS);

            for (VillagerEntity farmer : world.getEntitiesByClass(
                    VillagerEntity.class, sweep, VillagerFoodSharing::isFarmer)) {
                // Collect first, then share — a farmer that just swept up its harvest can hand it
                // over in the same pass instead of waiting another interval.
                collectGroundProduce(world, farmer);

                // Harvest-in-place / sow empty farmland. Shares this sweep so tending
                // costs a small block scan rather than a second entity query.
                VillagerCropTending.tend(world, farmer);

                if (!isVanillaHandlingIt(farmer) && availableFood(farmer) >= FOOD_THRESHOLD) {
                    shareFrom(world, farmer);
                }
            }
        }
    }

    private static boolean isFarmer(VillagerEntity villager) {
        return villager.isAlive()
                && !villager.isBaby()
                && villager.getVillagerData().getProfession() == VillagerProfession.FARMER;
    }

    /**
     * Sweeps up tagged produce the farmer is standing near.
     *
     * <p>Skips anything the farmer threw itself, so a hand-off cannot be immediately re-collected by
     * its own sender — without that, a farmer next to its target would throw and reclaim the same
     * stack forever and the food would never reach the collection system.</p>
     */
    private static void collectGroundProduce(ServerWorld world, VillagerEntity farmer) {
        Box box = farmer.getBoundingBox().expand(GROUND_PICKUP_RADIUS);

        for (ItemEntity dropped : world.getEntitiesByClass(ItemEntity.class, box,
                item -> item.isAlive()
                        && !item.cannotPickup()
                        && !farmer.getUuid().equals(
                                ((ItemEntityThrowerAccessor) item).cataclysm$getThrower())
                        && VillagerFarmTags.isFarmProduce(item.getStack()))) {

            ItemStack remainder = farmer.getInventory().addStack(dropped.getStack());
            if (remainder.isEmpty()) {
                dropped.discard();
            } else {
                // Inventory filled up mid-transfer; leave the rest on the ground.
                dropped.setStack(remainder);
                return;
            }
        }
    }

    /**
     * True while vanilla's own {@code GatherItemsVillagerTask} is mid-interaction.
     *
     * <p>That task's sole entry condition is an {@code INTERACTION_TARGET} pointing at another
     * villager, so the presence of that memory means the vanilla path is live and will do its own
     * give. Standing down avoids the one real overlap risk of running alongside it: both paths
     * throwing, and the farmer double-giving.</p>
     */
    private static boolean isVanillaHandlingIt(VillagerEntity villager) {
        return villager.getBrain().hasMemoryModule(MemoryModuleType.INTERACTION_TARGET);
    }

    /** Mirrors {@code VillagerEntity.getAvailableFood()}, but over the tag rather than a fixed list. */
    private static int availableFood(VillagerEntity villager) {
        int total = 0;
        for (int slot = 0; slot < villager.getInventory().size(); slot++) {
            ItemStack stack = villager.getInventory().getStack(slot);
            if (isShareable(stack)) {
                total += foodValue(stack) * stack.getCount();
            }
        }
        return total;
    }

    private static boolean isShareable(ItemStack stack) {
        return VillagerFarmTags.isFarmProduce(stack);
    }

    /**
     * Weight one item contributes toward {@link #FOOD_THRESHOLD}: vanilla's value where it has one,
     * otherwise the item's own hunger restoration, otherwise 1. Keeps modded crops sane by default.
     */
    private static int foodValue(ItemStack stack) {
        Integer vanilla = VANILLA_FOOD_VALUES.get(stack.getItem());
        if (vanilla != null) return vanilla;

        FoodComponent food = stack.getItem().getFoodComponent();
        if (food != null) return Math.max(1, food.getHunger());

        return 1;
    }

    private static void shareFrom(ServerWorld world, VillagerEntity farmer) {
        VillagerEntity target = nearestVisibleVillager(world, farmer);
        if (target == null) return;

        ItemStack surplus = takeSurplus(farmer);
        if (surplus.isEmpty()) return;

        throwTo(world, farmer, surplus, target);
    }

    /**
     * Nearest other adult villager that is both within throwing range and actually visible.
     * The line-of-sight check is what stops farmers throwing crops through walls.
     */
    private static VillagerEntity nearestVisibleVillager(ServerWorld world, VillagerEntity farmer) {
        Box box = farmer.getBoundingBox().expand(THROW_RANGE);
        List<VillagerEntity> candidates = world.getEntitiesByClass(
                VillagerEntity.class, box,
                other -> other != farmer && other.isAlive() && !other.isBaby());

        VillagerEntity nearest = null;
        double nearestDist = THROW_RANGE * THROW_RANGE;

        for (VillagerEntity candidate : candidates) {
            double d = farmer.squaredDistanceTo(candidate);
            if (d >= nearestDist) continue;
            if (!farmer.canSee(candidate)) continue;

            nearest = candidate;
            nearestDist = d;
        }
        return nearest;
    }

    /**
     * Removes one stack's worth of surplus, using vanilla's split rule from
     * {@code GatherItemsVillagerTask.give}: hand over half of a more-than-half stack, otherwise
     * whatever sits above the threshold. Keeps the farmer stocked rather than stripping it bare.
     */
    private static ItemStack takeSurplus(VillagerEntity farmer) {
        for (int slot = 0; slot < farmer.getInventory().size(); slot++) {
            ItemStack stack = farmer.getInventory().getStack(slot);
            if (!isShareable(stack)) continue;

            int give;
            if (stack.getCount() > stack.getMaxCount() / 2) {
                give = stack.getCount() / 2;
            } else if (stack.getCount() > FOOD_THRESHOLD) {
                give = stack.getCount() - FOOD_THRESHOLD;
            } else {
                continue;
            }

            if (give <= 0) continue;

            Item item = stack.getItem();
            stack.decrement(give);
            return new ItemStack(item, give);
        }
        return ItemStack.EMPTY;
    }

    /**
     * Lobs the stack so it lands on the target rather than short of it.
     *
     * <p>Vanilla throws at a flat 0.3 regardless of distance, which is fine at its own ~2 block
     * range and drops food on the floor at anything further. Here the horizontal speed scales with
     * the gap and the vertical component is solved against {@link #ITEM_GRAVITY} for the resulting
     * flight time, so the arc actually arrives.</p>
     */
    private static void throwTo(ServerWorld world, VillagerEntity farmer, ItemStack stack, VillagerEntity target) {
        Vec3d origin = new Vec3d(farmer.getX(), farmer.getEyeY() - 0.3D, farmer.getZ());
        Vec3d aim = target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D);
        Vec3d delta = aim.subtract(origin);

        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal < 1.0E-4) {
            // Standing on top of each other: just drop it.
            horizontal = 1.0E-4;
        }

        double speed = MathHelper.clamp(0.22D + horizontal * 0.07D, 0.22D, 0.6D);
        double flightTicks = Math.max(horizontal / speed, 1.0D);
        double vertical = MathHelper.clamp(
                (delta.y + 0.5D * ITEM_GRAVITY * flightTicks * flightTicks) / flightTicks,
                -0.2D, 0.5D);

        ItemEntity item = new ItemEntity(world, origin.x, origin.y, origin.z, stack);
        item.setVelocity(delta.x / horizontal * speed, vertical, delta.z / horizontal * speed);

        // Default delay, so the receiving villager gets its normal window to pick the food up.
        item.setToDefaultPickupDelay();
        // Marks ownership so collectGroundProduce will not let the sender sweep it straight back.
        item.setThrower(farmer.getUuid());
        world.spawnEntity(item);
    }
}
