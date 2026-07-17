package parzival.cataclysm.hurling.entity;

import com.google.common.collect.Multimap;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.hurling.CataclysmHurlingTags;
import parzival.cataclysm.hurling.PinnedHurledWeaponAccess;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;
import parzival.cataclysm.hurling.HurlingPinnedPlayerPersistence;
import parzival.cataclysm.hurling.HurlingPinning;
import parzival.cataclysm.hurling.config.HurlingConfig;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class HurledWeaponEntity extends PersistentProjectileEntity implements PinnedHurledWeaponAccess {
    private static final TrackedData<ItemStack> RENDER_STACK = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<Boolean> PINNED = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> STUCK_FACE = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> STUCK_YAW = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_PITCH = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_ROLL = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> RENDER_STATE = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> PINNED_ENTITY_ID = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> ANCHOR_X = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Y = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Z = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_YAW = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_PITCH = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_ROLL = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> BANK_ROLL = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_X = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_Y = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_Z = DataTracker.registerData(HurledWeaponEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final int RENDER_STATE_FLYING = 0;
    private static final int RENDER_STATE_STUCK = 1;
    private static final int RENDER_STATE_PINNED = 2;
    private static final int RENDER_STATE_RETURNING = 3;

    private static final int MAX_PIN_RANGE = 10;
    private static final double MAX_PIN_DISTANCE_SQUARED = 49.0D;
    private static final double MIN_DIRECTION_DOT = 0.15D;
    /** Targets at or below this height (crawling / sprint-swimming pose) get pinned flat to the ground. */
    private static final double GROUND_PIN_MAX_HEIGHT = 1.0D;

    // Boomerang flight: how aggressively the scythe curves and homes.
    private static final float MAX_TURN_DEGREES_PER_TICK = 25.0F;
    private static final float TERMINAL_TURN_DEGREES_PER_TICK = 40.0F;
    private static final double CLOSE_TURN_RANGE = 8.0D;
    private static final float MAX_CURVE_OFFSET_DEGREES = 40.0F;
    private static final double CURVE_CONVERGE_DISTANCE = 3.0D;
    private static final double TURN_EASING = 0.45D;

    // Boomerang loop: how far the scythe flies out before swinging back, and
    // how strongly it planes upward on the way out (a real boomerang rises
    // above the throw line instead of drooping).
    private static final double BOOMERANG_RANGE = 20.0D;
    private static final int BOOMERANG_MAX_OUTBOUND_TICKS = 30;
    private static final double BOOMERANG_CATCH_DISTANCE = 2.5D;
    private static final double BOOMERANG_CLIMB_SLOPE_PER_TICK = 0.04D;
    private static final int BOOMERANG_CLIMB_TICKS = 12;
    private static final float FREE_CURVE_DEGREES_PER_TICK = 3.0F;
    /** Step toward the real teardrop: the outbound turn tightens to this by the end of the leg. */
    private static final float FREE_CURVE_TIGHTENED_DEGREES = 8.0F;
    /** The return leg turns at most this fast — gentler than enemy homing, so the loop stays wide and smooth. */
    private static final float RETURN_TURN_DEGREES_PER_TICK = 15.0F;
    /** Near the catch the return turn eases up to this, so the scythe can physically converge instead of orbiting. */
    private static final float RETURN_CATCH_TURN_DEGREES = 35.0F;
    private static final double RETURN_CATCH_RANGE = 5.0D;
    /** Gravity sag on the return leg: blocks of dip per block of distance, capped. */
    private static final double RETURN_SAG_PER_BLOCK = 0.08D;
    private static final double RETURN_SAG_MAX = 1.2D;
    /** Lay-over: the bank deepens across the top of the loop, up to this angle, fading out over the fade ticks. */
    private static final float LAY_OVER_MAX_BANK_DEGREES = 50.0F;
    private static final float LAY_OVER_BOOST = 0.45F;
    private static final int LAY_OVER_FADE_TICKS = 15;
    /** Hover-back: inside this distance the return eases speed down to the floor, floating into the catch. */
    private static final double HOVER_BACK_DISTANCE = 8.0D;
    private static final double HOVER_BACK_MIN_SPEED = 1.25D;
    private static final double HOVER_BACK_BLEED = 0.95D;
    /** Drift turn at the flip: air resistance scrubs speed into the apex, then it accelerates back out. */
    private static final int DRIFT_SCRUB_TICKS = 8;
    private static final double DRIFT_SCRUB = 0.93D;
    private static final double DRIFT_MIN_SPEED = 1.3D;
    private static final int DRIFT_EXIT_TICKS = 18;
    private static final double DRIFT_EXIT_ACCEL = 1.05D;
    private static final double DRIFT_EXIT_SPEED = 2.0D;
    private static final double CATCH_POSE_DISTANCE = 10.0D;

    /** Spin angle (degrees around the flight axis) the recall settles onto — the flat, handle-first pose. */
    private static final float RECALL_REST_SPIN_DEGREES = 0.0F;

    // Recall: eases out of the current flight before accelerating home, flies
    // a slight curve, and recoils off entities it passes through. A scythe
    // stuck in a block auto-recalls after ~1s (like Loyalty), the in-flight
    // failsafe only fires after ~20s so it never interrupts a throw, and a
    // recall delivery locks throwing (not melee) for 10s.
    private static final int RECALL_BRAKE_TICKS = 6;
    private static final double RECALL_BRAKE_FACTOR = 0.65D;
    private static final float RECALL_CURVE_MAX_DEGREES = 15.0F;
    private static final int RECALL_RECOIL_TICKS = 4;
    private static final int STUCK_AUTO_RECALL_TICKS = 20;
    private static final int FLIGHT_FAILSAFE_RECALL_TICKS = 400;
    /** Throw lockout after a recall: long if this throw pinned someone, short otherwise. */
    private static final int POST_PIN_THROW_COOLDOWN_TICKS = 200;
    private static final int POST_RECALL_THROW_COOLDOWN_TICKS = 40;
    /** Speed kept when the weapon enters water — a one-off 20% penalty, not per-tick drag. */
    private static final double WATER_SPEED_FACTOR = 0.8D;
    /** Strength/Weakness shift the escape: this many jumps at level I... */
    private static final int ESCAPE_EFFECT_BASE_JUMPS = 10;
    /** ...and this many more for each level beyond the first. */
    private static final int ESCAPE_EFFECT_JUMPS_PER_EXTRA_LEVEL = 5;
    /** Items and XP within this radius of the flying weapon are scooped up and carried home. */
    private static final double PICKUP_RADIUS = 1.0D;
    /** After a kill, its drops are vacuumed from the corpse's position for this long (they spawn a tick later). */
    private static final int DROP_CAPTURE_TICKS = 40;
    private static final double DROP_CAPTURE_RADIUS = 2.5D;
    private static final float MAX_BANK_DEGREES = 35.0F;
    private static final double MIN_HOMING_SPEED = 1.2D;
    /** Inside this range, homing switches to direct pursuit: no curve offset, no lead, hard braking on overshoot. */
    private static final double CLOSE_QUARTERS_RANGE = 6.0D;
    /** Lead prediction ignores target movement above this per-tick speed (knockback spikes would fling the aim). */
    private static final double MAX_LEAD_PER_TICK = 0.35D;

    private ItemStack stack = ItemStack.EMPTY;
    private UUID ownerUuid;
    private float spin;

    private boolean inGround = false;
    private BlockPos stuckPos;

    private boolean recalling = false;
    private int recallDelay = 0;
    private int ticksInAir = 0;
    private int recallRenderTicks = 0;

    private final List<LivingEntity> pinnedEntities = new ArrayList<>();
    private final List<UUID> pinnedEntityUuids = new ArrayList<>();
    private final Map<UUID, Integer> pinnedEscapeJumps = new HashMap<>();
    private final Map<UUID, Integer> escapeInputTicks = new HashMap<>();
    private double weaponLoosenDistance = 0.0D;
    private int breakFreeJitterTicksRemaining = 0;
    private Vec3d pinnedEntityPosition = Vec3d.ZERO;
    private int pinnedWallHeight = 2;
    private double pinnedHeightFraction = 1.0D;

    /** -1 curves right (right-hand throw), +1 curves left (left-hand throw), 0 legacy/straight. */
    private int curveDirection = 0;
    private boolean boomerangReturning = false;
    private int boomerangReturnTicks = 0;
    private boolean catchArmRaised = false;
    private int consecutiveDeflects = 0;
    private int lastDeflectAge = -10;
    private int recallRecoilTicks = 0;
    private boolean pinnedSomethingThisThrow = false;
    private final Set<UUID> recallHitEntities = new java.util.HashSet<>();
    /** Target the aim assist picked at throw time — tracked from any distance. */
    private UUID lockedTargetUuid;
    private float clientBankRoll;
    private float prevClientBankRoll;
    // Client-side network smoothing: per-tick position corrections during the
    // curved flight would otherwise snap the scythe sideways at every sharp
    // steering change (turnaround, terminal homing, post-kill flip).
    private double packetTargetX;
    private double packetTargetY;
    private double packetTargetZ;
    private boolean hasPacketTarget = false;
    /** Client-side: remaining spin momentum that winds down during a recall. */
    private float returnSpinVelocity;
    /** Client-side: last tick's recall spin, so the renderer can interpolate the settle too. */
    private float prevReturnSpin;
    private boolean wasTouchingWater = false;

    /** Items and experience the weapon scooped up in flight, handed over on delivery. */
    private final List<ItemStack> carriedStacks = new ArrayList<>();
    private int carriedExperience = 0;
    private Vec3d dropCaptureSite;
    private int dropCaptureTicks = 0;

    private int returnHotbarSlot = -1;

    public HurledWeaponEntity(EntityType<? extends HurledWeaponEntity> type, World world) {
        super(type, world);
        this.pickupType = PickupPermission.DISALLOWED;
    }

    public HurledWeaponEntity(EntityType<? extends HurledWeaponEntity> type, LivingEntity owner, ItemStack stack, World world) {
        super(type, owner, world);
        this.pickupType = PickupPermission.DISALLOWED;
        this.ownerUuid = owner.getUuid();
        if (owner instanceof PlayerEntity player) {
            this.returnHotbarSlot = player.getInventory().selectedSlot;
        }
        setThrownStack(stack);
    }

    public HurledWeaponEntity(World world, LivingEntity owner, ItemStack stack) {
        this(CataclysmEntities.HURLED_WEAPON, owner, stack, world);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(RENDER_STACK, ItemStack.EMPTY);
        this.dataTracker.startTracking(PINNED, false);
        this.dataTracker.startTracking(STUCK_FACE, Direction.UP.getId());
        this.dataTracker.startTracking(STUCK_YAW, 0f);
        this.dataTracker.startTracking(STUCK_PITCH, 0f);
        this.dataTracker.startTracking(STUCK_ROLL, 0f);
        this.dataTracker.startTracking(RENDER_STATE, RENDER_STATE_FLYING);
        this.dataTracker.startTracking(PINNED_ENTITY_ID, -1);
        this.dataTracker.startTracking(ANCHOR_X, 0.0F);
        this.dataTracker.startTracking(ANCHOR_Y, 0.0F);
        this.dataTracker.startTracking(ANCHOR_Z, 0.0F);
        this.dataTracker.startTracking(RETURN_START_YAW, 0.0F);
        this.dataTracker.startTracking(RETURN_START_PITCH, 0.0F);
        this.dataTracker.startTracking(RETURN_START_ROLL, 0.0F);
        this.dataTracker.startTracking(BANK_ROLL, 0.0F);
        this.dataTracker.startTracking(PINNED_POS_X, 0.0F);
        this.dataTracker.startTracking(PINNED_POS_Y, 0.0F);
        this.dataTracker.startTracking(PINNED_POS_Z, 0.0F);
    }

    private void setSyncedPinnedPosition(Vec3d position) {
        this.dataTracker.set(PINNED_POS_X, (float) position.x);
        this.dataTracker.set(PINNED_POS_Y, (float) position.y);
        this.dataTracker.set(PINNED_POS_Z, (float) position.z);
    }

    /** Pin position synced to clients so the pinned player's own client freezes at the wall, not where they stood. */
    public Vec3d getClientPinnedEntityPosition() {
        Vec3d position = new Vec3d(this.dataTracker.get(PINNED_POS_X), this.dataTracker.get(PINNED_POS_Y), this.dataTracker.get(PINNED_POS_Z));
        return position.equals(Vec3d.ZERO) ? null : position;
    }

    /** Sets which way the scythe curves, from the arm it was thrown with: right hand curves right, left hand curves left. */
    public void setThrowArm(Arm arm) {
        // rotateY with a positive angle veers left, so the right arm gets -1.
        this.curveDirection = arm == Arm.LEFT ? 1 : -1;
    }

    /** Locks homing onto the aim-assisted target, tracked regardless of distance. */
    public void setInitialTarget(Entity target) {
        if (target != null && target.isAlive()) {
            this.lockedTargetUuid = target.getUuid();
        }
    }

    private void setThrownStack(ItemStack thrownStack) {
        ItemStack copy = thrownStack.copy();
        copy.setCount(1);
        this.stack = copy;
        this.dataTracker.set(RENDER_STACK, copy);

        // Compute damage from an unmarked copy: thrown-disabled stacks report no
        // attribute modifiers (DisabledHurledWeaponItemStackMixin), which would
        // otherwise reduce the damage to 1 whenever the stack is already marked
        // (e.g. when reloading the entity from NBT).
        ItemStack unmarked = copy.copy();
        HurlingBackSlotHelper.clearThrownMarker(unmarked);
        this.setDamage(getAttackDamageFromStack(unmarked));
    }

    public ItemStack getStack() {
        ItemStack tracked = this.dataTracker.get(RENDER_STACK);
        return tracked == null ? ItemStack.EMPTY : tracked;
    }

    @Override
    protected ItemStack asItemStack() {
        ItemStack current = getStack();
        return current.isEmpty() ? stack.copy() : current.copy();
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        if (recalling) return;
        // Server-authoritative: the client would otherwise predict sticks the
        // server rejects; synced render state drives the stuck visuals.
        if (getWorld().isClient) return;

        // Foliage never stops the weapon — it cuts straight through.
        if (isPassThrough(getWorld().getBlockState(hit.getBlockPos()))) return;

        // While hunting a locked target or flying home, the scythe never
        // buries into blocks — it glances off and keeps flying. Pinning is
        // unaffected: pins happen through entity hits, not block hits.
        if (lockedTargetUuid != null || boomerangReturning) {
            deflectOffBlock(hit);
            return;
        }

        super.onBlockHit(hit);

        this.inGround = true;
        this.stuckPos = hit.getBlockPos();
        this.pickupType = PickupPermission.DISALLOWED;
        Direction face = hit.getSide();

        Vec3d wallNormal = Vec3d.of(face.getVector()).normalize();
        Vec3d impact = hit.getPos().add(wallNormal.multiply(-0.05D));
        setAnchoredPosition(impact);

        float yaw = getYaw();
        float pitch = switch (face) {
            case UP -> 90f;
            case DOWN -> -90f;
            default -> getPitch();
        };

        setStuckData(face, yaw, pitch, 0f);
        setRenderState(RENDER_STATE_STUCK);
        freezeInPlace();

        recallDelay = STUCK_AUTO_RECALL_TICKS;
        ticksInAir = 0;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        if (recalling) return;
        // Server-authoritative, like onBlockHit: on the client damage() is a
        // no-op, so the client would run its own phantom pin/bounce with local
        // data and fight the server's synced result.
        if (getWorld().isClient) return;

        Entity target = hit.getEntity();
        Entity owner = getOwner();
        if (!(target instanceof LivingEntity livingTarget)) return;

        livingTarget.damage(getDamageSources().thrown(this, owner), (float) this.getDamage());

        if (!livingTarget.isAlive()) {
            // Clean kill: slash through and swing home immediately instead
            // of drifting on along the rest of the outbound arc.
            lockedTargetUuid = null;
            boomerangReturning = true;

            // Carry a mob's spoils home. A player's death pile is left where
            // it falls: looting corpses is not the weapon's job.
            if (!(livingTarget instanceof PlayerEntity)) {
                dropCaptureSite = livingTarget.getBoundingBox().getCenter();
                dropCaptureTicks = DROP_CAPTURE_TICKS;
            }
            return;
        }

        if (!attemptPin(livingTarget)) {
            // The blade only slashes THROUGH kills. A survivor stops it:
            // recoil off the body and fly straight back to the thrower (the
            // recall brake eats the bounce, then it accelerates home).
            lockedTargetUuid = null;
            recallHitEntities.add(livingTarget.getUuid());

            Vec3d bounce = getVelocity().multiply(-0.35D);
            setVelocity(new Vec3d(bounce.x, Math.max(bounce.y, 0.12D), bounce.z));
            velocityDirty = true;
            startRecall();
        }
    }

    /**
     * Vanilla latches its own inGround flag when a projectile's position ends
     * up inside a block's collision box without ever calling onBlockHit, so
     * the deflection logic never runs and the scythe hangs there "flying",
     * spinning in the dirt. During no-stick flight it pops it back out and keeps
     * going; on a free outbound throw it converts it into a proper stick.
     */
    private void handleSilentGroundLatch() {
        if (!super.inGround) return;
        super.inGround = false;

        // Vanilla latches on leaves too (they have a collision shape), which
        // would plant the weapon in a treetop — cut through instead.
        if (isPassThrough(getWorld().getBlockState(getBlockPos()))) return;

        if (lockedTargetUuid != null || boomerangReturning) {
            consecutiveDeflects = age - lastDeflectAge <= 2 ? consecutiveDeflects + 1 : 1;
            lastDeflectAge = age;
            if (consecutiveDeflects > 12) {
                startRecall();
                return;
            }

            setPosition(getX(), getY() + 0.25D, getZ());
            Vec3d velocity = getVelocity();
            setVelocity(new Vec3d(velocity.x, Math.max(velocity.y, 0.08D), velocity.z));
            velocityDirty = true;
            return;
        }

        // Free outbound flight: land it as a normal stick instead.
        this.inGround = true;
        this.stuckPos = getBlockPos();
        setAnchoredPosition(getPos());
        setStuckData(Direction.UP, getYaw(), 90.0F, 0.0F);
        setRenderState(RENDER_STATE_STUCK);
        freezeInPlace();
        recallDelay = STUCK_AUTO_RECALL_TICKS;
        ticksInAir = 0;
    }

    /**
     * Blocks the weapon cuts through instead of hitting: foliage and other
     * soft, non-structural blocks. Driven by the
     * {@code cataclysm:hurling_pass_through} block tag so it stays editable.
     */
    private boolean isPassThrough(BlockState state) {
        return state.isIn(CataclysmHurlingTags.HURLING_PASS_THROUGH);
    }

    /**
     * Vanilla's water drag ({@link #getDragInWater()}, 0.6 for arrows) is
     * overridden to air-like below, so instead the weapon takes a single 20%
     * hit on entry and then keeps flying at that pace while submerged.
     */
    private void applyWaterEntrySlowdown() {
        boolean touchingWater = isTouchingWater();
        if (touchingWater && !wasTouchingWater) {
            setVelocity(getVelocity().multiply(WATER_SPEED_FACTOR));
            velocityDirty = true;
        }
        wasTouchingWater = touchingWater;
    }

    @Override
    protected float getDragInWater() {
        // Vanilla 0.6 bleeds ~40% of the speed every tick — the weapon stopped
        // dead a block into any pond. Match the in-air drag instead; the 20%
        // water penalty is applied once on entry.
        return 0.99F;
    }

    /** Glances the weapon off a block face, keeping most of its pace. */
    private void deflectOffBlock(BlockHitResult hit) {
        // Wedged in a crease between two faces, deflections can ping-pong
        // forever with the scythe spinning in place, bail home instead.
        consecutiveDeflects = age - lastDeflectAge <= 2 ? consecutiveDeflects + 1 : 1;
        lastDeflectAge = age;
        if (consecutiveDeflects > 12) {
            startRecall();
            return;
        }

        Vec3d velocity = getVelocity();
        double speed = velocity.length();
        if (speed < 1.0E-4D) return;

        Vec3d normal = Vec3d.of(hit.getSide().getVector());
        Vec3d slide = velocity.subtract(normal.multiply(velocity.dotProduct(normal)));
        if (slide.lengthSquared() < 1.0E-6D) {
            // Dead-on hit: ease straight back off the face, gently.
            slide = normal.multiply(speed * 0.25D);
        }

        Vec3d newVelocity = slide.normalize().multiply(Math.max(0.8D, speed * 0.9D)).add(normal.multiply(0.05D));
        // Skim off ground faces with a small hop so rising terrain doesn't grind.
        if (normal.y > 0.5D && newVelocity.y < 0.06D) {
            newVelocity = new Vec3d(newVelocity.x, 0.06D, newVelocity.z);
        }

        setVelocity(newVelocity);
        velocityDirty = true;
        // Step off the face so the same surface isn't re-hit next tick.
        setPosition(getX() + normal.x * 0.1D, getY() + normal.y * 0.1D, getZ() + normal.z * 0.1D);
    }

    private void freezeInPlace() {
        if (this.inGround && !recalling) {
            setVelocity(Vec3d.ZERO);
            velocityDirty = true;
            setNoGravity(true);
            setNoClip(true);
            setYaw(getStuckYaw());
            setPitch(getStuckPitch());
            prevYaw = getStuckYaw();
            prevPitch = getStuckPitch();
            prevX = getX();
            prevY = getY();
            prevZ = getZ();
        }
    }

    public void startRecall() {
        if (recalling) return;

        if (!getWorld().isClient) {
            // Emitted at the WEAPON, not the owner: played at the owner's own
            // position it is non-directional and instant, so it reads as "the
            // weapon just landed in my inventory" — especially on a short
            // recall, where it lands a tick later and the two sounds merge.
            // At the weapon it anchors out where the recall actually starts
            // and attenuates as it flies home.
            getWorld().playSound(null, getX(), getY(), getZ(),
                    SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
        HurlingPinnedPlayerPersistence.releaseOfflinePinsForScythe(this);

        captureReturnStartRotation();

        if (!inGround && !hasPinnedEntities()) {
            setStuckData(getStuckFace(), getYaw(), getPitch(), 0.0F);
        }

        recalling = true;
        PlayerEntity owner = getReturningOwner();
        if (!getWorld().isClient && owner != null) {
            HurlingBackSlotHelper.markMatchingSourceRecalling(owner, getStack());
        }
        releasePinned();
        this.dataTracker.set(BANK_ROLL, 0.0F);
        setRenderState(RENDER_STATE_RETURNING);

        this.inGround = false;
        this.inGroundTime = 0;
        setNoClip(true);
        setNoGravity(true);
        pickupType = PickupPermission.DISALLOWED;

        // Velocity is NOT zeroed: the recall tick brakes the current flight
        // smoothly before accelerating home.
        ticksInAir = 0;
        recallRenderTicks = 0;
    }

    private void captureReturnStartRotation() {
        float yaw = (inGround || hasPinnedEntities()) ? getStuckYaw() : getYaw();
        float pitch = (inGround || hasPinnedEntities()) ? getStuckPitch() : getPitch();
        float roll = (inGround || hasPinnedEntities()) ? getStuckRoll() : 0.0F;

        this.dataTracker.set(RETURN_START_YAW, yaw);
        this.dataTracker.set(RETURN_START_PITCH, pitch);
        this.dataTracker.set(RETURN_START_ROLL, roll);
    }

    private void setStuckData(Direction face, float yaw, float pitch, float roll) {
        this.dataTracker.set(STUCK_FACE, face.getId());
        this.dataTracker.set(STUCK_YAW, yaw);
        this.dataTracker.set(STUCK_PITCH, pitch);
        this.dataTracker.set(STUCK_ROLL, roll);
    }

    private void setRenderState(int renderState) {
        this.dataTracker.set(RENDER_STATE, renderState);
    }

    private int getRenderState() {
        return this.dataTracker.get(RENDER_STATE);
    }

    private boolean attemptPin(LivingEntity entity) {
        if (entity.squaredDistanceTo(getPos()) > MAX_PIN_DISTANCE_SQUARED) return false;

        // Crawling / sprint-swimming targets are too low for a wall — pin
        // them flat onto the ground beneath them instead.
        if (entity.getHeight() <= GROUND_PIN_MAX_HEIGHT) {
            return tryGroundPin(entity);
        }

        if (!canBePinned(entity)) return false;

        Vec3d direction = getVelocity();
        if (direction.lengthSquared() < 1.0E-6D && getOwner() != null) {
            direction = entity.getPos().subtract(getOwner().getPos());
        }

        int wallHeight = Math.max(1, (int) Math.ceil(entity.getHeight()));

        Vec3d horizontal = new Vec3d(direction.x, 0.0D, direction.z);
        if (horizontal.lengthSquared() >= 1.0E-4D) {
            Vec3d stepDirection = horizontal.normalize();

            if (tryDiagonalPin(entity, stepDirection, wallHeight)) {
                return true;
            }

            for (Direction pushDirection : getCandidatePushDirections(stepDirection)) {
                if (tryAxisPin(entity, pushDirection, wallHeight)) {
                    return true;
                }
            }
        }

        // The curved flight often hits targets while travelling almost parallel
        // to the wall behind them, so the cone-limited searches above miss it.
        // Fall back to the nearest wall the weapon is still moving TOWARD.
        if (horizontal.lengthSquared() >= 1.0E-4D) {
            return tryTrajectoryWallPin(entity, horizontal.normalize(), wallHeight);
        }
        return false;
    }

    /**
     * Nearest usable wall among the directions the weapon is actually
     * travelling toward. Only push directions with a positive dot against the
     * flight are considered — a target must never be slammed into a wall the
     * weapon is moving away from — and the best-aligned direction wins ties at
     * equal distance.
     */
    private boolean tryTrajectoryWallPin(LivingEntity entity, Vec3d stepDirection, int wallHeight) {
        List<Direction> pushDirections = new ArrayList<>();
        for (Direction direction : Direction.Type.HORIZONTAL) {
            if (horizontalDot(stepDirection, direction) > 0.0D) {
                pushDirections.add(direction);
            }
        }
        if (pushDirections.isEmpty()) return false;
        pushDirections.sort((a, b) -> Double.compare(horizontalDot(stepDirection, b), horizontalDot(stepDirection, a)));

        double entityBottomY = entity.getY();

        for (int distance = 1; distance <= MAX_PIN_RANGE; distance++) {
            for (Direction pushDirection : pushDirections) {
                Vec3d checkPos = entity.getPos().add(Vec3d.of(pushDirection.getVector()).multiply(distance));
                BlockPos wallBase = new BlockPos(
                        (int) Math.floor(checkPos.x),
                        (int) Math.floor(entityBottomY),
                        (int) Math.floor(checkPos.z)
                );

                Direction wallFace = pushDirection.getOpposite();
                if (isUsableWall(wallBase, wallFace, wallHeight)) {
                    pinEntity(entity, wallBase, wallFace, wallHeight);
                    return true;
                }
            }
        }

        return false;
    }

    private boolean canBePinned(LivingEntity entity) {
        HurlingConfig.Pinning pinning = HurlingConfig.get().pinning;
        double height = entity.getHeight();
        double width = entity.getWidth();
        return height >= pinning.minimumPinnableHeight
                && height <= pinning.maximumPinnableHeight
                && width <= pinning.maximumPinnableWidth;
    }

    private boolean tryDiagonalPin(LivingEntity entity, Vec3d stepDirection, int wallHeight) {
        List<Direction> wallFaces = getCandidateWallFaces(stepDirection);
        if (wallFaces.isEmpty()) return false;

        double entityBottomY = entity.getY();
        Set<BlockPos> checked = new java.util.HashSet<>();

        for (int distance = 1; distance <= MAX_PIN_RANGE; distance++) {
            Vec3d checkPos = entity.getPos().add(stepDirection.multiply(distance));
            BlockPos wallBase = new BlockPos(
                    (int) Math.floor(checkPos.x),
                    (int) Math.floor(entityBottomY),
                    (int) Math.floor(checkPos.z)
            );

            if (!checked.add(wallBase)) continue;

            for (Direction wallFace : wallFaces) {
                if (isUsableWall(wallBase, wallFace, wallHeight)) {
                    pinEntity(entity, wallBase, wallFace, wallHeight);
                    return true;
                }
            }
        }

        return false;
    }

    private boolean tryAxisPin(LivingEntity entity, Direction pushDirection, int wallHeight) {
        if (pushDirection.getAxis().isVertical()) return false;

        Vec3d directionVector = Vec3d.of(pushDirection.getVector()).normalize();
        Direction wallFace = pushDirection.getOpposite();
        double entityBottomY = entity.getY();

        for (int distance = 1; distance <= MAX_PIN_RANGE; distance++) {
            Vec3d checkPos = entity.getPos().add(directionVector.multiply(distance));
            BlockPos wallBase = new BlockPos(
                    (int) Math.floor(checkPos.x),
                    (int) Math.floor(entityBottomY),
                    (int) Math.floor(checkPos.z)
            );

            if (isUsableWall(wallBase, wallFace, wallHeight)) {
                pinEntity(entity, wallBase, wallFace, wallHeight);
                return true;
            }
        }

        return false;
    }

    private List<Direction> getCandidatePushDirections(Vec3d stepDirection) {
        List<Direction> directions = new ArrayList<>();

        for (Direction direction : Direction.Type.HORIZONTAL) {
            double dot = horizontalDot(stepDirection, direction);
            if (dot >= MIN_DIRECTION_DOT) {
                directions.add(direction);
            }
        }

        directions.sort((a, b) -> Double.compare(horizontalDot(stepDirection, b), horizontalDot(stepDirection, a)));
        return directions;
    }

    private List<Direction> getCandidateWallFaces(Vec3d stepDirection) {
        List<Direction> pushDirections = getCandidatePushDirections(stepDirection);
        List<Direction> wallFaces = new ArrayList<>();
        Set<Direction> added = EnumSet.noneOf(Direction.class);

        for (Direction pushDirection : pushDirections) {
            Direction wallFace = pushDirection.getOpposite();
            if (added.add(wallFace)) {
                wallFaces.add(wallFace);
            }
        }

        return wallFaces;
    }

    private double horizontalDot(Vec3d direction, Direction cardinal) {
        Vec3d cardinalVector = Vec3d.of(cardinal.getVector()).normalize();
        return direction.x * cardinalVector.x + direction.z * cardinalVector.z;
    }

    private boolean isUsableWall(BlockPos wallBase, Direction wallFace, int wallHeight) {
        if (wallFace.getAxis().isVertical()) return false;

        for (int y = 0; y < wallHeight; y++) {
            if (!getWorld().getBlockState(wallBase.up(y)).isOpaque()) {
                return false;
            }
        }

        for (int y = 0; y < wallHeight; y++) {
            if (getWorld().getBlockState(wallBase.up(y).offset(wallFace)).isOpaque()) {
                return false;
            }
        }

        return true;
    }

    private void pinEntity(LivingEntity entity, BlockPos wallPos, Direction wallFace, int wallHeight) {
        if (pinnedEntities.contains(entity)) return;

        pinnedEntities.add(entity);
        pinnedEscapeJumps.put(entity.getUuid(), 0);
        if (!pinnedEntityUuids.contains(entity.getUuid())) {
            pinnedEntityUuids.add(entity.getUuid());
        }
        weaponLoosenDistance = 0.0D;
        breakFreeJitterTicksRemaining = 0;
        this.dataTracker.set(PINNED_ENTITY_ID, entity.getId());

        this.pinnedWallHeight = wallHeight;

        // The more the scythe was banked sideways at impact, the lower it pins
        // on the target — clamped so the blade stays out of head and feet.
        float bankAtImpact = this.dataTracker.get(BANK_ROLL);
        this.pinnedHeightFraction = MathHelper.clamp(
                1.0D - (Math.abs(bankAtImpact) / MAX_BANK_DEGREES) * 0.55D,
                0.45D,
                1.0D
        );

        this.pinnedEntityPosition = flushPositionAgainstWall(entity, wallPos, wallFace);
        setSyncedPinnedPosition(pinnedEntityPosition);
        HurlingPinning.registerPinned(entity, this, pinnedEntityPosition);

        // Players must be explicitly teleported: their own client owns their
        // position, and the pin blocks its movement packets afterwards.
        if (entity instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.networkHandler.requestTeleport(
                    pinnedEntityPosition.x, pinnedEntityPosition.y, pinnedEntityPosition.z,
                    HurlingPinning.clampPinnedHeadYaw(serverPlayer, serverPlayer.getYaw()),
                    HurlingPinning.clampPinnedHeadPitch(serverPlayer.getPitch()));
        }

        holdPinnedEntity(entity);

        Vec3d scythePosition = weaponSurfacePosition(entity, wallPos, wallFace, pinnedEntityPosition);
        setAnchoredPosition(scythePosition);

        this.inGround = true;
        this.stuckPos = wallPos;
        pickupType = PickupPermission.DISALLOWED;

        // Left-hand throws mirror the pinned pose around the wall face's axis,
        // putting the blade on the LEFT side of the target's head.
        boolean leftHandThrow = curveDirection > 0;

        float yaw = switch (wallFace) {
            case NORTH -> leftHandThrow ? -10f : 10f;
            case SOUTH -> leftHandThrow ? 170f : 190f;
            case WEST -> leftHandThrow ? 85f : 95f;
            case EAST -> leftHandThrow ? -95f : -85f;
            default -> getYaw();
        };
        float pitch = -5f;

        Vec3d wallNormal = Vec3d.of(wallFace.getVector()).normalize();
        Vec3d relativeScythe = scythePosition.subtract(entity.getPos());
        double side = wallNormal.crossProduct(relativeScythe).y;
        float roll = side > 0.0D ? -42f : 42f;
        if (leftHandThrow) roll = -roll;

        setStuckData(wallFace, yaw, pitch, roll);
        this.dataTracker.set(PINNED, true);
        pinnedSomethingThisThrow = true;
        setRenderState(RENDER_STATE_PINNED);
        freezeInPlace();

        if (!getWorld().isClient) {
            playPinImpactEffects(entity);
        }
    }

    /**
     * Pins a crawling or sprint-swimming target flat onto solid ground below
     * them. They stay in the crawl pose while pinned, and escape works exactly
     * like a wall pin (jump inputs, loosen, sounds). Ground pins are marked by
     * the synced {@code Direction.UP} stuck face — see {@link #isGroundPin()}.
     */
    private boolean tryGroundPin(LivingEntity entity) {
        if (pinnedEntities.contains(entity)) return false;
        if (entity.getWidth() > HurlingConfig.get().pinning.maximumPinnableWidth) return false;

        BlockPos groundPos = null;
        for (int down = 0; down <= 2; down++) {
            BlockPos candidate = entity.getBlockPos().down(down);
            if (getWorld().getBlockState(candidate).isOpaque()) {
                groundPos = candidate;
                break;
            }
        }
        if (groundPos == null) return false;

        pinnedEntities.add(entity);
        pinnedEscapeJumps.put(entity.getUuid(), 0);
        if (!pinnedEntityUuids.contains(entity.getUuid())) {
            pinnedEntityUuids.add(entity.getUuid());
        }
        weaponLoosenDistance = 0.0D;
        breakFreeJitterTicksRemaining = 0;
        this.dataTracker.set(PINNED_ENTITY_ID, entity.getId());

        this.pinnedWallHeight = 1;
        this.pinnedHeightFraction = 1.0D;

        this.pinnedEntityPosition = new Vec3d(entity.getX(), groundPos.getY() + 1.0D, entity.getZ());
        setSyncedPinnedPosition(pinnedEntityPosition);
        HurlingPinning.registerPinned(entity, this, pinnedEntityPosition);

        // Players must be explicitly teleported: their own client owns their
        // position, and the pin blocks its movement packets afterwards.
        if (entity instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.networkHandler.requestTeleport(
                    pinnedEntityPosition.x, pinnedEntityPosition.y, pinnedEntityPosition.z,
                    HurlingPinning.clampPinnedHeadYaw(serverPlayer, serverPlayer.getYaw()),
                    HurlingPinning.clampPinnedHeadPitch(serverPlayer.getPitch()));
        }

        this.inGround = true;
        this.stuckPos = groundPos;
        pickupType = PickupPermission.DISALLOWED;

        // Planted vertically, stabbed down through the target's back. The pin
        // state is set BEFORE holding so isGroundPin() reads true immediately.
        setStuckData(Direction.UP, getYaw(), 90.0F, 0.0F);
        this.dataTracker.set(PINNED, true);
        pinnedSomethingThisThrow = true;
        setRenderState(RENDER_STATE_PINNED);

        holdPinnedEntity(entity);
        setAnchoredPosition(weaponSurfacePosition(entity, groundPos, Direction.UP, pinnedEntityPosition));
        freezeInPlace();

        if (!getWorld().isClient) {
            playPinImpactEffects(entity);
        }
        return true;
    }

    /** True while this scythe pins its target flat to the ground (crawl pin). */
    public boolean isGroundPin() {
        return hasPinnedEntities() && getStuckFace() == Direction.UP;
    }

    private void playPinImpactEffects(LivingEntity entity) {
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_HIT_GROUND, SoundCategory.PLAYERS, 0.9F, 0.65F);
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.35F, 1.6F);

        if (!(getWorld() instanceof ServerWorld serverWorld)) return;

        double x = getX();
        double y = getY();
        double z = getZ();

        serverWorld.spawnParticles(ParticleTypes.CRIT, x, y, z, 14, 0.18D, 0.18D, 0.18D, 0.08D);
        serverWorld.spawnParticles(ParticleTypes.POOF, x, y, z, 10, 0.15D, 0.15D, 0.15D, 0.04D);

        BlockPos particleBlockPos = stuckPos != null ? stuckPos : BlockPos.ofFloored(getPos());
        BlockState state = serverWorld.getBlockState(particleBlockPos);
        if (!state.isAir()) {
            serverWorld.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), x, y, z, 18, 0.22D, 0.22D, 0.22D, 0.05D);
        }

        if (entity != null) {
            serverWorld.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, entity.getX(), entity.getBodyY(0.55D), entity.getZ(), 5, 0.18D, 0.25D, 0.18D, 0.04D);
        }
    }

    public void releasePinned() {
        if (!getWorld().isClient) {
            for (LivingEntity entity : new ArrayList<>(pinnedEntities)) {
                entity.setVelocity(Vec3d.ZERO);
                entity.fallDistance = 0.0F;
                entity.setNoGravity(false);
                entity.noClip = false;
                HurlingPinning.unregisterPinned(entity, this);
            }
            HurlingPinning.unregisterWeapon(this);
        }

        pinnedEntities.clear();
        pinnedEntityUuids.clear();
        pinnedEscapeJumps.clear();
        weaponLoosenDistance = 0.0D;
        breakFreeJitterTicksRemaining = 0;
        this.dataTracker.set(PINNED, false);
        this.dataTracker.set(PINNED_ENTITY_ID, -1);
        if (!recalling) {
            setRenderState(inGround ? RENDER_STATE_STUCK : RENDER_STATE_FLYING);
        }
        pickupType = PickupPermission.DISALLOWED;
    }


    /**
     * How many jumps this player needs to tear free. Strength makes it easier
     * and Weakness harder: 10 jumps for the first level, then 5 more per level
     * above it (Strength I −10, II −15, III −20; Weakness I +10, II +15, ...).
     * Both can be held at once, in which case they cancel out by that amount.
     */
    private int getJumpsToEscape(PlayerEntity player, HurlingConfig.Escape escape) {
        int jumps = Math.max(1, escape.jumpsToEscape);

        StatusEffectInstance strength = player.getStatusEffect(StatusEffects.STRENGTH);
        if (strength != null) {
            jumps -= ESCAPE_EFFECT_BASE_JUMPS + (ESCAPE_EFFECT_JUMPS_PER_EXTRA_LEVEL * strength.getAmplifier());
        }

        StatusEffectInstance weakness = player.getStatusEffect(StatusEffects.WEAKNESS);
        if (weakness != null) {
            jumps += ESCAPE_EFFECT_BASE_JUMPS + (ESCAPE_EFFECT_JUMPS_PER_EXTRA_LEVEL * weakness.getAmplifier());
        }

        return Math.max(1, jumps);
    }

    public void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null || getWorld().isClient || !isEntityPinned(player)) return;

        // Only one escape input counts per tick, even if several packets arrive.
        UUID uuid = player.getUuid();
        Integer lastInputTick = escapeInputTicks.put(uuid, player.age);
        if (lastInputTick != null && lastInputTick == player.age) return;

        HurlingConfig.Escape escape = HurlingConfig.get().escape;
        HurlingConfig.Pinning pinning = HurlingConfig.get().pinning;

        int jumpsToEscape = getJumpsToEscape(player, escape);
        int soundInterval = MathHelper.clamp(escape.jumpSoundInterval, 1, jumpsToEscape);
        int jumps = Math.min(jumpsToEscape, pinnedEscapeJumps.getOrDefault(uuid, 0) + 1);
        pinnedEscapeJumps.put(uuid, jumps);

        boolean escaped = jumps >= jumpsToEscape;
        if (jumps % soundInterval == 0 || escaped) {
            int milestone = Math.max(0, (jumps / soundInterval) - 1);
            float pitch = escaped
                    ? escape.escapedNotePitch
                    : clamp(escape.firstNotePitch + (milestone * escape.notePitchStep), 0.5F, 2.0F);
            if (player instanceof ServerPlayerEntity serverPlayer) serverPlayer.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundCategory.PLAYERS, 0.9F, pitch);

            double progress = MathHelper.clamp(jumps / (double) jumpsToEscape, 0.0D, 1.0D);
            double maxLoosenDistance = Math.max(0.0D, pinning.maximumScytheLoosenDistance);
            weaponLoosenDistance = Math.min(maxLoosenDistance, weaponLoosenDistance + pinning.weaponLoosenDistancePerSound);
            weaponLoosenDistance = Math.max(weaponLoosenDistance, progress * progress * maxLoosenDistance);
            breakFreeJitterTicksRemaining = Math.max(Math.max(0, pinning.breakFreeJitterTicks), 2 + (int) Math.round(progress * 7.0D));
            updatePinningWeaponPositionFromConfig();

            playBreakFreeFeedback(player, progress, escaped, escape);
        }

        if (escaped) {
            releasePinned();
            startRecall();
        }
    }

    private void playBreakFreeFeedback(PlayerEntity player, double progress, boolean escaped, HurlingConfig.Escape escape) {
        if (escape.playBreakFreeCrunchSound) {
            getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.PLAYERS,
                    escape.breakFreeCrunchVolume, escape.breakFreeCrunchPitch);

            if (player instanceof ServerPlayerEntity serverPlayer) {
                playLocalSound(serverPlayer, SoundEvents.ENTITY_WITHER_BREAK_BLOCK, escape.breakFreeCrunchVolume, escape.breakFreeCrunchPitch);
            }
        }

        if (escape.playBreakFreeWorldSound) {
            getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                    escaped ? SoundEvents.ENTITY_ITEM_BREAK : SoundEvents.BLOCK_STONE_BREAK,
                    SoundCategory.PLAYERS,
                    escaped ? escape.breakFreeFinalWorldSoundVolume : escape.breakFreeIntervalWorldSoundVolume,
                    escaped ? escape.breakFreeFinalWorldSoundPitch : escape.breakFreeIntervalWorldSoundPitch);

            if (escaped) {
                getWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.PLAYERS,
                        Math.max(escape.breakFreeFinalWorldSoundVolume, 1.0F), 0.85F);
            }
        }

        spawnBreakFreeParticles(player, progress, escaped);
    }

    private void playLocalSound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        player.networkHandler.sendPacket(new PlaySoundS2CPacket(
                Registries.SOUND_EVENT.getEntry(sound),
                SoundCategory.PLAYERS,
                player.getX(),
                player.getY(),
                player.getZ(),
                volume,
                pitch,
                player.getWorld().getRandom().nextLong()
        ));
    }

    private void spawnBreakFreeParticles(PlayerEntity player, double progress, boolean escaped) {
        if (!(getWorld() instanceof ServerWorld serverWorld)) return;

        double x = player.getX();
        double y = player.getBodyY(0.55D);
        double z = player.getZ();
        double spread = escaped ? 0.42D : 0.18D + (0.16D * progress);
        int critCount = escaped ? 28 : 8 + (int) Math.round(10.0D * progress);
        int poofCount = escaped ? 24 : 5 + (int) Math.round(8.0D * progress);

        serverWorld.spawnParticles(ParticleTypes.CRIT, x, y, z, critCount, spread, spread * 0.7D, spread, 0.10D);
        serverWorld.spawnParticles(ParticleTypes.POOF, x, y, z, poofCount, spread, spread * 0.55D, spread, 0.06D);

        if (stuckPos != null) {
            BlockState state = serverWorld.getBlockState(stuckPos);
            if (!state.isAir()) {
                serverWorld.spawnParticles(
                        new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                        getX(), getY(), getZ(),
                        escaped ? 32 : 10,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.35D : 0.18D,
                        escaped ? 0.08D : 0.04D
                );
            }
        }

        if (escaped) {
            serverWorld.spawnParticles(ParticleTypes.CLOUD, x, y, z, 18, 0.35D, 0.25D, 0.35D, 0.08D);
            serverWorld.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 2, 0.08D, 0.08D, 0.08D, 0.0D);
        }
    }

    public Vec3d getPinnedPositionFor(LivingEntity entity) {
        return isEntityPinned(entity) ? pinnedEntityPosition : null;
    }

    public void setReturnSlot(int returnSlot) {
        this.returnHotbarSlot = returnSlot;
    }

    private Vec3d flushPositionAgainstWall(LivingEntity entity, BlockPos wallPos, Direction wallFace) {
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();

        double halfWidth = entity.getWidth() / 2.0D;
        double inset = HurlingConfig.get().pinning.pinnedEntityWallGap;

        switch (wallFace) {
            case NORTH -> {
                z = wallPos.getZ() - inset - halfWidth;
                x = clamp(x, wallPos.getX() + halfWidth + inset, wallPos.getX() + 1.0D - halfWidth - inset);
            }
            case SOUTH -> {
                z = wallPos.getZ() + 1.0D + inset + halfWidth;
                x = clamp(x, wallPos.getX() + halfWidth + inset, wallPos.getX() + 1.0D - halfWidth - inset);
            }
            case WEST -> {
                x = wallPos.getX() - inset - halfWidth;
                z = clamp(z, wallPos.getZ() + halfWidth + inset, wallPos.getZ() + 1.0D - halfWidth - inset);
            }
            case EAST -> {
                x = wallPos.getX() + 1.0D + inset + halfWidth;
                z = clamp(z, wallPos.getZ() + halfWidth + inset, wallPos.getZ() + 1.0D - halfWidth - inset);
            }
            default -> {
            }
        }

        return new Vec3d(x, y, z);
    }

    private Vec3d weaponSurfacePosition(LivingEntity entity, BlockPos wallPos, Direction wallFace, Vec3d entityPosition) {
        HurlingConfig.Pinning pinning = HurlingConfig.get().pinning;
        double wallFaceX = wallPos.getX();
        double wallFaceZ = wallPos.getZ();

        switch (wallFace) {
            case SOUTH -> wallFaceZ = wallPos.getZ() + 1.0D;
            case EAST -> wallFaceX = wallPos.getX() + 1.0D;
            default -> {
            }
        }

        double entityHeight = entity == null ? Math.max(1.5D, pinnedWallHeight) : entity.getHeight();
        double x = entityPosition.x;
        double y = entityPosition.y
                + Math.min(pinning.pinnedScytheMaxHeightOffset, entityHeight * pinning.pinnedScytheHeightMultiplier)
                * pinnedHeightFraction;
        double z = entityPosition.z;
        double distance = pinning.pinnedScytheDistanceFromWall + weaponLoosenDistance;

        switch (wallFace) {
            case NORTH -> z = wallFaceZ - distance;
            case SOUTH -> z = wallFaceZ + distance;
            case WEST -> x = wallFaceX - distance;
            case EAST -> x = wallFaceX + distance;
            default -> {
            }
        }

        return new Vec3d(x, y, z);
    }

    private void updatePinningWeaponPositionFromConfig() {
        if (!this.dataTracker.get(PINNED) || stuckPos == null) return;

        LivingEntity referenceEntity = pinnedEntities.isEmpty() ? null : pinnedEntities.get(0);
        Vec3d correctedPosition = weaponSurfacePosition(referenceEntity, stuckPos, getStuckFace(), pinnedEntityPosition);

        if (squaredDistanceToPinnedPosition(correctedPosition) > 1.0E-6D) {
            setAnchoredPosition(correctedPosition);
        }
    }

    private double squaredDistanceToPinnedPosition(Vec3d position) {
        double x = getX() - position.x;
        double y = getY() - position.y;
        double z = getZ() - position.z;
        return x * x + y * y + z * z;
    }

    private double clamp(double value, double min, double max) {
        if (min > max) return (min + max) * 0.5D;
        return Math.max(min, Math.min(max, value));
    }

    private float clamp(float value, float min, float max) {
        if (min > max) return (min + max) * 0.5F;
        return Math.max(min, Math.min(max, value));
    }

    private void checkPinnedBlock() {
        if (!this.dataTracker.get(PINNED) || stuckPos == null || pinnedEntities.isEmpty()) return;

        // Ground pins only need the ground block to stay solid.
        if (getStuckFace() == Direction.UP) {
            if (!getWorld().getBlockState(stuckPos).isOpaque()) {
                releasePinned();
                startRecall();
            }
            return;
        }

        for (int y = 0; y < Math.max(1, pinnedWallHeight); y++) {
            if (!getWorld().getBlockState(stuckPos.up(y)).isOpaque()) {
                releasePinned();
                startRecall();
                return;
            }
        }
    }

    @Override
    public void tick() {
        if (getWorld().isClient && shouldFreezeClientWithoutProjectileTick()) {
            age++;
            tickClientRenderState();
            return;
        }

        if (getWorld().isClient) {
            // The server owns every stick decision. Vanilla's tick latches its
            // OWN inGround whenever our position sits inside any collision box
            // and then early-returns without moving — so a client that grazes
            // a wall the server skidded off (or flies through foliage) freezes
            // mid-air, spinning, while the server keeps flying it. The next
            // position packet then yanks it: that is the twitch. Never let the
            // client self-stick; shouldFreezeClientWithoutProjectileTick()
            // above already handles genuinely stuck/pinned weapons.
            super.inGround = false;
            super.inGroundTime = 0;
        }

        if (!getWorld().isClient && !recalling && !inGround && !hasPinnedEntities()) {
            applyWaterEntrySlowdown();
            handleSilentGroundLatch();
            if (!inGround) {
                tickBoomerangFlight();
            }
            if (isRemoved()) return;
        }

        super.tick();

        if (getWorld().isClient) {
            tickClientRenderState();
            return;
        }

        collectPickups();

        checkPinnedBlock();
        removeDeadPinnedEntities();
        pinnedEscapeJumps.keySet().removeIf(uuid -> pinnedEntities.stream().noneMatch(entity -> entity.getUuid().equals(uuid)));
        if (!hasPinnedEntities()) {
            // While PINNED is set the uuids may belong to offline players waiting
            // to be re-resolved, so only purge them once the pin is over.
            pinnedEntityUuids.removeIf(uuid -> pinnedEntities.stream().noneMatch(entity -> entity.getUuid().equals(uuid)));
        }

        if (pinnedEntities.isEmpty() && this.dataTracker.get(PINNED)) {
            if (!tryResolvePinnedEntities()) {
                updatePinningWeaponPositionFromConfig();
                freezeInPlace();
                return;
            }
        }

        if (recalling) {
            PlayerEntity owner = getReturningOwner();
            if (owner != null) {
                recoilOffEntitiesDuringRecall(owner);

                Vec3d toOwner = owner.getEyePos().subtract(getPos());
                double distance = toOwner.length();

                if (recallRecoilTicks > 0) {
                    // Bouncing off something it clipped — let the recoil play
                    // out before resuming the flight home.
                    recallRecoilTicks--;
                    setVelocity(getVelocity().multiply(0.75D));
                    velocityDirty = true;
                } else if (recallRenderTicks < RECALL_BRAKE_TICKS && getVelocity().length() > 0.2D) {
                    // Ease into the recall: bleed the current flight to a
                    // near-stop before accelerating back.
                    setVelocity(getVelocity().multiply(RECALL_BRAKE_FACTOR));
                    velocityDirty = true;
                } else if (distance > 0.1D) {
                    // Accelerate home over ~12 ticks, along a slight curve
                    // that straightens out near the player.
                    double ramp = MathHelper.clamp((recallRenderTicks + 1) / 12.0D, 0.22D, 1.0D);
                    double speed = Math.min(Math.min(2.0D, distance), 0.55D + (1.45D * ramp));
                    float curve = (float) Math.min(RECALL_CURVE_MAX_DEGREES, Math.max(0.0D, distance - 2.0D) * 2.5D);
                    Vec3d direction = toOwner.normalize()
                            .rotateY((float) Math.toRadians(curve * curveDirection));
                    setVelocity(direction.multiply(speed));
                    velocityDirty = true;
                }

                recallRenderTicks++;

                if (distance < 1.5D) {
                    deliverToOwner(owner);
                }
            }
            return;
        }

        if (!pinnedEntities.isEmpty()) {
            updatePinningWeaponPositionFromConfig();
            freezeInPlace();

            for (LivingEntity pinned : pinnedEntities) {
                if (!pinned.isAlive()) continue;
                holdPinnedEntity(pinned);
            }

            if (breakFreeJitterTicksRemaining > 0) {
                breakFreeJitterTicksRemaining--;
            }
            return;
        }

        if (inGround) {
            if (recallDelay == Integer.MAX_VALUE) {
                freezeInPlace();
            } else if (recallDelay > 0) {
                recallDelay--;
            } else {
                startRecall();
            }
            return;
        }

        spin = (spin + HurlingConfig.get().throwing.spinDegreesPerTick) % 360f;
        ticksInAir++;
        if (ticksInAir > FLIGHT_FAILSAFE_RECALL_TICKS) startRecall();
    }

    private boolean shouldFreezeClientWithoutProjectileTick() {
        return !isReturningRenderState() && (isPinnedRenderState() || isStuckRenderState());
    }

    /**
     * Scoops up items and experience the weapon passes through, plus the drops
     * of anything it killed, and carries them home. The kill site is vacuumed
     * separately for a while because drops spawn on the victim's death tick,
     * by which point the weapon has already flown on.
     */
    private void collectPickups() {
        collectPickupsIn(getBoundingBox().expand(PICKUP_RADIUS));

        if (dropCaptureTicks > 0 && dropCaptureSite != null) {
            dropCaptureTicks--;
            collectPickupsIn(new Box(dropCaptureSite, dropCaptureSite).expand(DROP_CAPTURE_RADIUS));
            if (dropCaptureTicks <= 0) dropCaptureSite = null;
        }
    }

    private void collectPickupsIn(Box box) {
        boolean collected = false;

        for (ItemEntity item : getWorld().getEntitiesByClass(ItemEntity.class, box,
                candidate -> !candidate.isRemoved() && !candidate.getStack().isEmpty())) {
            carriedStacks.add(item.getStack().copy());
            item.discard();
            collected = true;
        }

        for (ExperienceOrbEntity orb : getWorld().getEntitiesByClass(ExperienceOrbEntity.class, box,
                candidate -> !candidate.isRemoved())) {
            carriedExperience += orb.getExperienceAmount();
            orb.discard();
            collected = true;
        }

        if (collected) {
            getWorld().playSound(null, getX(), getY(), getZ(),
                    SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4F, 1.6F);
        }
    }

    /** Hands the carried haul over, or drops it here if there is no owner left to take it. */
    private void deliverCarriedPickups(PlayerEntity owner) {
        for (ItemStack carried : carriedStacks) {
            if (carried.isEmpty()) continue;
            if (owner == null) {
                dropStack(carried);
            } else if (!owner.getInventory().insertStack(carried)) {
                owner.dropItem(carried, false);
            }
        }
        carriedStacks.clear();

        if (carriedExperience > 0) {
            if (owner != null) {
                owner.addExperience(carriedExperience);
            } else if (getWorld() instanceof ServerWorld serverWorld) {
                ExperienceOrbEntity.spawn(serverWorld, getPos(), carriedExperience);
            }
            carriedExperience = 0;
        }
    }

    /**
     * A recalling scythe flies with noclip, so vanilla never reports entity
     * hits — instead it checks for overlapping victims itself: each one takes
     * the throw damage once per recall and knocks the scythe into a short
     * recoil bounce before it resumes the flight home.
     */
    private void recoilOffEntitiesDuringRecall(PlayerEntity owner) {
        if (recallRecoilTicks > 0) return;

        for (LivingEntity victim : getWorld().getEntitiesByClass(
                LivingEntity.class,
                getBoundingBox().expand(0.4D),
                e -> e != owner && e.isAlive() && !e.isSpectator() && !recallHitEntities.contains(e.getUuid()))) {
            recallHitEntities.add(victim.getUuid());
            // Recall clips deal half damage — the full hit belongs to the throw.
            victim.damage(getDamageSources().thrown(this, owner), (float) (getDamage() * 0.5D));

            Vec3d away = getPos().subtract(victim.getBoundingBox().getCenter());
            away = away.lengthSquared() < 1.0E-4D ? new Vec3d(0.0D, 0.3D, 0.0D) : away.normalize();
            setVelocity(getVelocity().multiply(0.3D).add(away.multiply(0.7D)).add(0.0D, 0.15D, 0.0D));
            velocityDirty = true;
            recallRecoilTicks = RECALL_RECOIL_TICKS;
            break;
        }
    }

    /** Hands the scythe back to its owner's inventory and removes the entity. */
    private void deliverToOwner(PlayerEntity owner) {
        ItemStack returningStack = getStack().copy();
        if (returningStack.isEmpty()) returningStack = stack.copy();

        // A recall delivery (manual, stuck, or failsafe — not the natural
        // boomerang catch) locks throwing for a while; melee is unaffected.
        // Returns from a throw that pinned someone cost much more.
        if (recalling && !returningStack.isEmpty()) {
            owner.getItemCooldownManager().set(returningStack.getItem(),
                    pinnedSomethingThisThrow ? POST_PIN_THROW_COOLDOWN_TICKS : POST_RECALL_THROW_COOLDOWN_TICKS);
        }

        boolean placed = HurlingBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);

        if (!placed) {
            HurlingBackSlotHelper.clearThrownMarker(returningStack);

            if (returnHotbarSlot >= 0 && returnHotbarSlot < owner.getInventory().main.size() && owner.getInventory().getStack(returnHotbarSlot).isEmpty()) {
                owner.getInventory().setStack(returnHotbarSlot, returningStack);
                placed = true;
            } else if (returnHotbarSlot == -2 && owner.getOffHandStack().isEmpty()) {
                owner.setStackInHand(net.minecraft.util.Hand.OFF_HAND, returningStack);
                placed = true;
            }
        }

        if (!placed && !returningStack.isEmpty() && !owner.getInventory().insertStack(returningStack)) {
            owner.dropItem(returningStack, false);
        }

        deliverCarriedPickups(owner);

        getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F, 2.0F);
        discard();
    }

    /**
     * Boomerang flight: the scythe always arcs toward the throwing arm's side
     * while airborne. If the aim assist locked a target at throw time it homes
     * onto them from any distance, approaching along a curve that bows out to
     * the same side and converges as it closes in; otherwise it flies the
     * boomerang loop. The bank angle (sideways tilt of the spin plane) follows
     * the strength of the curve and is synced to clients for rendering.
     */
    private void tickBoomerangFlight() {
        Vec3d velocity = getVelocity();
        double speed = velocity.length();
        if (speed < 0.4D) {
            // Too slow to steer — restore gravity so it can't hover away on a
            // residual drift with noGravity still set.
            setNoGravity(false);
            return;
        }

        Entity target = resolveLockedTarget();
        float targetBank = target != null
                ? steerTowardTarget(target, velocity, speed)
                : tickBoomerangFreeFlight(velocity, speed);
        if (isRemoved()) return;

        float bank = MathHelper.lerp(0.2F, this.dataTracker.get(BANK_ROLL), targetBank);
        if (targetBank == 0.0F && Math.abs(bank) < 0.5F) bank = 0.0F;
        this.dataTracker.set(BANK_ROLL, bank);
    }

    /**
     * Distance-based homing: beyond {@link #CLOSE_QUARTERS_RANGE} the scythe
     * flies the full curved intercept (offset arc, lead prediction, banking).
     * Inside it, all of that is dropped for simple direct pursuit — aim at the
     * hitbox, turn hard, and brake sharply on overshoot so the flip-around is
     * a tight snap instead of a wide wandering loop.
     */
    private float steerTowardTarget(Entity target, Vec3d velocity, double speed) {
        Vec3d targetCenter = target.getBoundingBox().getCenter();
        Vec3d toTarget = targetCenter.subtract(getPos());
        double distance = toTarget.length();

        if (distance >= CLOSE_QUARTERS_RANGE) {
            return steerAlongCurve(predictAimPoint(target, speed), velocity, speed, 1.0D, true);
        }

        Vec3d desired = toTarget.multiply(1.0D / Math.max(distance, 1.0E-4D));
        Vec3d current = velocity.multiply(1.0D / speed);

        boolean overshot = current.dotProduct(desired) < 0.0D;
        double newSpeed = overshot ? Math.max(MIN_HOMING_SPEED, speed * 0.85D) : speed;

        double angle = Math.acos(MathHelper.clamp(current.dotProduct(desired), -1.0D, 1.0D));
        Vec3d newDirection = rotateToward(current, desired,
                Math.min(angle, Math.toRadians(TERMINAL_TURN_DEGREES_PER_TICK)));

        newDirection = skidAlongWalls(newDirection, newSpeed, distance);
        setVelocity(newDirection.multiply(newSpeed));
        velocityDirty = true;
        setNoGravity(true);

        // Flatten the bank in close quarters; the smoothing eases it out.
        return 0.0F;
    }

    /**
     * Leads a moving target: aims where they will be when the scythe arrives,
     * based on how far they actually moved this tick. Without this the scythe
     * flies a pursuit curve that always lags behind a strafing player. Spikes
     * above normal sprint speed (knockback bursts) are clamped — leading those
     * flings the aim at a phantom point far off to the side.
     */
    private Vec3d predictAimPoint(Entity target, double speed) {
        Vec3d center = target.getBoundingBox().getCenter();
        Vec3d movementPerTick = new Vec3d(
                target.getX() - target.prevX,
                target.getY() - target.prevY,
                target.getZ() - target.prevZ);

        double movementLength = movementPerTick.length();
        if (movementLength > MAX_LEAD_PER_TICK) {
            movementPerTick = movementPerTick.multiply(MAX_LEAD_PER_TICK / movementLength);
        }

        double ticksToImpact = Math.min(center.subtract(getPos()).length() / Math.max(speed, 0.1D), 20.0D);
        return center.add(movementPerTick.multiply(ticksToImpact));
    }

    /**
     * The aim-assisted target, if it is still worth chasing. May be a living
     * entity or a dropped item — throwing at an item fetches it.
     */
    private Entity resolveLockedTarget() {
        if (lockedTargetUuid == null || !(getWorld() instanceof ServerWorld serverWorld)) return null;

        Entity locked = serverWorld.getEntity(lockedTargetUuid);
        boolean chaseable = locked != null && locked.isAlive() && !locked.isSpectator()
                && !(locked instanceof LivingEntity living && isEntityPinned(living));
        if (chaseable) {
            return locked;
        }

        // The locked target died, was collected or vanished — head straight
        // home rather than resuming the outbound arc (also keeps the no-stick
        // skid active).
        lockedTargetUuid = null;
        boomerangReturning = true;
        return null;
    }

    /**
     * Free flight with no homing target. Outbound: a gentle constant arc.
     * Once the scythe is {@link #BOOMERANG_RANGE} blocks from its owner (or has
     * been outbound too long) it swings around and flies a curved loop back,
     * like a real boomerang; reaching the owner hands the scythe back through
     * the normal recall arrival. Returns the bank angle to display.
     */
    private float tickBoomerangFreeFlight(Vec3d velocity, double speed) {
        PlayerEntity owner = getReturningOwner();

        if (!boomerangReturning) {
            boolean outOfRange = owner != null
                    && owner.getEyePos().squaredDistanceTo(getPos()) >= BOOMERANG_RANGE * BOOMERANG_RANGE;
            if (outOfRange || ticksInAir >= BOOMERANG_MAX_OUTBOUND_TICKS) {
                boomerangReturning = true;
            }
        }

        if (!boomerangReturning) {
            // Outbound: gentle constant arc toward the curve side, planing
            // slightly above the throw line instead of drooping under gravity.
            boomerangReturnTicks = 0;
            setNoGravity(true);
            if (curveDirection == 0) return 0.0F;

            // The turn rate tightens gently over the outbound leg (precession
            // as a boomerang sheds speed), bowing the path into a teardrop.
            float outboundTurn = MathHelper.lerp(
                    Math.min(1.0F, ticksInAir / (float) BOOMERANG_MAX_OUTBOUND_TICKS),
                    FREE_CURVE_DEGREES_PER_TICK,
                    FREE_CURVE_TIGHTENED_DEGREES);

            Vec3d newDirection = velocity.multiply(1.0D / speed)
                    .rotateY((float) Math.toRadians(outboundTurn * curveDirection));

            double climbFactor = Math.max(0.0D, 1.0D - ticksInAir / (double) BOOMERANG_CLIMB_TICKS);
            if (climbFactor > 0.0D) {
                newDirection = new Vec3d(
                        newDirection.x,
                        newDirection.y + BOOMERANG_CLIMB_SLOPE_PER_TICK * climbFactor,
                        newDirection.z
                ).normalize();
            }

            setVelocity(newDirection.multiply(speed));
            velocityDirty = true;

            // Bank leans in gradually as the outbound turn tightens, flowing
            // into the lay-over at the top of the loop.
            float bankScale = MathHelper.lerp(
                    Math.min(1.0F, ticksInAir / (float) BOOMERANG_MAX_OUTBOUND_TICKS), 0.45F, 0.75F);
            return -curveDirection * MAX_BANK_DEGREES * bankScale;
        }

        if (owner == null) {
            startRecall();
            return 0.0F;
        }

        Vec3d toOwner = owner.getBoundingBox().getCenter().subtract(getPos());
        if (toOwner.length() <= BOOMERANG_CATCH_DISTANCE) {
            // Fly straight into the owner's hand — no recall-state switch, so
            // there is no visual snap at the end of the loop.
            deliverToOwner(owner);
            return 0.0F;
        }

        // Raise the thrower's arm for the catch as the scythe comes home.
        if (!catchArmRaised && toOwner.length() < CATCH_POSE_DISTANCE) {
            catchArmRaised = true;
            HurlingBackSlotHelper.markMatchingSourceRecalling(owner, getStack());
        }

        // Swing around and home back onto the owner along the same curve side.
        // The ease-in floor keeps the turn rate continuous with the tightened
        // outbound arc (~8°/tick) so the flip-over has no visible kink, and a
        // gentle gravity sag makes the return dip while far and swoop up into
        // the catch.
        boomerangReturnTicks++;
        double turnScale = MathHelper.clamp(boomerangReturnTicks / 12.0D, 0.5D, 1.0D);
        double distanceHome = toOwner.length();
        double sag = Math.min(RETURN_SAG_MAX, distanceHome * RETURN_SAG_PER_BLOCK);
        Vec3d aimPoint = owner.getBoundingBox().getCenter().subtract(0.0D, sag, 0.0D);
        float bank = steerAlongCurve(aimPoint, velocity, speed, turnScale, false);

        // Speed shaping across the return: drift-scrub into the apex of the
        // flip, accelerate back out of the turn, then ease gently into the
        // catch over the last stretch.
        Vec3d flightVelocity = getVelocity();
        double flightSpeed = flightVelocity.length();
        double shapedSpeed = flightSpeed;
        if (distanceHome < HOVER_BACK_DISTANCE) {
            shapedSpeed = Math.max(HOVER_BACK_MIN_SPEED, flightSpeed * HOVER_BACK_BLEED);
        } else if (boomerangReturnTicks <= DRIFT_SCRUB_TICKS) {
            shapedSpeed = Math.max(DRIFT_MIN_SPEED, flightSpeed * DRIFT_SCRUB);
        } else if (boomerangReturnTicks <= DRIFT_EXIT_TICKS) {
            shapedSpeed = Math.min(DRIFT_EXIT_SPEED, Math.max(flightSpeed, flightSpeed * DRIFT_EXIT_ACCEL));
        }
        if (flightSpeed > 1.0E-4D && Math.abs(shapedSpeed - flightSpeed) > 1.0E-4D) {
            setVelocity(flightVelocity.multiply(shapedSpeed / flightSpeed));
            velocityDirty = true;
        }

        // Lay over across the top of the loop: deepest right at the flip,
        // easing back to the normal bank as the return settles.
        float layOver = 1.0F + LAY_OVER_BOOST * Math.max(0.0F, 1.0F - boomerangReturnTicks / (float) LAY_OVER_FADE_TICKS);
        return MathHelper.clamp(bank * layOver, -LAY_OVER_MAX_BANK_DEGREES, LAY_OVER_MAX_BANK_DEGREES);
    }

    /**
     * Eased steering toward {@code aimPoint} along the curve side. The aim is
     * offset sideways by up to {@link #MAX_CURVE_OFFSET_DEGREES}, tapering to a
     * dead-on aim inside {@link #CURVE_CONVERGE_DISTANCE} blocks so the final
     * approach actually connects. Each tick the heading turns by a fraction of
     * the remaining correction ({@link #TURN_EASING}) — an ease-out.
     * {@code turnScale} (0..1, smoothstepped) eases the whole turn in, used
     * for the boomerang turnaround.
     *
     * <p>{@code terminalFinish} selects the profile: enemy homing (true) turns
     * harder and corrects fully as it closes so strafing targets get hit;
     * the boomerang return (false) keeps one gentle constant profile — the
     * aggressive finish snapping at the owner is what caused the mid-return
     * and pre-catch twitches.</p>
     */
    private float steerAlongCurve(Vec3d aimPoint, Vec3d velocity, double speed, double turnScale, boolean terminalFinish) {
        Vec3d toAim = aimPoint.subtract(getPos());
        double distance = toAim.length();
        if (distance < 0.01D) return 0.0F;

        float offsetDegrees = (float) Math.min(MAX_CURVE_OFFSET_DEGREES,
                Math.max(0.0D, distance - CURVE_CONVERGE_DISTANCE) * 7.0D);
        Vec3d desired = toAim.multiply(1.0D / distance)
                .rotateY((float) Math.toRadians(offsetDegrees * curveDirection));

        Vec3d current = velocity.multiply(1.0D / speed);

        double closeness = MathHelper.clamp((CLOSE_TURN_RANGE - distance) / CLOSE_TURN_RANGE, 0.0D, 1.0D);
        // The return profile gets a gentler, shorter-range version of the
        // terminal assist: at hover speed its base turn radius (~5 blocks) is
        // wider than the catch radius, so without this it orbits the owner.
        double catchCloseness = MathHelper.clamp((RETURN_CATCH_RANGE - distance) / RETURN_CATCH_RANGE, 0.0D, 1.0D);
        double maxTurnRadians = terminalFinish
                ? Math.toRadians(MathHelper.lerp(closeness, MAX_TURN_DEGREES_PER_TICK, TERMINAL_TURN_DEGREES_PER_TICK))
                : Math.toRadians(MathHelper.lerp(catchCloseness, RETURN_TURN_DEGREES_PER_TICK, RETURN_CATCH_TURN_DEGREES));

        double eased = turnScale * turnScale * (3.0D - 2.0D * turnScale);
        double angle = Math.acos(MathHelper.clamp(current.dotProduct(desired), -1.0D, 1.0D));
        // Ease-out far away; enemy homing additionally corrects fully when
        // close, since the proportional turn alone converges asymptotically
        // and would keep a residual error wider than a player hitbox.
        double effectiveEasing = terminalFinish
                ? MathHelper.lerp(closeness, TURN_EASING, 1.0D)
                : MathHelper.lerp(catchCloseness, TURN_EASING, 1.0D);
        double turnRadians = Math.min(angle * effectiveEasing, maxTurnRadians) * eased;
        Vec3d newDirection = rotateToward(current, desired, turnRadians);

        // A touch of realism: hard turns bleed a little speed. The return
        // profile's floor sits lower so the hover-back bleed isn't fought.
        double turnFraction = maxTurnRadians > 0.0D ? turnRadians / maxTurnRadians : 0.0D;
        double minSpeed = terminalFinish ? MIN_HOMING_SPEED : HOVER_BACK_MIN_SPEED;
        double newSpeed = Math.max(speed * (1.0D - 0.05D * turnFraction), minSpeed);

        newDirection = skidAlongWalls(newDirection, newSpeed, distance);

        setVelocity(newDirection.multiply(newSpeed));
        velocityDirty = true;
        setNoGravity(true);

        return -curveDirection * MAX_BANK_DEGREES * (offsetDegrees / MAX_CURVE_OFFSET_DEGREES);
    }

    /**
     * Wall skid: while the flight is steered (homing or the return loop), a
     * wall in the near path deflects the heading so the scythe slides along
     * it instead of slamming in and sticking. The deflection strengthens as
     * the wall gets closer. Disabled on the final approach to the aim point so
     * a target hugging a wall can still be hit.
     */
    private Vec3d skidAlongWalls(Vec3d direction, double speed, double distanceToAim) {
        if (distanceToAim < CURVE_CONVERGE_DISTANCE) return direction;

        double lookahead = Math.max(2.0D, speed * 3.0D);
        Vec3d start = getPos();
        BlockHitResult hit = getWorld().raycast(new RaycastContext(
                start,
                start.add(direction.multiply(lookahead)),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                this
        ));
        if (hit.getType() == HitResult.Type.MISS) return direction;

        Vec3d normal = Vec3d.of(hit.getSide().getVector());
        double into = direction.dotProduct(normal);
        if (into >= 0.0D) return direction;

        double urgency = 1.0D - MathHelper.clamp(start.distanceTo(hit.getPos()) / lookahead, 0.0D, 1.0D);
        Vec3d slide = direction.subtract(normal.multiply(into)).add(normal.multiply(0.08D * urgency));
        Vec3d adjusted = direction.lerp(slide, Math.min(1.0D, 0.35D + 0.65D * urgency));
        return adjusted.lengthSquared() < 1.0E-6D ? direction : adjusted.normalize();
    }

    /** Rotates {@code from} toward {@code to} by at most {@code maxRadians} (both unit vectors). */
    private static Vec3d rotateToward(Vec3d from, Vec3d to, double maxRadians) {
        double dot = MathHelper.clamp(from.dotProduct(to), -1.0D, 1.0D);
        double angle = Math.acos(dot);
        if (angle <= maxRadians) return to;

        Vec3d axis = from.crossProduct(to);
        if (axis.lengthSquared() < 1.0E-8D) return from;

        return rotateAround(from, axis.normalize(), maxRadians);
    }

    /** Rodrigues rotation of {@code v} around unit {@code axis} by {@code radians}. */
    private static Vec3d rotateAround(Vec3d v, Vec3d axis, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return v.multiply(cos)
                .add(axis.crossProduct(v).multiply(sin))
                .add(axis.multiply(axis.dotProduct(v) * (1.0D - cos)));
    }

    /** Interpolated sideways bank angle for rendering the curved flight. */
    public float getRenderBankRoll(float tickDelta) {
        return MathHelper.lerp(tickDelta, prevClientBankRoll, clientBankRoll);
    }

    private void holdPinnedEntity(LivingEntity pinned) {
        Vec3d holdPosition = getCurrentPinnedEntityPosition();
        float lockedBodyYaw = getPinnedBodyYaw();
        float clampedHeadYaw = clampPinnedHeadYaw(pinned.getYaw());
        float clampedPitch = clamp(pinned.getPitch(), -80.0F, 80.0F);
        boolean groundPin = isGroundPin();

        pinned.setVelocity(Vec3d.ZERO);
        pinned.fallDistance = 0.0F;
        pinned.setSprinting(false);
        pinned.setSneaking(false);
        pinned.setSwimming(groundPin);
        pinned.setJumping(false);
        pinned.setNoGravity(true);
        pinned.noClip = true;
        pinned.setYaw(clampedHeadYaw);
        pinned.setPitch(clampedPitch);
        pinned.prevYaw = clampedHeadYaw;
        pinned.prevPitch = clampedPitch;
        pinned.bodyYaw = lockedBodyYaw;
        pinned.prevBodyYaw = lockedBodyYaw;
        pinned.headYaw = clampedHeadYaw;
        pinned.prevHeadYaw = clampedHeadYaw;

        HurlingPinning.updatePinnedPosition(pinned, holdPosition);

        // Ground pins hold the target flat in the crawl pose.
        if (groundPin) {
            pinned.setPose(EntityPose.SWIMMING);
        }

        if (pinned instanceof PlayerEntity player) {
            // Players keep control of their head within the configured clamps;
            // only the body is locked against the wall.
            float playerHeadYaw = HurlingPinning.clampPinnedHeadYaw(player, player.getYaw());
            float playerPitch = HurlingPinning.clampPinnedHeadPitch(player.getPitch());
            float playerBodyYaw = HurlingPinning.getPinnedBodyYaw(player);

            player.refreshPositionAndAngles(holdPosition.x, holdPosition.y, holdPosition.z, playerHeadYaw, playerPitch);
            player.bodyYaw = playerBodyYaw;
            player.prevBodyYaw = playerBodyYaw;
            player.headYaw = playerHeadYaw;
            player.prevHeadYaw = playerHeadYaw;
        } else {
            pinned.refreshPositionAndAngles(holdPosition.x, holdPosition.y, holdPosition.z, clampedHeadYaw, clampedPitch);
        }
        if (pinned instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.setVelocity(Vec3d.ZERO);
        }
    }

    private Vec3d getCurrentPinnedEntityPosition() {
        if (breakFreeJitterTicksRemaining <= 0) {
            return pinnedEntityPosition;
        }

        double amount = HurlingConfig.get().pinning.breakFreeJitterDistance;
        if (amount <= 0.0D) {
            return pinnedEntityPosition;
        }

        Direction face = getStuckFace();
        Vec3d outward = Vec3d.of(face.getVector()).normalize();
        double pulse = ((breakFreeJitterTicksRemaining & 1) == 0 ? 1.0D : 0.35D);
        return pinnedEntityPosition.add(outward.multiply(amount * pulse));
    }

    private void removeDeadPinnedEntities() {
        boolean changed = false;

        for (LivingEntity entity : new ArrayList<>(pinnedEntities)) {
            if (entity == null) continue;

            UUID uuid = entity.getUuid();
            boolean loggedOutPinnedPlayer = entity instanceof ServerPlayerEntity && entity.isRemoved() && entity.getHealth() > 0.0F;

            if (loggedOutPinnedPlayer) {
                // Keep the pin for players who log out while pinned; it is
                // restored when they reconnect (HurlingPinnedPlayerPersistence).
                HurlingPinnedPlayerPersistence.rememberOfflinePin(entity, this, pinnedEntityPosition);
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                if (!pinnedEntityUuids.contains(uuid)) {
                    pinnedEntityUuids.add(uuid);
                }
                changed = true;
                continue;
            }

            if (entity.isRemoved() || !entity.isAlive()) {
                HurlingPinning.unregisterPinned(entity, this);
                entity.setVelocity(Vec3d.ZERO);
                entity.fallDistance = 0.0F;
                entity.setNoGravity(false);
                entity.noClip = false;
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                pinnedEntityUuids.remove(uuid);
                changed = true;
            }
        }

        if (!changed || !pinnedEntities.isEmpty()) return;

        this.dataTracker.set(PINNED_ENTITY_ID, -1);

        if (!pinnedEntityUuids.isEmpty()) {
            // Offline pinned players remain; hold position until they resolve.
            this.dataTracker.set(PINNED, true);
            setRenderState(RENDER_STATE_PINNED);
            updatePinningWeaponPositionFromConfig();
            freezeInPlace();
        } else {
            parkInWallAfterPinnedTargetGone();
        }
    }

    private void parkInWallAfterPinnedTargetGone() {
        HurlingPinning.unregisterWeapon(this);
        pinnedEntities.clear();
        pinnedEntityUuids.clear();
        pinnedEscapeJumps.clear();
        breakFreeJitterTicksRemaining = 0;
        this.dataTracker.set(PINNED, false);
        this.dataTracker.set(PINNED_ENTITY_ID, -1);
        this.inGround = true;
        this.inGroundTime = 0;
        this.recallDelay = Integer.MAX_VALUE;
        this.pickupType = PickupPermission.DISALLOWED;
        setRenderState(RENDER_STATE_STUCK);
        freezeInPlace();
    }

    private float getPinnedBodyYaw() {
        return switch (getStuckFace()) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> getYaw();
        };
    }

    public float getPinnedBodyYawLocked() {
        return getPinnedBodyYaw();
    }

    public float clampPinnedHeadYaw(float requestedYaw) {
        float bodyYaw = getPinnedBodyYaw();
        float maxHeadTurn = (float) HurlingConfig.get().pinning.maximumPinnedHeadTurnDegrees;
        float wrappedDelta = MathHelper.wrapDegrees(requestedYaw - bodyYaw);
        return bodyYaw + MathHelper.clamp(wrappedDelta, -maxHeadTurn, maxHeadTurn);
    }

    public int getPinnedEntityId() {
        return this.dataTracker.get(PINNED_ENTITY_ID);
    }

    public boolean isClientPinnedEntity(LivingEntity entity) {
        return entity != null && hasPinnedEntities() && getPinnedEntityId() == entity.getId();
    }

    private void snapClientToAnchor() {
        Vec3d anchor = getAnchoredPosition();
        if (anchor.equals(Vec3d.ZERO)) return;

        double dx = getX() - anchor.x;
        double dy = getY() - anchor.y;
        double dz = getZ() - anchor.z;
        if ((dx * dx) + (dy * dy) + (dz * dz) > 1.0E-7D) {
            setPos(anchor.x, anchor.y, anchor.z);
        }

        prevX = anchor.x;
        prevY = anchor.y;
        prevZ = anchor.z;
        lastRenderX = anchor.x;
        lastRenderY = anchor.y;
        lastRenderZ = anchor.z;
        setVelocity(Vec3d.ZERO);
        setNoGravity(true);
        setNoClip(true);
        velocityDirty = true;
    }

    private void setAnchoredPosition(Vec3d position) {
        if (position == null) return;

        setPos(position.x, position.y, position.z);
        prevX = position.x;
        prevY = position.y;
        prevZ = position.z;
        lastRenderX = position.x;
        lastRenderY = position.y;
        lastRenderZ = position.z;
        this.dataTracker.set(ANCHOR_X, (float) position.x);
        this.dataTracker.set(ANCHOR_Y, (float) position.y);
        this.dataTracker.set(ANCHOR_Z, (float) position.z);
        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
    }

    private Vec3d getAnchoredPosition() {
        return new Vec3d(this.dataTracker.get(ANCHOR_X), this.dataTracker.get(ANCHOR_Y), this.dataTracker.get(ANCHOR_Z));
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int interpolationSteps, boolean interpolate) {
        // In frozen states (stuck/pinned) the anchor logic owns the position;
        // large errors (teleports, deflect bounces) snap directly. Everything
        // else eases in over a few ticks instead of snapping.
        if (!getWorld().isClient
                || shouldFreezeClientWithoutProjectileTick()
                || squaredDistanceTo(x, y, z) > 16.0D) {
            super.updateTrackedPositionAndAngles(x, y, z, yaw, pitch, interpolationSteps, interpolate);
            hasPacketTarget = false;
            return;
        }

        packetTargetX = x;
        packetTargetY = y;
        packetTargetZ = z;
        hasPacketTarget = true;
    }

    private void tickClientRenderState() {
        if (hasPacketTarget) {
            double errorX = packetTargetX - getX();
            double errorY = packetTargetY - getY();
            double errorZ = packetTargetZ - getZ();
            if ((errorX * errorX) + (errorY * errorY) + (errorZ * errorZ) < 1.0E-6D) {
                hasPacketTarget = false;
            } else {
                setPos(getX() + errorX * 0.4D, getY() + errorY * 0.4D, getZ() + errorZ * 0.4D);
            }
        }

        prevClientBankRoll = clientBankRoll;

        if (isReturningRenderState()) {
            recallRenderTicks++;

            // The recall renders with the same components as flight, driven
            // to rest smoothly: the bank eases out (the tracked value was
            // zeroed server-side, following it would snap)...
            clientBankRoll *= 0.8F;
            if (Math.abs(clientBankRoll) < 0.5F) clientBankRoll = 0.0F;

            // ...and the spin momentum winds down, then settles onto the
            // flat handle-first rest angle instead of freezing mid-rotation.
            // prevReturnSpin lets the renderer interpolate BOTH phases: the
            // settle moves up to 14 degrees per tick with no velocity for
            // getReturnSpin to extrapolate from, which read as a twitch.
            prevReturnSpin = spin;
            spin = (spin + returnSpinVelocity) % 360.0F;
            returnSpinVelocity *= 0.82F;
            if (Math.abs(returnSpinVelocity) < 6.0F) {
                returnSpinVelocity = 0.0F;
                float toRest = MathHelper.wrapDegrees(RECALL_REST_SPIN_DEGREES - spin);
                spin += MathHelper.clamp(toRest * 0.25F, -14.0F, 14.0F);
            }

            setNoGravity(true);
            setNoClip(true);
            return;
        }

        clientBankRoll = this.dataTracker.get(BANK_ROLL);

        if (hasPinnedEntities() || getRenderState() == RENDER_STATE_PINNED) {
            snapClientToAnchor();
            freezeInPlace();
            return;
        }

        if (isStuckRenderState()) {
            snapClientToAnchor();
            freezeInPlace();
            return;
        }

        spin = (spin + HurlingConfig.get().throwing.spinDegreesPerTick) % 360f;
    }

    private PlayerEntity getReturningOwner() {
        Entity owner = getOwner();
        if (owner instanceof PlayerEntity player) {
            return player;
        }

        if (ownerUuid != null && getWorld() instanceof ServerWorld serverWorld) {
            return serverWorld.getServer().getPlayerManager().getPlayer(ownerUuid);
        }

        return null;
    }

    public boolean isPlayerPinned(PlayerEntity player) {
        return isEntityPinned(player);
    }

    public boolean isEntityPinned(LivingEntity entity) {
        return pinnedEntities.contains(entity);
    }

    public boolean isOwnedBy(PlayerEntity player) {
        if (player == null) return false;
        Entity owner = getOwner();
        if (owner == player) return true;
        if (owner != null && owner.getUuid().equals(player.getUuid())) return true;
        return ownerUuid != null && ownerUuid.equals(player.getUuid());
    }

    public boolean hasPinnedEntities() {
        return this.dataTracker.get(PINNED);
    }

    public boolean isInGround() {
        return inGround;
    }

    public float getSpin(float tickDelta) {
        float spinSpeed = HurlingConfig.get().throwing.spinDegreesPerTick;
        return (inGround || recalling) ? spin : (spin + (spinSpeed * tickDelta)) % 360f;
    }

    public Direction getStuckFace() {
        return Direction.byId(this.dataTracker.get(STUCK_FACE));
    }

    public float getStuckYaw() {
        return this.dataTracker.get(STUCK_YAW);
    }

    public float getStuckPitch() {
        return this.dataTracker.get(STUCK_PITCH);
    }

    public float getStuckRoll() {
        return this.dataTracker.get(STUCK_ROLL);
    }

    public boolean isRecalling() {
        return recalling || getRenderState() == RENDER_STATE_RETURNING;
    }

    public boolean isReturningRenderState() {
        return getRenderState() == RENDER_STATE_RETURNING || recalling;
    }

    public boolean isStuckRenderState() {
        int state = getRenderState();
        return state == RENDER_STATE_STUCK || (inGround && state != RENDER_STATE_PINNED && state != RENDER_STATE_RETURNING);
    }

    public boolean isPinnedRenderState() {
        return getRenderState() == RENDER_STATE_PINNED || hasPinnedEntities();
    }

    public float getReturnSpin(float tickDelta) {
        // Interpolate across the tick step (wrapped, so the 360-degree
        // rollover doesn't spin the model backwards for one frame).
        return prevReturnSpin + MathHelper.wrapDegrees(spin - prevReturnSpin) * tickDelta;
    }

    public float getRecallRenderProgress(float tickDelta) {
        if (!isReturningRenderState()) return 0.0F;
        return MathHelper.clamp((recallRenderTicks + tickDelta) / 8.0F, 0.0F, 1.0F);
    }

    public float getReturnStartYaw() {
        return this.dataTracker.get(RETURN_START_YAW);
    }

    public float getReturnStartPitch() {
        return this.dataTracker.get(RETURN_START_PITCH);
    }

    public float getReturnStartRoll() {
        return this.dataTracker.get(RETURN_START_ROLL);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound tag) {
        super.writeCustomDataToNbt(tag);
        tag.put("Item", stack.writeNbt(new NbtCompound()));
        tag.putBoolean("InGround", inGround);
        tag.putBoolean("Pinned", this.dataTracker.get(PINNED));
        tag.putBoolean("Recalling", recalling);
        tag.putInt("RecallDelay", recallDelay);
        tag.putInt("TicksInAir", ticksInAir);
        tag.putInt("RecallRenderTicks", recallRenderTicks);
        tag.putInt("StuckFace", this.dataTracker.get(STUCK_FACE));
        tag.putFloat("StuckYaw", this.dataTracker.get(STUCK_YAW));
        tag.putFloat("StuckPitch", this.dataTracker.get(STUCK_PITCH));
        tag.putFloat("StuckRoll", this.dataTracker.get(STUCK_ROLL));
        tag.putFloat("ReturnStartYaw", this.dataTracker.get(RETURN_START_YAW));
        tag.putFloat("ReturnStartPitch", this.dataTracker.get(RETURN_START_PITCH));
        tag.putFloat("ReturnStartRoll", this.dataTracker.get(RETURN_START_ROLL));
        tag.putInt("ReturnSlot", returnHotbarSlot);
        tag.putFloat("Spin", spin);
        tag.putInt("RenderState", getRenderState());
        tag.putInt("CurveDirection", curveDirection);
        tag.putBoolean("BoomerangReturning", boomerangReturning);
        if (!carriedStacks.isEmpty()) {
            NbtList carriedList = new NbtList();
            for (ItemStack carried : carriedStacks) {
                carriedList.add(carried.writeNbt(new NbtCompound()));
            }
            tag.put("CarriedStacks", carriedList);
        }
        tag.putInt("CarriedExperience", carriedExperience);
        tag.putBoolean("PinnedSomethingThisThrow", pinnedSomethingThisThrow);
        tag.putFloat("BankRoll", this.dataTracker.get(BANK_ROLL));
        if (lockedTargetUuid != null) tag.putUuid("LockedTarget", lockedTargetUuid);
        tag.putInt("PinnedWallHeight", pinnedWallHeight);
        tag.putDouble("PinnedHeightFraction", pinnedHeightFraction);
        tag.putDouble("PinnedEntityX", pinnedEntityPosition.x);
        tag.putDouble("PinnedEntityY", pinnedEntityPosition.y);
        tag.putDouble("PinnedEntityZ", pinnedEntityPosition.z);
        tag.putDouble("ScytheLoosenDistance", weaponLoosenDistance);
        Vec3d anchor = getAnchoredPosition();
        tag.putDouble("AnchorX", anchor.x);
        tag.putDouble("AnchorY", anchor.y);
        tag.putDouble("AnchorZ", anchor.z);
        if (!pinnedEntityUuids.isEmpty()) {
            NbtList pinnedList = new NbtList();
            for (UUID uuid : pinnedEntityUuids) {
                NbtCompound pinnedTag = new NbtCompound();
                pinnedTag.putUuid("UUID", uuid);
                pinnedList.add(pinnedTag);
            }
            tag.put("PinnedEntityUuids", pinnedList);
        }
        if (ownerUuid != null) tag.putUuid("CataclysmOwner", ownerUuid);
        if (stuckPos != null) tag.putLong("StuckPos", stuckPos.asLong());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound tag) {
        super.readCustomDataFromNbt(tag);
        if (tag.contains("Item")) {
            ItemStack loadedStack = ItemStack.fromNbt(tag.getCompound("Item"));
            if (!loadedStack.isEmpty()) {
                setThrownStack(loadedStack);
            }
        }
        inGround = tag.getBoolean("InGround");
        this.dataTracker.set(PINNED, tag.getBoolean("Pinned"));
        recalling = tag.getBoolean("Recalling");
        recallDelay = tag.getInt("RecallDelay");
        ticksInAir = tag.getInt("TicksInAir");
        recallRenderTicks = tag.contains("RecallRenderTicks") ? tag.getInt("RecallRenderTicks") : 0;
        this.dataTracker.set(STUCK_FACE, tag.contains("StuckFace") ? tag.getInt("StuckFace") : Direction.UP.getId());
        this.dataTracker.set(STUCK_YAW, tag.getFloat("StuckYaw"));
        this.dataTracker.set(STUCK_PITCH, tag.getFloat("StuckPitch"));
        this.dataTracker.set(STUCK_ROLL, tag.getFloat("StuckRoll"));
        this.dataTracker.set(RETURN_START_YAW, tag.contains("ReturnStartYaw") ? tag.getFloat("ReturnStartYaw") : tag.getFloat("StuckYaw"));
        this.dataTracker.set(RETURN_START_PITCH, tag.contains("ReturnStartPitch") ? tag.getFloat("ReturnStartPitch") : tag.getFloat("StuckPitch"));
        this.dataTracker.set(RETURN_START_ROLL, tag.contains("ReturnStartRoll") ? tag.getFloat("ReturnStartRoll") : tag.getFloat("StuckRoll"));
        returnHotbarSlot = tag.contains("ReturnSlot") ? tag.getInt("ReturnSlot") : -1;
        spin = tag.contains("Spin") ? tag.getFloat("Spin") : 0f;
        if (tag.contains("RenderState")) {
            setRenderState(tag.getInt("RenderState"));
        } else if (recalling) {
            setRenderState(RENDER_STATE_RETURNING);
        } else if (this.dataTracker.get(PINNED)) {
            setRenderState(RENDER_STATE_PINNED);
        } else if (inGround) {
            setRenderState(RENDER_STATE_STUCK);
        } else {
            setRenderState(RENDER_STATE_FLYING);
        }
        curveDirection = tag.getInt("CurveDirection");
        boomerangReturning = tag.getBoolean("BoomerangReturning");
        carriedStacks.clear();
        if (tag.contains("CarriedStacks", NbtElement.LIST_TYPE)) {
            NbtList carriedList = tag.getList("CarriedStacks", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < carriedList.size(); i++) {
                ItemStack carried = ItemStack.fromNbt(carriedList.getCompound(i));
                if (!carried.isEmpty()) carriedStacks.add(carried);
            }
        }
        carriedExperience = tag.getInt("CarriedExperience");
        pinnedSomethingThisThrow = tag.getBoolean("PinnedSomethingThisThrow");
        this.dataTracker.set(BANK_ROLL, tag.getFloat("BankRoll"));
        lockedTargetUuid = tag.containsUuid("LockedTarget") ? tag.getUuid("LockedTarget") : null;
        pinnedWallHeight = tag.contains("PinnedWallHeight") ? tag.getInt("PinnedWallHeight") : 2;
        pinnedHeightFraction = tag.contains("PinnedHeightFraction") ? tag.getDouble("PinnedHeightFraction") : 1.0D;
        if (tag.contains("PinnedEntityX") && tag.contains("PinnedEntityY") && tag.contains("PinnedEntityZ")) {
            pinnedEntityPosition = new Vec3d(tag.getDouble("PinnedEntityX"), tag.getDouble("PinnedEntityY"), tag.getDouble("PinnedEntityZ"));
            if (this.dataTracker.get(PINNED)) {
                setSyncedPinnedPosition(pinnedEntityPosition);
            }
        }
        weaponLoosenDistance = tag.contains("ScytheLoosenDistance") ? tag.getDouble("ScytheLoosenDistance") : 0.0D;
        if (tag.contains("AnchorX") && tag.contains("AnchorY") && tag.contains("AnchorZ")) {
            this.dataTracker.set(ANCHOR_X, (float) tag.getDouble("AnchorX"));
            this.dataTracker.set(ANCHOR_Y, (float) tag.getDouble("AnchorY"));
            this.dataTracker.set(ANCHOR_Z, (float) tag.getDouble("AnchorZ"));
        }
        pinnedEntityUuids.clear();
        if (tag.contains("PinnedEntityUuids", NbtElement.LIST_TYPE)) {
            NbtList pinnedList = tag.getList("PinnedEntityUuids", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < pinnedList.size(); i++) {
                NbtCompound pinnedTag = pinnedList.getCompound(i);
                if (pinnedTag.containsUuid("UUID")) {
                    pinnedEntityUuids.add(pinnedTag.getUuid("UUID"));
                }
            }
        }
        if (tag.containsUuid("CataclysmOwner")) ownerUuid = tag.getUuid("CataclysmOwner");
        if (tag.contains("StuckPos")) stuckPos = BlockPos.fromLong(tag.getLong("StuckPos"));
    }

    @Override
    public void cataclysm$restorePinnedPlayer(ServerPlayerEntity player, Vec3d position) {
        if (player == null || getWorld().isClient || isRemoved()) return;

        UUID uuid = player.getUuid();
        if (!pinnedEntities.contains(player)) {
            pinnedEntities.add(player);
        }
        if (!pinnedEntityUuids.contains(uuid)) {
            pinnedEntityUuids.add(uuid);
        }

        pinnedEscapeJumps.putIfAbsent(uuid, 0);
        pinnedEntityPosition = position == null ? player.getPos() : position;
        breakFreeJitterTicksRemaining = 0;

        this.dataTracker.set(PINNED, true);
        this.dataTracker.set(PINNED_ENTITY_ID, player.getId());
        pinnedSomethingThisThrow = true;
        setRenderState(RENDER_STATE_PINNED);
        setSyncedPinnedPosition(pinnedEntityPosition);

        player.networkHandler.requestTeleport(
                pinnedEntityPosition.x, pinnedEntityPosition.y, pinnedEntityPosition.z,
                HurlingPinning.clampPinnedHeadYaw(player, player.getYaw()),
                HurlingPinning.clampPinnedHeadPitch(player.getPitch()));

        HurlingPinning.registerPinned(player, this, pinnedEntityPosition);
        holdPinnedEntity(player);
        updatePinningWeaponPositionFromConfig();
        freezeInPlace();
    }

    @Override
    public boolean cataclysm$isProtectingPinnedBlock(BlockPos pos) {
        if (pos == null || stuckPos == null || !hasPinnedEntities()) {
            return false;
        }

        int height = Math.max(1, pinnedWallHeight);
        for (int y = 0; y < height; y++) {
            if (stuckPos.up(y).equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private boolean tryResolvePinnedEntities() {
        if (pinnedEntityUuids.isEmpty() || !(getWorld() instanceof ServerWorld serverWorld)) {
            return false;
        }

        boolean resolvedAny = false;
        for (UUID uuid : new ArrayList<>(pinnedEntityUuids)) {
            Entity entity = serverWorld.getEntity(uuid);
            if (entity instanceof LivingEntity living && living.isAlive() && !pinnedEntities.contains(living)) {
                pinnedEntities.add(living);
                pinnedEscapeJumps.putIfAbsent(living.getUuid(), 0);
                HurlingPinning.registerPinned(living, this, pinnedEntityPosition);
                this.dataTracker.set(PINNED_ENTITY_ID, living.getId());
                resolvedAny = true;
            }
        }

        return resolvedAny;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);

        if (RENDER_STATE.equals(data) || PINNED.equals(data) || PINNED_ENTITY_ID.equals(data)) {
            int state = getRenderState();
            boolean pinned = this.dataTracker.get(PINNED) || state == RENDER_STATE_PINNED;

            if (state == RENDER_STATE_RETURNING) {
                if (!recalling) {
                    recalling = true;
                    recallRenderTicks = 0;
                    // Carry the flight's spin rate into the recall wind-down —
                    // but only when it WAS flying: a scythe released from a
                    // stuck/pinned state wasn't spinning, and seeding momentum
                    // there caused a phantom spin burst.
                    returnSpinVelocity = inGround ? 0.0F : HurlingConfig.get().throwing.spinDegreesPerTick;
                }
                inGround = false;
                setNoGravity(true);
                setNoClip(true);
            } else if (pinned || state == RENDER_STATE_STUCK) {
                inGround = true;
                setNoGravity(true);
                setNoClip(true);
                snapClientToAnchor();
            }
        } else if (ANCHOR_X.equals(data) || ANCHOR_Y.equals(data) || ANCHOR_Z.equals(data)) {
            if (isPinnedRenderState() || isStuckRenderState()) {
                setNoGravity(true);
                setNoClip(true);
                setVelocity(Vec3d.ZERO);
                velocityDirty = true;
            }
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient) {
            releasePinned();
            HurlingPinning.unregisterWeapon(this);

            // Destroyed before it could hand its haul over (owner died, /kill,
            // ...) — drop it here rather than deleting it. Chunk unloads don't
            // destroy, so those keep the cargo in NBT.
            if (reason.shouldDestroy()) {
                deliverCarriedPickups(null);
            }
        }
        super.remove(reason);
    }

    @Override
    public boolean doesRenderOnFire() {
        return false;
    }

    @Override
    public void onPlayerCollision(PlayerEntity player) {
        if (!isOwnedBy(player)) return;
        if (isRecalling() || hasPinnedEntities()) return;
        super.onPlayerCollision(player);
    }

    /**
     * Canonical thrown-scythe damage: melee attribute damage (including modded
     * damage attributes) plus enchantment attack damage, plus the player's base
     * fist damage. Used both when the entity is spawned and when it is reloaded
     * from NBT.
     */
    public static double getAttackDamageFromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 1.0D;

        double damage = 0.0D;
        Multimap<EntityAttribute, EntityAttributeModifier> modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
        for (EntityAttribute attribute : modifiers.keySet()) {
            if (isDamageAttribute(attribute)) {
                damage += getAttributeDamage(attribute, modifiers);
            }
        }

        damage += EnchantmentHelper.getAttackDamage(stack, EntityGroup.DEFAULT);
        return Math.max(1.0D, damage + 1.0D);
    }

    private static boolean isDamageAttribute(EntityAttribute attribute) {
        if (attribute == EntityAttributes.GENERIC_ATTACK_DAMAGE) {
            return true;
        }

        Identifier id = Registries.ATTRIBUTE.getId(attribute);
        if (id == null) {
            return false;
        }

        String path = id.getPath();
        return path.contains("attack_damage")
                || path.endsWith(".damage")
                || path.endsWith("_damage");
    }

    private static double getAttributeDamage(EntityAttribute attribute, Multimap<EntityAttribute, EntityAttributeModifier> modifiers) {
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