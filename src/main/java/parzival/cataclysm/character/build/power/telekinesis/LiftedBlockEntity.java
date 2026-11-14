package parzival.cataclysm.character.build.power.telekinesis;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.combat.Combo;
import parzival.cataclysm.combat.kinetic.Kinetics;

/**
 * A block out of the world, moving as a thing of its own: lifted by telekinesis ({@link Telekinesis}) and held where
 * its lifter looks, weightless; or let go of, thrown, or knocked out of a wall (debris, {@link #debris}), falling.
 *
 * <ul>
 *   <li><b>Thrown into anything living</b>, fast: it strikes them (kinetic, as hard as it was going and as hard as the
 *       block is), throws them on and slows.</li>
 *   <li><b>Into a wall</b>, hard: the wall dents, or gives, as it does for a body ({@link Kinetics#terrain}); the block
 *       bounces off what still stands (glass shatters).</li>
 *   <li><b>On the ground</b> it grinds to a stop rather than sliding on (2026-10-23: "they like to glide over the
 *       ground"), a heavy thing: a bounce if it fell hard, then it stops, turns upright and goes back into the world
 *       as the block it was, square in the grid, where it lies (or its drops, if nothing can be put there).</li>
 *   <li><b>Interactive</b>: punched, it is knocked away the way it was punched; a bolt flown into it knocks it on and
 *       fills it with power, a stun blast hangs it in the air ({@link Telekinesis#boltStruck}); the push and
 *       explosions throw it.</li>
 * </ul>
 *
 * <p>Drawn as its block, lit as entities are (not with the terrain's shading of the place it is passing, which put
 * the world's shadows on it), turning as it tumbles ({@link #pitch}, {@link #roll}, the client's own).</p>
 */
public class LiftedBlockEntity extends Entity {

