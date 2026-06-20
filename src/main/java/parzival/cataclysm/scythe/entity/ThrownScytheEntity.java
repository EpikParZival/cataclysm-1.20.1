package parzival.cataclysm.scythe.entity;

import com.google.common.collect.Multimap;
import net.minecraft.entity.Entity;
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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.index.CataclysmEntities;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ThrownScytheEntity extends PersistentProjectileEntity {
    private static final TrackedData<ItemStack> RENDER_STACK = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<Boolean> PINNED = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> STUCK_FACE = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> STUCK_YAW = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_PITCH = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> STUCK_ROLL = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> RENDER_STATE = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Optional<UUID>> PINNED_ENTITY_UUID = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Boolean> HAS_ANCHOR = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Float> ANCHOR_X = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Y = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> ANCHOR_Z = DataTracker.registerData(ThrownScytheEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final int RENDER_STATE_FLYING = 0;
    private static final int RENDER_STATE_STUCK = 1;
    private static final int RENDER_STATE_PINNED = 2;
    private static final int RENDER_STATE_RETURNING = 3;

    private static final int MAX_PIN_RANGE = 8;
    private static final double MAX_PIN_DISTANCE_SQUARED = 49.0D;
    private static final double MIN_DIRECTION_DOT = 0.15D;

    private ItemStack stack = ItemStack.EMPTY;
    private UUID ownerUuid;
    private float spin;

    private boolean inGround = false;
    private BlockPos stuckPos;

    private boolean recalling = false;
    private int recallDelay = 0;
    private int ticksInAir = 0;

    private final List<LivingEntity> pinnedEntities = new ArrayList<>();
    private final List<UUID> pinnedEntityUuids = new ArrayList<>();
    private final Map<UUID, Integer> pinnedEscapeJumps = new HashMap<>();
    private final Map<UUID, Float> pinnedBodyYaws = new HashMap<>();
    private final Map<UUID, Integer> pinnedJitterTicks = new HashMap<>();
    private int pendingPinnedResolveTicks = 0;
    private double pinnedLoosenOffset = 0.0D;
    private Vec3d pinnedEntityPosition = Vec3d.ZERO;
    private int pinnedWallHeight = 2;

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
        this.dataTracker.startTracking(PINNED_ENTITY_UUID, Optional.empty());
        this.dataTracker.startTracking(HAS_ANCHOR, false);
        this.dataTracker.startTracking(ANCHOR_X, 0.0F);
        this.dataTracker.startTracking(ANCHOR_Y, 0.0F);
        this.dataTracker.startTracking(ANCHOR_Z, 0.0F);
    }

    private void setThrownStack(ItemStack thrownStack) {
        ItemStack copy = thrownStack.copy();
        copy.setCount(1);
        this.stack = copy;
        this.dataTracker.set(RENDER_STACK, copy);
        this.setDamage(getAttackDamageFromStack(copy));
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

        recalling = true;
        releasePinned();
        setRenderState(RENDER_STATE_RETURNING);

        this.inGround = false;
        this.inGroundTime = 0;
        clearAnchor();
        setNoClip(true);
        setNoGravity(true);
        pickupType = PickupPermission.DISALLOWED;

        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
        ticksInAir = 0;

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
        pinnedJitterTicks.put(entity.getUuid(), 0);
        pinnedBodyYaws.put(entity.getUuid(), yawForWallFace(wallFace));
        if (!pinnedEntityUuids.contains(entity.getUuid())) {
            pinnedEntityUuids.add(entity.getUuid());
        }
        pendingPinnedResolveTicks = 0;
        pinnedLoosenOffset = 0.0D;

        this.pinnedWallHeight = wallHeight;
        this.pinnedEntityPosition = flushPositionAgainstWall(entity, wallPos, wallFace);
        this.dataTracker.set(PINNED_ENTITY_UUID, Optional.of(entity.getUuid()));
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
    }

    public void releasePinned() {
        for (LivingEntity pinned : pinnedEntities) {
            if (pinned != null) {
                pinned.setNoGravity(false);
                pinned.setVelocity(Vec3d.ZERO);
                pinned.fallDistance = 0.0F;
            }
        }

        pinnedEntities.clear();
        pinnedEntityUuids.clear();
        pinnedEscapeJumps.clear();
        pinnedBodyYaws.clear();
        pinnedJitterTicks.clear();
        pendingPinnedResolveTicks = 0;
        pinnedLoosenOffset = 0.0D;
        this.dataTracker.set(PINNED, false);
        this.dataTracker.set(PINNED_ENTITY_UUID, Optional.empty());
        if (!recalling) {
            setRenderState(inGround ? RENDER_STATE_STUCK : RENDER_STATE_FLYING);
        }
        pickupType = PickupPermission.DISALLOWED;
    }


    public void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null || getWorld().isClient || !isEntityPinned(player)) return;

        ScytheHurlingConfig.Escape escape = ScytheHurlingConfig.get().escape;
        UUID uuid = player.getUuid();
        int jumps = Math.min(escape.jumpsToEscape, pinnedEscapeJumps.getOrDefault(uuid, 0) + 1);
        pinnedEscapeJumps.put(uuid, jumps);

        if (jumps % escape.jumpSoundInterval == 0 || jumps >= escape.jumpsToEscape) {
            int milestone = Math.max(0, (jumps / escape.jumpSoundInterval) - 1);
            float pitch = jumps >= escape.jumpsToEscape
                    ? escape.escapedNotePitch
                    : clamp(escape.firstNotePitch + (milestone * escape.notePitchStep), 0.5F, 2.0F);
            getWorld().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundCategory.PLAYERS, 0.9F, pitch);

            pinnedLoosenOffset = Math.min(escape.maximumScytheLoosenDistance, pinnedLoosenOffset + escape.scytheLoosenDistancePerSound);
            pinnedJitterTicks.put(uuid, escape.breakFreeJitterTicks);
            updatePinnedScythePositionFromConfig();
        }

        if (jumps >= escape.jumpsToEscape) {
            releasePinned();
            startRecall();
        }
    }

    public Vec3d getPinnedPositionFor(LivingEntity entity) {
        return isEntityPinned(entity) ? pinnedEntityPosition : null;
    }

    public boolean isClientTrackingPinnedEntity(LivingEntity entity) {
        if (entity == null) return false;
        Optional<UUID> pinnedUuid = this.dataTracker.get(PINNED_ENTITY_UUID);
        return pinnedUuid.isPresent() && pinnedUuid.get().equals(entity.getUuid());
    }

    public boolean enforcePinnedPlayer(ServerPlayerEntity player, float requestedYaw, float requestedPitch) {
        if (player == null || !isEntityPinned(player)) return false;
        holdPinnedPlayer(player, requestedYaw, requestedPitch);
        return true;
    }

    public void setReturnSlot(int returnSlot) {
        this.returnHotbarSlot = returnSlot;
    }

    private Vec3d flushPositionAgainstWall(LivingEntity entity, BlockPos wallPos, Direction wallFace) {
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();

        double halfWidth = entity.getWidth() / 2.0D;
        double gap = ScytheHurlingConfig.get().pinning.pinnedEntityWallGap;

        switch (wallFace) {
            case NORTH -> {
                z = wallPos.getZ() - gap - halfWidth;
                x = clamp(x, wallPos.getX() + halfWidth + 0.001D, wallPos.getX() + 1.0D - halfWidth - 0.001D);
            }
            case SOUTH -> {
                z = wallPos.getZ() + 1.0D + gap + halfWidth;
                x = clamp(x, wallPos.getX() + halfWidth + 0.001D, wallPos.getX() + 1.0D - halfWidth - 0.001D);
            }
            case WEST -> {
                x = wallPos.getX() - gap - halfWidth;
                z = clamp(z, wallPos.getZ() + halfWidth + 0.001D, wallPos.getZ() + 1.0D - halfWidth - 0.001D);
            }
            case EAST -> {
                x = wallPos.getX() + 1.0D + gap + halfWidth;
                z = clamp(z, wallPos.getZ() + halfWidth + 0.001D, wallPos.getZ() + 1.0D - halfWidth - 0.001D);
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
        double y = entityPosition.y + Math.min(pinning.pinnedScytheMaxHeightOffset, entityHeight * pinning.pinnedScytheHeightMultiplier);
        double z = entityPosition.z;
        double distance = pinning.pinnedScytheDistanceFromWall + pinnedLoosenOffset;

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

        super.tick();

        if (getWorld().isClient) {
            tickClientRenderState();
            return;
        }

        checkPinnedBlock();
        pinnedEntities.removeIf(entity -> !entity.isAlive());
        pinnedEscapeJumps.keySet().removeIf(uuid -> pinnedEntities.stream().noneMatch(entity -> entity.getUuid().equals(uuid)));
        pinnedEntityUuids.removeIf(uuid -> pinnedEntities.stream().noneMatch(entity -> entity.getUuid().equals(uuid)) && pendingPinnedResolveTicks <= 0);

        if (pinnedEntities.isEmpty() && this.dataTracker.get(PINNED)) {
            if (tryResolvePinnedEntities()) {
                pendingPinnedResolveTicks = 0;
            } else if (pendingPinnedResolveTicks-- > 0) {
                updatePinnedScythePositionFromConfig();
                freezeInPlace();
                return;
            } else {
                releasePinned();
                startRecall();
                return;
            }
        }

        if (recalling) {
            PlayerEntity owner = getReturningOwner();
            if (owner != null) {
                Vec3d toOwner = owner.getEyePos().subtract(getPos());
                double distance = toOwner.length();

                if (distance > 0.1D) {
                    Vec3d recallVelocity = toOwner.normalize().multiply(Math.min(2.0D, distance));
                    setVelocity(recallVelocity);
                    velocityDirty = true;
                }

                if (distance < 1.5D) {
                    ItemStack returningStack = getStack().copy();
                    if (returningStack.isEmpty()) returningStack = stack.copy();

                    boolean placed = false;
                    if (returnHotbarSlot >= 0 && owner.getInventory().getStack(returnHotbarSlot).isEmpty()) {
                        owner.getInventory().setStack(returnHotbarSlot, returningStack);
                        placed = true;
                    } else if (returnHotbarSlot == -2 && owner.getOffHandStack().isEmpty()) {
                        owner.setStackInHand(net.minecraft.util.Hand.OFF_HAND, returningStack);
                        placed = true;
                    }

                    if (!placed && !owner.getInventory().insertStack(returningStack)) {
                        owner.dropItem(returningStack, false);
                    }

                    getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1f, 1f);
                    discard();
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
            return;
        }

        if (inGround) {
            if (recallDelay > 0) recallDelay--;
            else startRecall();
            return;
        }

        spin = (spin + ScytheHurlingConfig.get().throwing.spinDegreesPerTick) % 360f;
        ticksInAir++;
        if (ticksInAir > 100) startRecall();
    }

    private boolean shouldFreezeClientWithoutProjectileTick() {
        return !isReturningRenderState() && (isPinnedRenderState() || isStuckRenderState());
    }

    private void holdPinnedEntity(LivingEntity pinned) {
        if (pinned instanceof ServerPlayerEntity serverPlayer) {
            holdPinnedPlayer(serverPlayer, serverPlayer.getYaw(), serverPlayer.getPitch());
            return;
        }

        float bodyYaw = pinnedBodyYaws.getOrDefault(pinned.getUuid(), yawForWallFace(getStuckFace()));
        Vec3d position = getPinnedRenderPosition(pinned);

        pinned.setNoGravity(false);
        pinned.setVelocity(Vec3d.ZERO);
        pinned.fallDistance = 0.0F;
        pinned.refreshPositionAndAngles(position.x, position.y, position.z, bodyYaw, pinned.getPitch());
        pinned.setYaw(bodyYaw);
        pinned.bodyYaw = bodyYaw;
        pinned.prevBodyYaw = bodyYaw;
        pinned.headYaw = bodyYaw;
        pinned.prevHeadYaw = bodyYaw;
        pinned.setSprinting(false);
        pinned.setSneaking(false);
        pinned.setSwimming(false);
        pinned.setJumping(false);
    }

    private void holdPinnedPlayer(ServerPlayerEntity player, float requestedYaw, float requestedPitch) {
        UUID uuid = player.getUuid();
        float bodyYaw = pinnedBodyYaws.getOrDefault(uuid, yawForWallFace(getStuckFace()));
        float clampedYaw = clampYawAround(requestedYaw, bodyYaw, ScytheHurlingConfig.get().pinning.maximumPinnedHeadTurnDegrees);
        Vec3d position = getPinnedRenderPosition(player);

        player.setNoGravity(false);
        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setSprinting(false);
        player.setSneaking(false);
        player.setSwimming(false);
        player.setJumping(false);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
        player.networkHandler.requestTeleport(position.x, position.y, position.z, clampedYaw, requestedPitch);
    }

    private Vec3d getPinnedRenderPosition(LivingEntity entity) {
        int jitterTicks = pinnedJitterTicks.getOrDefault(entity.getUuid(), 0);
        if (jitterTicks <= 0) return pinnedEntityPosition;

        pinnedJitterTicks.put(entity.getUuid(), jitterTicks - 1);
        double distance = ScytheHurlingConfig.get().escape.breakFreeJitterDistance;
        if (distance <= 0.0D) return pinnedEntityPosition;

        double sign = (jitterTicks % 2 == 0) ? 1.0D : -1.0D;
        Direction face = getStuckFace();
        if (face == Direction.NORTH || face == Direction.SOUTH) {
            return pinnedEntityPosition.add(distance * sign, 0.0D, 0.0D);
        }
        if (face == Direction.EAST || face == Direction.WEST) {
            return pinnedEntityPosition.add(0.0D, 0.0D, distance * sign);
        }
        return pinnedEntityPosition;
    }

    private void tickClientRenderState() {
        if (hasAnchor() && !isReturningRenderState()) {
            snapToAnchor();
        }

        if (isReturningRenderState()) {
            setNoGravity(true);
            setNoClip(true);
            return;
        }

        if (hasPinnedEntities() || getRenderState() == RENDER_STATE_PINNED) {
            updatePinnedScythePositionFromConfig();
            freezeInPlace();
            return;
        }

        if (isStuckRenderState()) {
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
        if (entity == null) return false;
        if (pinnedEntities.contains(entity)) return true;
        return isClientTrackingPinnedEntity(entity);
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
        return (spin + (ScytheHurlingConfig.get().returning.spinDegreesPerTick * tickDelta)) % 360f;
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
        tag.putInt("StuckFace", this.dataTracker.get(STUCK_FACE));
        tag.putFloat("StuckYaw", this.dataTracker.get(STUCK_YAW));
        tag.putFloat("StuckPitch", this.dataTracker.get(STUCK_PITCH));
        tag.putFloat("StuckRoll", this.dataTracker.get(STUCK_ROLL));
        tag.putInt("ReturnSlot", returnHotbarSlot);
        tag.putFloat("Spin", spin);
        tag.putInt("RenderState", getRenderState());
        tag.putInt("PinnedWallHeight", pinnedWallHeight);
        tag.putDouble("PinnedEntityX", pinnedEntityPosition.x);
        tag.putDouble("PinnedEntityY", pinnedEntityPosition.y);
        tag.putDouble("PinnedEntityZ", pinnedEntityPosition.z);
        tag.putDouble("PinnedLoosenOffset", pinnedLoosenOffset);
        Optional<UUID> trackedPinnedUuid = this.dataTracker.get(PINNED_ENTITY_UUID);
        if (trackedPinnedUuid.isPresent()) tag.putUuid("PrimaryPinnedEntity", trackedPinnedUuid.get());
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
        this.dataTracker.set(STUCK_FACE, tag.contains("StuckFace") ? tag.getInt("StuckFace") : Direction.UP.getId());
        this.dataTracker.set(STUCK_YAW, tag.getFloat("StuckYaw"));
        this.dataTracker.set(STUCK_PITCH, tag.getFloat("StuckPitch"));
        this.dataTracker.set(STUCK_ROLL, tag.getFloat("StuckRoll"));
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
        pinnedWallHeight = tag.contains("PinnedWallHeight") ? tag.getInt("PinnedWallHeight") : 2;
        if (tag.contains("PinnedEntityX") && tag.contains("PinnedEntityY") && tag.contains("PinnedEntityZ")) {
            pinnedEntityPosition = new Vec3d(tag.getDouble("PinnedEntityX"), tag.getDouble("PinnedEntityY"), tag.getDouble("PinnedEntityZ"));
        }
        pinnedLoosenOffset = tag.contains("PinnedLoosenOffset") ? tag.getDouble("PinnedLoosenOffset") : 0.0D;
        if (tag.containsUuid("PrimaryPinnedEntity")) {
            this.dataTracker.set(PINNED_ENTITY_UUID, Optional.of(tag.getUuid("PrimaryPinnedEntity")));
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
        if (this.dataTracker.get(PINNED) && !pinnedEntityUuids.isEmpty()) {
            pendingPinnedResolveTicks = 100;
        }
        if (tag.containsUuid("CataclysmOwner")) ownerUuid = tag.getUuid("CataclysmOwner");
        if (tag.contains("StuckPos")) stuckPos = BlockPos.fromLong(tag.getLong("StuckPos"));
        if (inGround || this.dataTracker.get(PINNED)) {
            setAnchoredPosition(getPos());
        }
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
                pinnedBodyYaws.putIfAbsent(living.getUuid(), yawForWallFace(getStuckFace()));
                this.dataTracker.set(PINNED_ENTITY_UUID, Optional.of(living.getUuid()));
                resolvedAny = true;
            }
        }

        return resolvedAny;
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);

        if (HAS_ANCHOR.equals(data) || ANCHOR_X.equals(data) || ANCHOR_Y.equals(data) || ANCHOR_Z.equals(data)) {
            if (hasAnchor() && !isReturningRenderState()) {
                snapToAnchor();
            }
        }

        if (RENDER_STATE.equals(data) || PINNED.equals(data)) {
            int state = getRenderState();
            boolean pinned = this.dataTracker.get(PINNED) || state == RENDER_STATE_PINNED;

            if (state == RENDER_STATE_RETURNING) {
                recalling = true;
                inGround = false;
                clearAnchor();
                setNoGravity(true);
                setNoClip(true);
            } else if (pinned || state == RENDER_STATE_STUCK) {
                inGround = true;
                setNoGravity(true);
                setNoClip(true);
                if (hasAnchor()) snapToAnchor();
            }
        }
    }

    @Override
    public void updateTrackedPosition(double x, double y, double z) {
        if (getWorld().isClient && hasAnchor() && !isReturningRenderState()) {
            snapToAnchor();
            return;
        }
        super.updateTrackedPosition(x, y, z);
    }

    private void setAnchoredPosition(Vec3d position) {
        this.dataTracker.set(HAS_ANCHOR, true);
        this.dataTracker.set(ANCHOR_X, (float) position.x);
        this.dataTracker.set(ANCHOR_Y, (float) position.y);
        this.dataTracker.set(ANCHOR_Z, (float) position.z);
        setPos(position.x, position.y, position.z);
        prevX = position.x;
        prevY = position.y;
        prevZ = position.z;
        velocityDirty = true;
    }

    private void clearAnchor() {
        this.dataTracker.set(HAS_ANCHOR, false);
    }

    private boolean hasAnchor() {
        return this.dataTracker.get(HAS_ANCHOR);
    }

    private Vec3d getAnchor() {
        return new Vec3d(this.dataTracker.get(ANCHOR_X), this.dataTracker.get(ANCHOR_Y), this.dataTracker.get(ANCHOR_Z));
    }

    private void snapToAnchor() {
        Vec3d anchor = getAnchor();
        setPos(anchor.x, anchor.y, anchor.z);
        prevX = anchor.x;
        prevY = anchor.y;
        prevZ = anchor.z;
        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
    }

    private float yawForWallFace(Direction wallFace) {
        return switch (wallFace) {
            case NORTH -> 180.0F;
            case SOUTH -> 0.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> 0.0F;
        };
    }

    private float clampYawAround(float requestedYaw, float centerYaw, float maxDifference) {
        float wrappedDifference = MathHelper.wrapDegrees(requestedYaw - centerYaw);
        float clampedDifference = clamp(wrappedDifference, -maxDifference, maxDifference);
        return centerYaw + clampedDifference;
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

    private static double getAttackDamageFromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 1.0D;

        double additive = 1.0D;
        double multiplyBase = 0.0D;
        double multiplyTotal = 0.0D;

        Multimap<EntityAttribute, EntityAttributeModifier> modifiers = stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
        for (EntityAttributeModifier modifier : modifiers.get(EntityAttributes.GENERIC_ATTACK_DAMAGE)) {
            if (modifier.getOperation() == EntityAttributeModifier.Operation.ADDITION) {
                additive += modifier.getValue();
            } else if (modifier.getOperation() == EntityAttributeModifier.Operation.MULTIPLY_BASE) {
                multiplyBase += modifier.getValue();
            } else if (modifier.getOperation() == EntityAttributeModifier.Operation.MULTIPLY_TOTAL) {
                multiplyTotal += modifier.getValue();
            }
        }

        double value = additive;
        value *= 1.0D + multiplyBase;
        value *= 1.0D + multiplyTotal;
        return Math.max(1.0D, value);
    }
}
