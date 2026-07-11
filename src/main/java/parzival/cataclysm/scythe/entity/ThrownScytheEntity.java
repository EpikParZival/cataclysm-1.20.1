package parzival.cataclysm.scythe.entity;

import com.google.common.collect.Multimap;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityGroup;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.scythe.PinnedScytheAccess;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.ScythePinnedPlayerPersistence;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ThrownScytheEntity extends PersistentProjectileEntity implements PinnedScytheAccess {
    private static final TrackedData<ItemStack> RENDER_STACK = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<Boolean> PINNED = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> STUCK_FACE = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> STUCK_YAW = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_PITCH = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_ROLL = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> RENDER_STATE = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> PINNED_ENTITY_ID = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> ANCHOR_X = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Y = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Z = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_YAW = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_PITCH = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> RETURN_START_ROLL = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> BANK_ROLL = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_X = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_Y = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PINNED_POS_Z = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final int RENDER_STATE_FLYING = 0;
    private static final int RENDER_STATE_STUCK = 1;
    private static final int RENDER_STATE_PINNED = 2;
    private static final int RENDER_STATE_RETURNING = 3;

    private static final int MAX_PIN_RANGE = 10;
    private static final double MAX_PIN_DISTANCE_SQUARED = 49.0D;
    private static final double MIN_DIRECTION_DOT = 0.15D;

    // Boomerang flight: how aggressively the scythe curves and homes.
    private static final float MAX_TURN_DEGREES_PER_TICK = 25.0F;
    private static final float TERMINAL_TURN_DEGREES_PER_TICK = 50.0F;
    private static final double CLOSE_TURN_RANGE = 8.0D;
    private static final float MAX_CURVE_OFFSET_DEGREES = 40.0F;
    private static final double CURVE_CONVERGE_DISTANCE = 3.0D;
    private static final double TURN_EASING = 0.45D;
    private static final float FREE_CURVE_DEGREES_PER_TICK = 3.0F;

    // Boomerang loop: how far the scythe flies out before swinging back.
    private static final double BOOMERANG_RANGE = 20.0D;
    private static final int BOOMERANG_MAX_OUTBOUND_TICKS = 30;
    private static final double BOOMERANG_CATCH_DISTANCE = 2.0D;
    private static final float MAX_BANK_DEGREES = 35.0F;
    private static final double MIN_HOMING_SPEED = 1.2D;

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
    private double scytheLoosenDistance = 0.0D;
    private int breakFreeJitterTicksRemaining = 0;
    private Vec3d pinnedEntityPosition = Vec3d.ZERO;
    private int pinnedWallHeight = 2;
    private double pinnedHeightFraction = 1.0D;

    /** -1 curves right (right-hand throw), +1 curves left (left-hand throw), 0 legacy/straight. */
    private int curveDirection = 0;
    private boolean boomerangReturning = false;
    private int boomerangReturnTicks = 0;
    /** Target the aim assist picked at throw time — tracked from any distance. */
    private UUID lockedTargetUuid;
    private float clientBankRoll;
    private float prevClientBankRoll;

    private int returnHotbarSlot = -1;

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, World world) {
        super(type, world);
        this.pickupType = PickupPermission.DISALLOWED;
    }

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, LivingEntity owner, ItemStack stack, World world) {
        super(type, owner, world);
        this.pickupType = PickupPermission.DISALLOWED;
        this.ownerUuid = owner.getUuid();
        if (owner instanceof PlayerEntity player) {
            this.returnHotbarSlot = player.getInventory().selectedSlot;
        }
        setThrownStack(stack);
    }

    public ThrownScytheEntity(World world, LivingEntity owner, ItemStack stack) {
        this(CataclysmEntities.THROWN_SCYTHE, owner, stack, world);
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
    public void setInitialTarget(LivingEntity target) {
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
        // attribute modifiers (DisabledThrownScytheItemStackMixin), which would
        // otherwise reduce the damage to 1 whenever the stack is already marked
        // (e.g. when reloading the entity from NBT).
        ItemStack unmarked = copy.copy();
        ScytheBackSlotHelper.clearThrownMarker(unmarked);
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

        recallDelay = 10;
        ticksInAir = 0;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        if (recalling) return;

        Entity target = hit.getEntity();
        Entity owner = getOwner();
        if (!(target instanceof LivingEntity livingTarget)) return;

        livingTarget.damage(getDamageSources().thrown(this, owner), (float) this.getDamage());

        if (!livingTarget.isAlive()) return;

        if (!attemptPin(livingTarget)) {
            startRecall();
        }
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
            Entity ownerEntity = getOwner();
            double x = ownerEntity == null ? getX() : ownerEntity.getX();
            double y = ownerEntity == null ? getY() : ownerEntity.getY();
            double z = ownerEntity == null ? getZ() : ownerEntity.getZ();
            getWorld().playSound(null, x, y, z, SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
        ScythePinnedPlayerPersistence.releaseOfflinePinsForScythe(this);

        captureReturnStartRotation();

        if (!inGround && !hasPinnedEntities()) {
            setStuckData(getStuckFace(), getYaw(), getPitch(), 0.0F);
        }

        recalling = true;
        PlayerEntity owner = getReturningOwner();
        if (!getWorld().isClient && owner != null) {
            ScytheBackSlotHelper.markMatchingSourceRecalling(owner, getStack());
        }
        releasePinned();
        setRenderState(RENDER_STATE_RETURNING);

        this.inGround = false;
        this.inGroundTime = 0;
        setNoClip(true);
        setNoGravity(true);
        pickupType = PickupPermission.DISALLOWED;

        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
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
        if (!canBePinned(entity)) return false;
        if (entity.squaredDistanceTo(getPos()) > MAX_PIN_DISTANCE_SQUARED) return false;

        Vec3d direction = getVelocity();
        if (direction.lengthSquared() < 1.0E-6D && getOwner() != null) {
            direction = entity.getPos().subtract(getOwner().getPos());
        }

        Vec3d horizontal = new Vec3d(direction.x, 0.0D, direction.z);
        if (horizontal.lengthSquared() < 1.0E-4D) return false;

        Vec3d stepDirection = horizontal.normalize();
        int wallHeight = Math.max(1, (int) Math.ceil(entity.getHeight()));

        if (tryDiagonalPin(entity, stepDirection, wallHeight)) {
            return true;
        }

        for (Direction pushDirection : getCandidatePushDirections(stepDirection)) {
            if (tryAxisPin(entity, pushDirection, wallHeight)) {
                return true;
            }
        }

        return false;
    }

    private boolean canBePinned(LivingEntity entity) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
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
        scytheLoosenDistance = 0.0D;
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
        ScythePinning.registerPinned(entity, this, pinnedEntityPosition);

        // Players must be explicitly teleported: their own client owns their
        // position, and the pin blocks its movement packets afterwards.
        if (entity instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.networkHandler.requestTeleport(
                    pinnedEntityPosition.x, pinnedEntityPosition.y, pinnedEntityPosition.z,
                    ScythePinning.clampPinnedHeadYaw(serverPlayer, serverPlayer.getYaw()),
                    ScythePinning.clampPinnedHeadPitch(serverPlayer.getPitch()));
        }

        holdPinnedEntity(entity);

        Vec3d scythePosition = scytheSurfacePosition(entity, wallPos, wallFace, pinnedEntityPosition);
        setAnchoredPosition(scythePosition);

        this.inGround = true;
        this.stuckPos = wallPos;
        pickupType = PickupPermission.DISALLOWED;

        float yaw = switch (wallFace) {
            case NORTH -> 10f;
            case SOUTH -> 190f;
            case WEST -> 95f;
            case EAST -> -85f;
            default -> getYaw();
        };
        float pitch = -5f;

        Vec3d wallNormal = Vec3d.of(wallFace.getVector()).normalize();
        Vec3d relativeScythe = scythePosition.subtract(entity.getPos());
        double side = wallNormal.crossProduct(relativeScythe).y;
        float roll = side > 0.0D ? -42f : 42f;

        setStuckData(wallFace, yaw, pitch, roll);
        this.dataTracker.set(PINNED, true);
        setRenderState(RENDER_STATE_PINNED);
        freezeInPlace();

        if (!getWorld().isClient) {
            playPinImpactEffects(entity);
        }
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
                ScythePinning.unregisterPinned(entity, this);
            }
            ScythePinning.unregisterScythe(this);
        }

        pinnedEntities.clear();
        pinnedEntityUuids.clear();
        pinnedEscapeJumps.clear();
        scytheLoosenDistance = 0.0D;
        breakFreeJitterTicksRemaining = 0;
        this.dataTracker.set(PINNED, false);
        this.dataTracker.set(PINNED_ENTITY_ID, -1);
        if (!recalling) {
            setRenderState(inGround ? RENDER_STATE_STUCK : RENDER_STATE_FLYING);
        }
        pickupType = PickupPermission.DISALLOWED;
    }


    public void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null || getWorld().isClient || !isEntityPinned(player)) return;

        // Only one escape input counts per tick, even if several packets arrive.
        UUID uuid = player.getUuid();
        Integer lastInputTick = escapeInputTicks.put(uuid, player.age);
        if (lastInputTick != null && lastInputTick == player.age) return;

        ScytheHurlingConfig.Escape escape = ScytheHurlingConfig.get().escape;
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;

        int jumpsToEscape = Math.max(1, escape.jumpsToEscape);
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
            scytheLoosenDistance = Math.min(maxLoosenDistance, scytheLoosenDistance + pinning.scytheLoosenDistancePerSound);
            scytheLoosenDistance = Math.max(scytheLoosenDistance, progress * progress * maxLoosenDistance);
            breakFreeJitterTicksRemaining = Math.max(Math.max(0, pinning.breakFreeJitterTicks), 2 + (int) Math.round(progress * 7.0D));
            updatePinnedScythePositionFromConfig();

            playBreakFreeFeedback(player, progress, escaped, escape);
        }

        if (escaped) {
            releasePinned();
            startRecall();
        }
    }

    private void playBreakFreeFeedback(PlayerEntity player, double progress, boolean escaped, ScytheHurlingConfig.Escape escape) {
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
        double inset = ScytheHurlingConfig.get().pinning.pinnedEntityWallGap;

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

    private Vec3d scytheSurfacePosition(LivingEntity entity, BlockPos wallPos, Direction wallFace, Vec3d entityPosition) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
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
        double distance = pinning.pinnedScytheDistanceFromWall + scytheLoosenDistance;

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

    private void updatePinnedScythePositionFromConfig() {
        if (!this.dataTracker.get(PINNED) || stuckPos == null) return;

        LivingEntity referenceEntity = pinnedEntities.isEmpty() ? null : pinnedEntities.get(0);
        Vec3d correctedPosition = scytheSurfacePosition(referenceEntity, stuckPos, getStuckFace(), pinnedEntityPosition);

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

        if (!getWorld().isClient && !recalling && !inGround && !hasPinnedEntities()) {
            tickBoomerangFlight();
            if (isRemoved()) return;
        }

        super.tick();

        if (getWorld().isClient) {
            tickClientRenderState();
            return;
        }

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
                updatePinnedScythePositionFromConfig();
                freezeInPlace();
                return;
            }
        }

        if (recalling) {
            PlayerEntity owner = getReturningOwner();
            if (owner != null) {
                Vec3d toOwner = owner.getEyePos().subtract(getPos());
                double distance = toOwner.length();

                if (distance > 0.1D) {
                    // Ramp the recall speed up over the first ~12 ticks so the
                    // scythe eases out of the wall instead of snapping back.
                    double ramp = MathHelper.clamp((recallRenderTicks + 1) / 12.0D, 0.22D, 1.0D);
                    double speed = Math.min(Math.min(2.0D, distance), 0.55D + (1.45D * ramp));
                    setVelocity(toOwner.normalize().multiply(speed));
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
            updatePinnedScythePositionFromConfig();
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

        spin = (spin + ScytheHurlingConfig.get().throwing.spinDegreesPerTick) % 360f;
        ticksInAir++;
        if (ticksInAir > 100) startRecall();
    }

    private boolean shouldFreezeClientWithoutProjectileTick() {
        return !isReturningRenderState() && (isPinnedRenderState() || isStuckRenderState());
    }

    /** Hands the scythe back to its owner's inventory and removes the entity. */
    private void deliverToOwner(PlayerEntity owner) {
        ItemStack returningStack = getStack().copy();
        if (returningStack.isEmpty()) returningStack = stack.copy();

        boolean placed = ScytheBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);

        if (!placed) {
            ScytheBackSlotHelper.clearThrownMarker(returningStack);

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
        if (speed < 0.4D) return;

        LivingEntity target = resolveLockedTarget();
        float targetBank = target != null
                ? steerAlongCurve(target.getBoundingBox().getCenter(), velocity, speed, 1.0D)
                : tickBoomerangFreeFlight(velocity, speed);
        if (isRemoved()) return;

        float bank = MathHelper.lerp(0.2F, this.dataTracker.get(BANK_ROLL), targetBank);
        if (targetBank == 0.0F && Math.abs(bank) < 0.5F) bank = 0.0F;
        this.dataTracker.set(BANK_ROLL, bank);
    }

    private LivingEntity resolveLockedTarget() {
        if (lockedTargetUuid == null || !(getWorld() instanceof ServerWorld serverWorld)) return null;

        Entity locked = serverWorld.getEntity(lockedTargetUuid);
        if (locked instanceof LivingEntity living && living.isAlive() && !living.isSpectator() && !isEntityPinned(living)) {
            return living;
        }
        lockedTargetUuid = null;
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
            // Outbound: gentle constant arc toward the curve side.
            boomerangReturnTicks = 0;
            setNoGravity(false);
            if (curveDirection == 0) return 0.0F;

            Vec3d newDirection = velocity.multiply(1.0D / speed)
                    .rotateY((float) Math.toRadians(FREE_CURVE_DEGREES_PER_TICK * curveDirection));
            setVelocity(newDirection.multiply(speed));
            velocityDirty = true;
            return -curveDirection * MAX_BANK_DEGREES * 0.45F;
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

        // Swing around and home back onto the owner along the same curve side.
        // The turn strength eases in over the first ~12 ticks so the flip from
        // outbound to returning is a gradual widening arc, not a visible kink.
        boomerangReturnTicks++;
        double turnScale = MathHelper.clamp(boomerangReturnTicks / 12.0D, 0.15D, 1.0D);
        return steerAlongCurve(owner.getBoundingBox().getCenter(), velocity, speed, turnScale);
    }

    /**
     * Eased steering toward {@code aimPoint} along the curve side. The aim is
     * offset sideways by up to {@link #MAX_CURVE_OFFSET_DEGREES}, tapering to a
     * dead-on aim inside {@link #CURVE_CONVERGE_DISTANCE} blocks so the final
     * approach actually connects. Each tick the heading turns by a fraction of
     * the remaining correction ({@link #TURN_EASING}) — an ease-out — capped at
     * a turn rate that rises as the scythe gets close. {@code turnScale}
     * (0..1, smoothstepped) eases the whole turn in, used for the boomerang
     * turnaround. Returns the bank angle.
     */
    private float steerAlongCurve(Vec3d aimPoint, Vec3d velocity, double speed, double turnScale) {
        Vec3d toAim = aimPoint.subtract(getPos());
        double distance = toAim.length();
        if (distance < 0.01D) return 0.0F;

        float offsetDegrees = (float) Math.min(MAX_CURVE_OFFSET_DEGREES,
                Math.max(0.0D, distance - CURVE_CONVERGE_DISTANCE) * 7.0D);
        Vec3d desired = toAim.multiply(1.0D / distance)
                .rotateY((float) Math.toRadians(offsetDegrees * curveDirection));

        Vec3d current = velocity.multiply(1.0D / speed);

        double closeness = MathHelper.clamp((CLOSE_TURN_RANGE - distance) / CLOSE_TURN_RANGE, 0.0D, 1.0D);
        double maxTurnRadians = Math.toRadians(MathHelper.lerp(closeness,
                MAX_TURN_DEGREES_PER_TICK, TERMINAL_TURN_DEGREES_PER_TICK));

        double eased = turnScale * turnScale * (3.0D - 2.0D * turnScale);
        double angle = Math.acos(MathHelper.clamp(current.dotProduct(desired), -1.0D, 1.0D));
        double turnRadians = Math.min(angle * TURN_EASING, maxTurnRadians) * eased;
        Vec3d newDirection = rotateToward(current, desired, turnRadians);

        // A touch of realism: hard turns bleed a little speed.
        double turnFraction = maxTurnRadians > 0.0D ? turnRadians / maxTurnRadians : 0.0D;
        double newSpeed = Math.max(speed * (1.0D - 0.05D * turnFraction), MIN_HOMING_SPEED);

        setVelocity(newDirection.multiply(newSpeed));
        velocityDirty = true;
        setNoGravity(true);

        return -curveDirection * MAX_BANK_DEGREES * (offsetDegrees / MAX_CURVE_OFFSET_DEGREES);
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

        pinned.setVelocity(Vec3d.ZERO);
        pinned.fallDistance = 0.0F;
        pinned.setSprinting(false);
        pinned.setSneaking(false);
        pinned.setSwimming(false);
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

        ScythePinning.updatePinnedPosition(pinned, holdPosition);

        if (pinned instanceof PlayerEntity player) {
            // Players keep control of their head within the configured clamps;
            // only the body is locked against the wall.
            float playerHeadYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
            float playerPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
            float playerBodyYaw = ScythePinning.getPinnedBodyYaw(player);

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

        double amount = ScytheHurlingConfig.get().pinning.breakFreeJitterDistance;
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
                // restored when they reconnect (ScythePinnedPlayerPersistence).
                ScythePinnedPlayerPersistence.rememberOfflinePin(entity, this, pinnedEntityPosition);
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                if (!pinnedEntityUuids.contains(uuid)) {
                    pinnedEntityUuids.add(uuid);
                }
                changed = true;
                continue;
            }

            if (entity.isRemoved() || !entity.isAlive()) {
                ScythePinning.unregisterPinned(entity, this);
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
            updatePinnedScythePositionFromConfig();
            freezeInPlace();
        } else {
            parkInWallAfterPinnedTargetGone();
        }
    }

    private void parkInWallAfterPinnedTargetGone() {
        ScythePinning.unregisterScythe(this);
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
        float maxHeadTurn = (float) ScytheHurlingConfig.get().pinning.maximumPinnedHeadTurnDegrees;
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

    private void tickClientRenderState() {
        prevClientBankRoll = clientBankRoll;
        clientBankRoll = this.dataTracker.get(BANK_ROLL);

        if (isReturningRenderState()) {
            setNoGravity(true);
            setNoClip(true);
            return;
        }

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

        spin = (spin + ScytheHurlingConfig.get().throwing.spinDegreesPerTick) % 360f;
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
        float spinSpeed = ScytheHurlingConfig.get().throwing.spinDegreesPerTick;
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
        return ScytheHurlingConfig.get().returning.spinDegreesPerTick == 0.0F
                ? spin
                : (spin + (ScytheHurlingConfig.get().returning.spinDegreesPerTick * tickDelta)) % 360f;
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
        tag.putFloat("BankRoll", this.dataTracker.get(BANK_ROLL));
        if (lockedTargetUuid != null) tag.putUuid("LockedTarget", lockedTargetUuid);
        tag.putInt("PinnedWallHeight", pinnedWallHeight);
        tag.putDouble("PinnedHeightFraction", pinnedHeightFraction);
        tag.putDouble("PinnedEntityX", pinnedEntityPosition.x);
        tag.putDouble("PinnedEntityY", pinnedEntityPosition.y);
        tag.putDouble("PinnedEntityZ", pinnedEntityPosition.z);
        tag.putDouble("ScytheLoosenDistance", scytheLoosenDistance);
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
        scytheLoosenDistance = tag.contains("ScytheLoosenDistance") ? tag.getDouble("ScytheLoosenDistance") : 0.0D;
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
        setRenderState(RENDER_STATE_PINNED);
        setSyncedPinnedPosition(pinnedEntityPosition);

        player.networkHandler.requestTeleport(
                pinnedEntityPosition.x, pinnedEntityPosition.y, pinnedEntityPosition.z,
                ScythePinning.clampPinnedHeadYaw(player, player.getYaw()),
                ScythePinning.clampPinnedHeadPitch(player.getPitch()));

        ScythePinning.registerPinned(player, this, pinnedEntityPosition);
        holdPinnedEntity(player);
        updatePinnedScythePositionFromConfig();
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
                ScythePinning.registerPinned(living, this, pinnedEntityPosition);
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
                recalling = true;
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
            ScythePinning.unregisterScythe(this);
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