    private static final TrackedData<Optional<BlockState>> STATE = DataTracker.registerData(LiftedBlockEntity.class,
            TrackedDataHandlerRegistry.OPTIONAL_BLOCK_STATE);
    private static final TrackedData<Boolean> HELD = DataTracker.registerData(LiftedBlockEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> SUSPENDED = DataTracker.registerData(LiftedBlockEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> COLOUR = DataTracker.registerData(LiftedBlockEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final double GRAVITY = 0.04D;
    private static final double AIR_DRAG = 0.98D;
    /** On the ground: what is left of its slide each tick. */
    private static final double GROUND_FRICTION = 0.5D;
    /** Off a wall it struck, and off the ground it fell onto hard: how much comes back. */
    private static final double WALL_BOUNCE = 0.3D;
    private static final double GROUND_BOUNCE = 0.28D;
    /** Ticks at rest on the ground before it is the block again. */
    private static final int REST_TICKS = 8;

    /** Who threw it last; how long it has been flying; whom it has struck lately, and when; how long it has lain still. */
    @Nullable
    private UUID thrower;
    private int flying;
    private int resting;
    private final Map<UUID, Integer> struck = new HashMap<>();
    /** Debris: whatever broke it out, flying through beside it, not struck by it its first second. */
    @Nullable
    private UUID spared;

    /** The client's: how it is turned (degrees about x and z) now and last tick, and how fast it is turning. */
    public float pitch;
    public float roll;
    public float prevPitch;
    public float prevRoll;
    private float spinPitch;
    private float spinRoll;

    public LiftedBlockEntity(EntityType<? extends LiftedBlockEntity> type, World world) {
        super(type, world);
    }

    /** {@code state}, taken out of the world at {@code pos} by {@code by} and held, in their colour. */
    static LiftedBlockEntity lift(ServerWorld world, BlockPos pos, BlockState state, ServerPlayerEntity by, int colour) {
        LiftedBlockEntity lifted = new LiftedBlockEntity(TelekinesisEntities.LIFTED_BLOCK, world);
        lifted.setPosition(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        lifted.dataTracker.set(STATE, Optional.of(state));
        lifted.dataTracker.set(HELD, true);
        lifted.dataTracker.set(COLOUR, colour);
        lifted.thrower = by.getUuid();
        world.removeBlock(pos, false);
        world.spawnEntity(lifted);
        return lifted;
    }

    /**
     * {@code state}, knocked out of a wall at {@code pos} (already gone from it) and flying on at {@code velocity}
     * (2026-10-23: broken through, the blocks "become those physics blocks" rather than dropping): a block of its
     * own, tumbling, to land and lie where it comes to rest. Credited to {@code by}; it does not strike {@code
     * spared} (whatever broke it out, flying through beside it) on its way.
     */
    public static void debris(ServerWorld world, BlockPos pos, BlockState state, Vec3d velocity, @Nullable Entity by,
                              @Nullable Entity spared) {
        LiftedBlockEntity debris = new LiftedBlockEntity(TelekinesisEntities.LIFTED_BLOCK, world);
        debris.setPosition(pos.getX() + 0.5D, pos.getY() + 0.01D, pos.getZ() + 0.5D);
        debris.dataTracker.set(STATE, Optional.of(state));
        debris.dataTracker.set(HELD, false);
        debris.dataTracker.set(COLOUR, by instanceof LivingEntity living ? Sorcery.paletteOf(living).primary() : 0xB48CFF);
        debris.thrower = by != null ? by.getUuid() : null;
        debris.setVelocity(velocity);
        if (spared != null) debris.spared = spared.getUuid();
        world.spawnEntity(debris);
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(STATE, Optional.of(Blocks.STONE.getDefaultState()));
        dataTracker.startTracking(HELD, false);
        dataTracker.startTracking(SUSPENDED, false);
        dataTracker.startTracking(COLOUR, 0xB48CFF);
    }

    public BlockState blockState() {
        return dataTracker.get(STATE).orElse(Blocks.STONE.getDefaultState());
    }

    public boolean held() {
        return dataTracker.get(HELD);
    }

    /** Held, or hung in the air: weightless either way. */
    public boolean floating() {
        return dataTracker.get(HELD) || dataTracker.get(SUSPENDED);
    }

    public int colour() {
        return dataTracker.get(COLOUR);
    }

    /** Taken hold of (by telekinesis, {@code by}), or let go of. */
    void hold(boolean held, @Nullable ServerPlayerEntity by) {
        dataTracker.set(HELD, held);
        if (by != null) {
            thrower = by.getUuid();
            dataTracker.set(COLOUR, Sorcery.paletteOf(by).primary());
        }
        flying = 0;
        resting = 0;
    }

    /** Hung in the air by a stun blast ({@link Telekinesis}), or let fall again. */
    void suspend(boolean suspended) {
        dataTracker.set(SUSPENDED, suspended);
        resting = 0;
    }

    /** Knocked: {@code push} added to how it is going, credited to {@code by} (or whoever had it). */
    public void knock(Vec3d push, @Nullable Entity by) {
        setVelocity(getVelocity().add(push));
        velocityModified = true;
        if (by != null) thrower = by.getUuid();
        flying = 0;
        resting = 0;
    }

    // -------------------------------------------------------------------------
    // Moving
    // -------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        boolean floating = floating();
        if (!floating && !hasNoGravity()) setVelocity(getVelocity().add(0.0D, -GRAVITY, 0.0D));
        Vec3d before = getVelocity();
        move(MovementType.SELF, before);
        // Whatever it was stopped by took that much of its way (the axes it struck are nothing now).
        Vec3d stopped = getVelocity();
        boolean through = false;
        if (getWorld() instanceof ServerWorld world) through = physics(world, before, stopped, floating);
        if (isRemoved()) return;
        if (!floating && !through) setVelocity(bounce(before, stopped));
        if (getWorld().isClient()) turn(floating);
    }

    /** Off what it struck, and on the ground or in the air, how it goes on. */
    private Vec3d bounce(Vec3d before, Vec3d stopped) {
        double x = stopped.x;
        double y = stopped.y;
        double z = stopped.z;
        if (horizontalCollision) {
            if (Math.abs(before.x) > 0.08D && Math.abs(stopped.x) < 1.0E-6D) x = -before.x * WALL_BOUNCE;
            if (Math.abs(before.z) > 0.08D && Math.abs(stopped.z) < 1.0E-6D) z = -before.z * WALL_BOUNCE;
        }
        if (verticalCollision) {
            if (before.y < -0.3D) y = -before.y * GROUND_BOUNCE;
            else if (before.y > 0.1D) y = -before.y * 0.2D;
        }
        if (isOnGround() && y <= 0.05D) {
            // A heavy thing: it grinds to a stop rather than sliding on.
            x *= GROUND_FRICTION;
            z *= GROUND_FRICTION;
            if (Math.abs(x) < 0.01D) x = 0.0D;
            if (Math.abs(z) < 0.01D) z = 0.0D;
        } else {
            x *= AIR_DRAG;
            y *= AIR_DRAG;
            z *= AIR_DRAG;
        }
        return new Vec3d(x, y, z);
    }

    /**
     * The client's own tumble: in the air it turns as fast as it goes, end over end along its way, each its own
     * way; held, it steadies; at rest, it turns back upright, so it lies as the block it will be.
     */
    private void turn(boolean floating) {
        prevPitch = pitch;
        prevRoll = roll;
        Vec3d velocity = getVelocity();
        double speed = velocity.length();
        boolean settling = floating ? speed < 0.3D : isOnGround() && velocity.horizontalLengthSquared() < 0.01D;
        if (settling) {
            spinPitch *= 0.5F;
            spinRoll *= 0.5F;
            float ease = floating ? 0.08F : 0.35F;
            pitch += MathHelper.wrapDegrees(-pitch) * ease;
            roll += MathHelper.wrapDegrees(-roll) * ease;
        } else {
            float tumble = (getId() & 1) == 0 ? 1.0F : -1.0F;
            float wantPitch = (float) MathHelper.clamp(velocity.z * 32.0D + tumble * speed * 8.0D, -40.0D, 40.0D);
            float wantRoll = (float) MathHelper.clamp(-velocity.x * 32.0D + tumble * speed * 5.0D, -40.0D, 40.0D);
            spinPitch += (wantPitch - spinPitch) * 0.25F;
            spinRoll += (wantRoll - spinRoll) * 0.25F;
        }
        pitch += spinPitch;
        roll += spinRoll;
        // Kept within a turn, both ends together, so it never jumps between them.
        if (Math.abs(pitch) > 360.0F) {
            float whole = 360.0F * (int) (pitch / 360.0F);
            pitch -= whole;
            prevPitch -= whole;
        }
        if (Math.abs(roll) > 360.0F) {
            float whole = 360.0F * (int) (roll / 360.0F);
            roll -= whole;
            prevRoll -= whole;
        }
    }

    /**
     * On the server: what it struck, and whether it is done. True if it went on through a wall (so it does not
     * bounce off one that is no longer there).
     */
    private boolean physics(ServerWorld world, Vec3d before, Vec3d stopped, boolean floating) {
        double speed = before.length();
        Entity by = thrower != null ? world.getEntity(thrower) : null;

        // Anything living it is going fast into: struck, once in a while each (held, its holder's swing strikes instead).
        if (!held() && speed >= Telekinesis.config().blockHitSpeed) {
            for (LivingEntity hit : world.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(0.15D),
                    entity -> entity.isAlive() && !entity.isSpectator() && entity != by)) {
                if (age < 20 && hit.getUuid().equals(spared)) continue;
                Integer last = struck.get(hit.getUuid());
                if (last != null && age - last < 10) continue;
                struck.put(hit.getUuid(), age);
                strike(world, hit, before, speed, by);
            }
        }
        if (floating) {
            resting = 0;
            return false;
        }
        flying++;

        boolean through = false;
        if (horizontalCollision || verticalCollision) {
            Vec3d lost = before.subtract(stopped);
            double hard = lost.length();
            BlockState state = blockState();
            if (hard >= Kinetics.config().dentSpeed) {
                Vec3d normal = lost.normalize().negate();
                if (state.getSoundGroup() == BlockSoundGroup.GLASS && hard >= Telekinesis.config().shatterSpeed) {
                    // Glass gives first.
                    world.syncWorldEvent(2001, getBlockPos(), Block.getRawIdFromState(state));
                    discard();
                    return false;
                }
                Vec3d was = getVelocity();
                Kinetics.terrain(world, this, normal, hard, by);
                through = !getVelocity().equals(was);
                world.playSound(null, getX(), getY(), getZ(), state.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 1.0F, 0.7F);
                Telekinesis.impacted(this);
            } else if (hard > 0.15D) {
                world.playSound(null, getX(), getY(), getZ(), state.getSoundGroup().getHitSound(), SoundCategory.BLOCKS,
                        (float) Math.min(1.0D, hard * 1.5D), 0.8F);
                if (verticalCollision && before.y < -0.3D) {
                    world.playSound(null, getX(), getY(), getZ(), state.getSoundGroup().getFallSound(), SoundCategory.BLOCKS, 0.8F, 0.7F);
                }
            }
        }

        // Come to rest: the block again, square in the grid.
        Vec3d velocity = getVelocity();
        boolean still = isOnGround() && velocity.horizontalLengthSquared() < 0.004D && Math.abs(velocity.y) < 0.1D;
        resting = still ? resting + 1 : 0;
        if (resting >= REST_TICKS || flying > 600) settle(world);
        return through;
    }

    /**
     * {@code hit} struck by it at {@code speed}: hurt (kinetic) as hard as it was going and as hard as the block is,
     * thrown on along it, and it slows; a link of the thrower's chain; and if it was filled with power, it goes off.
     */
    private void strike(ServerWorld world, LivingEntity hit, Vec3d velocity, double speed, @Nullable Entity by) {
        Telekinesis.Config config = Telekinesis.config();
        BlockState state = blockState();
        float hardness = MathHelper.clamp(state.getHardness(world, getBlockPos()), 0.3F, 6.0F);
        float hurt = (float) ((speed - config.blockHitSpeed * 0.5D) * (config.blockHitDamage + hardness));
        Combo.Chain chain = by instanceof ServerPlayerEntity player ? Combo.chainOf(player) : null;
        if (chain != null) hurt *= Combo.multiplier(chain, Combo.most(chain));
        boolean landed = hit.damage(Kinetics.source(world, by), Math.max(1.0F, hurt));
        Vec3d push = velocity.multiply(0.6D).add(0.0D, 0.2D, 0.0D);
        hit.setVelocity(push);
        hit.velocityModified = true;
        Kinetics.launched(hit, by, true);
        setVelocity(getVelocity().multiply(0.45D));
        world.playSound(null, getX(), getY(), getZ(), state.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 1.0F, 0.7F);
        world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1.0F, 0.8F);
        if (landed && by instanceof ServerPlayerEntity player && chain != null && Combo.link(chain, Sorcery.MOVE_TK_CRASH, hit)) {
            Combo.told(player, chain, Combo.CHAIN_LINK, Sorcery.MOVE_TK_CRASH, hurt);
        }
        Telekinesis.impacted(this);
    }

    /**
     * Come to rest: the block it was, where it lies, if it fits there (or just above), and nobody stands in the way;
     * else, in the end, what it drops.
     */
    private void settle(ServerWorld world) {
        BlockState state = blockState();
        BlockPos at = BlockPos.ofFloored(getX(), getY() + 0.2D, getZ());
        for (BlockPos pos : new BlockPos[] {at, at.up()}) {
            if (!world.getBlockState(pos).isReplaceable() || !state.canPlaceAt(world, pos)) continue;
            if (!world.getEntitiesByClass(LivingEntity.class, new Box(pos), LivingEntity::isAlive).isEmpty()) {
                // Someone in the way: wait for them to move, a while.
                if (flying <= 600) return;
                continue;
            }
            world.setBlockState(pos, state, Block.NOTIFY_ALL);
            world.playSound(null, pos, state.getSoundGroup().getPlaceSound(), SoundCategory.BLOCKS, 1.0F, 0.8F);
            discard();
            return;
        }
        Block.dropStacks(state, world, at);
        discard();
    }

    /** Punched: knocked away the way it was punched, harder the harder the punch. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient() || isRemoved() || isInvulnerableTo(source) || held()) return false;
        Entity by = source.getAttacker();
        Vec3d way;
        if (by instanceof LivingEntity living && source.getSource() == living) {
            way = living.getRotationVec(1.0F);
        } else if (source.getPosition() != null) {
            way = getBoundingBox().getCenter().subtract(source.getPosition()).normalize();
        } else {
            return false;
        }
        double strength = MathHelper.clamp(0.35D + amount * 0.1D, 0.35D, 1.6D);
        knock(way.multiply(strength).add(0.0D, 0.2D, 0.0D), by);
        BlockState state = blockState();
        getWorld().playSound(null, getX(), getY(), getZ(), state.getSoundGroup().getHitSound(), SoundCategory.BLOCKS, 1.0F, 0.8F);
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS, 0.6F, 1.1F);
        return true;
    }

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("BlockState")) {
            dataTracker.set(STATE, Optional.of(NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), nbt.getCompound("BlockState"))));
        }
        dataTracker.set(COLOUR, nbt.getInt("Colour"));
        // Read back from a save, nobody holds it and nothing hangs it up: it falls.
        dataTracker.set(HELD, false);
        dataTracker.set(SUSPENDED, false);
        if (nbt.containsUuid("Thrower")) thrower = nbt.getUuid("Thrower");
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.put("BlockState", NbtHelper.fromBlockState(blockState()));
        nbt.putInt("Colour", colour());
        if (thrower != null) nbt.putUuid("Thrower", thrower);
    }
}
