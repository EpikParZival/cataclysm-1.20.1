package parzival.cataclysm.character.type.mackenzie.item;

import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Chain-lightning rod. While held it electrocutes <b>every tick</b> — the arc grabs
 * whatever the player is aiming at, then jumps outward to nearby living things,
 * losing power with each hop.
 *
 * <p>The chain is rebuilt each tick from world state, deterministically, so the
 * client can rebuild the same one for rendering ({@code BloodsparkLightningRenderer})
 * without any per-tick networking. The server remains the only thing that deals
 * damage.</p>
 */
public class BloodsparkRodItem extends Item {

    /** Damage type registered in {@code data/cataclysm/damage_type/bloodspark.json}. */
    public static final RegistryKey<DamageType> BLOODSPARK_DAMAGE =
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier("cataclysm", "bloodspark"));

    private static final String HEAT_KEY = "BloodsparkHeat";

    /** Ticks of continuous fire before the rod overheats. */
    private static final int MAX_HEAT = 80;
    private static final int HEAT_PER_TICK = 1;
    /** Heat bleeds off this fast once you stop firing. */
    private static final int HEAT_DECAY_PER_TICK = 1;
    /** Hotbar cooldown once it overheats. */
    private static final int OVERHEAT_COOLDOWN_TICKS = 200;

    private static final int MAX_USE_TIME = 72000;

    private static final double MAX_RANGE = 16.0D;
    /** How far the arc can jump from one victim to the next. */
    private static final double CHAIN_RADIUS = 6.0D;
    /** Primary target plus jumps. */
    private static final int MAX_TARGETS = 4;

    /** Flat, every tick, to everything on the chain — 20 damage/second of contact. */
    private static final float DAMAGE_PER_TICK = 1.0F;
    /** Fraction of the victim's armour the arc simply ignores. */
    private static final float ARMOUR_IGNORED = 0.5F;

    public BloodsparkRodItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.getItemCooldownManager().isCoolingDown(this)) {
            return TypedActionResult.fail(stack);
        }

        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }

        // Rebuilt every tick, on both sides: the server damages down the chain, the
        // client renders the same chain (BloodsparkLightningRenderer), so the arc
        // you see is the arc that is hurting things.
        List<LivingEntity> chain = buildChain(world, player);

        if (!world.isClient && !chain.isEmpty()) {
            electrocute(world, player, chain);

            if (player.age % 3 == 0) {
                LivingEntity primary = chain.get(0);
                world.playSound(null, primary.getX(), primary.getY(), primary.getZ(),
                        SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, player.getSoundCategory(),
                        0.18F, 1.8F + (world.random.nextFloat() * 0.15F));
            }
        }

        // Heat climbs while firing; hitting the ceiling drops the rod into the real
        // hotbar cooldown rather than draining a durability bar.
        int heat = getHeat(stack) + HEAT_PER_TICK;
        if (heat >= MAX_HEAT) {
            setHeat(stack, 0);
            player.getItemCooldownManager().set(this, OVERHEAT_COOLDOWN_TICKS);

            if (!world.isClient) {
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, player.getSoundCategory(), 1.0F, 0.7F);
            }

            player.stopUsingItem();
            return;
        }

        setHeat(stack, heat);
    }

    /**
     * Damage every target on the chain, this tick.
     *
     * <p>The damage type bypasses armour outright (it's tagged
     * {@code minecraft:bypasses_armor}), so half the victim's armour is applied here
     * by hand — that's what "ignores half your armour" means in practice. Knockback
     * is undone afterwards: being electrocuted should root you, not punt you.</p>
     */
    private static void electrocute(World world, PlayerEntity player, List<LivingEntity> chain) {
        DamageSource source = new DamageSource(
                world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(BLOODSPARK_DAMAGE), player);

        for (LivingEntity target : chain) {
            float armour = target.getArmor() * (1.0F - ARMOUR_IGNORED);
            float toughness = (float) target.getAttributeValue(EntityAttributes.GENERIC_ARMOR_TOUGHNESS)
                    * (1.0F - ARMOUR_IGNORED);
            float damage = DamageUtil.getDamageLeft(DAMAGE_PER_TICK, armour, toughness);

            // Clearing the invulnerability window is what makes this read as being
            // electrocuted rather than hit once a second. The damage CALL stays
            // authoritative, though: the original subtracted health by hand whenever
            // damage() returned false, which bypassed armour, resistances and the
            // magic-immunity god powers entirely.
            Vec3d velocity = target.getVelocity();
            target.timeUntilRegen = 0;
            target.damage(source, damage);

            // Put them back where the hit found them, so they judder in place
            // instead of being shoved around by an invisible force.
            target.setVelocity(velocity);
            target.velocityModified = true;
        }
    }

    /** Aimed target first, then repeatedly hop to the nearest unhit neighbour. */
    public static List<LivingEntity> buildChain(World world, PlayerEntity user) {
        List<LivingEntity> chain = new ArrayList<>(MAX_TARGETS);

        LivingEntity primary = findTarget(world, user, 1.0F);
        if (primary == null) {
            return chain;
        }

        Set<LivingEntity> visited = new HashSet<>();
        chain.add(primary);
        visited.add(primary);

        LivingEntity current = primary;
        while (chain.size() < MAX_TARGETS) {
            LivingEntity next = findChainJump(world, user, current, visited);
            if (next == null) break;
            chain.add(next);
            visited.add(next);
            current = next;
        }
        return chain;
    }

    private static LivingEntity findChainJump(World world, PlayerEntity user, LivingEntity from,
                                             Set<LivingEntity> visited) {
        Box searchBox = from.getBoundingBox().expand(CHAIN_RADIUS);
        double radiusSq = CHAIN_RADIUS * CHAIN_RADIUS;

        LivingEntity best = null;
        double bestDistanceSq = Double.MAX_VALUE;

        for (Entity entity : world.getOtherEntities(from, searchBox, candidate ->
                candidate instanceof LivingEntity living
                        && living.isAlive()
                        && !living.isSpectator()
                        && living != user)) {

            LivingEntity living = (LivingEntity) entity;
            if (visited.contains(living)) continue;

            double distanceSq = from.squaredDistanceTo(living);
            if (distanceSq > radiusSq || distanceSq >= bestDistanceSq) continue;

            bestDistanceSq = distanceSq;
            best = living;
        }
        return best;
    }


    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, world, entity, slot, selected);

        if (!(entity instanceof PlayerEntity player)) {
            return;
        }

        boolean activelyUsingThis = player.isUsingItem() && player.getActiveItem() == stack;
        if (!activelyUsingThis) {
            int heat = getHeat(stack);
            if (heat > 0) {
                setHeat(stack, heat - HEAT_DECAY_PER_TICK);
            }
        }
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return MAX_USE_TIME;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    // No durability bar: the overheat state is shown by the vanilla hotbar cooldown
    // sweep instead (see the ItemCooldownManager call in usageTick).

    public static int getHeat(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(HEAT_KEY)) {
            return 0;
        }
        return MathHelper.clamp(nbt.getInt(HEAT_KEY), 0, MAX_HEAT);
    }

    private static void setHeat(ItemStack stack, int heat) {
        stack.getOrCreateNbt().putInt(HEAT_KEY, MathHelper.clamp(heat, 0, MAX_HEAT));
    }

    private static LivingEntity findTarget(World world, PlayerEntity user, float tickDelta) {
        Vec3d start = user.getCameraPosVec(tickDelta);
        Vec3d look = user.getRotationVec(tickDelta);
        Vec3d maxEnd = start.add(look.multiply(MAX_RANGE));

        BlockHitResult blockHit = world.raycast(new RaycastContext(
                start, maxEnd, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, user));

        Vec3d end = blockHit.getType() == HitResult.Type.MISS ? maxEnd : blockHit.getPos();
        Box searchBox = user.getBoundingBox().stretch(look.multiply(MAX_RANGE)).expand(1.5D);

        LivingEntity bestTarget = null;
        double bestDistanceSq = Double.MAX_VALUE;

        for (Entity entity : world.getOtherEntities(user, searchBox, candidate ->
                candidate instanceof LivingEntity living && living.isAlive() && !living.isSpectator())) {

            Optional<Vec3d> hit = entity.getBoundingBox().expand(0.35D).raycast(start, end);
            if (hit.isEmpty()) continue;

            double distanceSq = start.squaredDistanceTo(hit.get());
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                bestTarget = (LivingEntity) entity;
            }
        }
        return bestTarget;
    }

    /** Where the arc leaves the rod. Public so the renderer draws from the same point. */
    public static Vec3d getBeamStart(PlayerEntity user, float tickDelta) {
        return user.getCameraPosVec(tickDelta).add(user.getRotationVec(tickDelta).multiply(0.55D));
    }

    /** Where the arc lands on a victim. Public for the renderer. */
    public static Vec3d getBeamEnd(LivingEntity target, float tickDelta) {
        double x = MathHelper.lerp(tickDelta, target.prevX, target.getX());
        double y = MathHelper.lerp(tickDelta, target.prevY, target.getY()) + (target.getHeight() * 0.55D);
        double z = MathHelper.lerp(tickDelta, target.prevZ, target.getZ());
        return new Vec3d(x, y, z);
    }
}
