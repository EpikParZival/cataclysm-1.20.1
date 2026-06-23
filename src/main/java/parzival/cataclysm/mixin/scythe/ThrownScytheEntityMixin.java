package parzival.cataclysm.mixin.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.mixin.scythe.accessor.ServerPlayNetworkHandlerAccessor;
import parzival.cataclysm.scythe.PinnedScytheAccess;
import parzival.cataclysm.scythe.ScytheBackSlotHelper;
import parzival.cataclysm.scythe.ScythePinnedPlayerPersistence;
import parzival.cataclysm.scythe.ScythePinning;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

@Mixin(value = ThrownScytheEntity.class, remap = false)
public abstract class ThrownScytheEntityMixin implements PinnedScytheAccess {
    @Shadow @Final private static TrackedData<Boolean> PINNED;
    @Shadow @Final private static TrackedData<Integer> PINNED_ENTITY_ID;
    @Shadow @Final private static TrackedData<Integer> RENDER_STATE;
    @Shadow @Final private static int RENDER_STATE_PINNED;

    @Shadow @Final private List<LivingEntity> pinnedEntities;
    @Shadow @Final private List<UUID> pinnedEntityUuids;
    @Shadow @Final private Map<UUID, Integer> pinnedEscapeJumps;

    @Shadow private boolean recalling;
    @Shadow private int returnHotbarSlot;
    @Shadow private int pendingPinnedResolveTicks;
    @Shadow private double scytheLoosenDistance;
    @Shadow private int breakFreeJitterTicksRemaining;
    @Shadow private Vec3d pinnedEntityPosition;
    @Shadow private int recallRenderTicks;

    @Shadow public abstract boolean hasPinnedEntities();
    @Shadow public abstract Direction getStuckFace();

    @Invoker("holdPinnedEntity")
    protected abstract void cataclysm$invokeHoldPinnedEntity(LivingEntity pinned);

    @Invoker("updatePinnedScythePositionFromConfig")
    protected abstract void cataclysm$invokeUpdatePinnedScythePositionFromConfig();

    @Invoker("freezeInPlace")
    protected abstract void cataclysm$invokeFreezeInPlace();

    @Unique private final Map<UUID, Integer> cataclysm$escapeInputCooldowns = new java.util.HashMap<>();

    @Override
    public void cataclysm$restorePinnedPlayer(ServerPlayerEntity player, Vec3d position) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (player == null || scythe.getWorld().isClient || scythe.isRemoved()) return;

        UUID uuid = player.getUuid();
        if (!pinnedEntities.contains(player)) {
            pinnedEntities.add(player);
        }
        if (!pinnedEntityUuids.contains(uuid)) {
            pinnedEntityUuids.add(uuid);
        }

        pinnedEscapeJumps.putIfAbsent(uuid, 0);
        pinnedEntityPosition = position == null ? player.getPos() : position;
        pendingPinnedResolveTicks = 0;
        breakFreeJitterTicksRemaining = 0;

        DataTracker tracker = scythe.getDataTracker();
        tracker.set(PINNED, true);
        tracker.set(PINNED_ENTITY_ID, player.getId());
        tracker.set(RENDER_STATE, RENDER_STATE_PINNED);

        ScythePinning.registerPinned(player, scythe, pinnedEntityPosition);
        cataclysm$invokeHoldPinnedEntity(player);
        cataclysm$invokeUpdatePinnedScythePositionFromConfig();
        cataclysm$invokeFreezeInPlace();
    }

    @SuppressWarnings("ConstantValue")
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, remap = true)
    private void cataclysm$returnDisabledScytheWithoutDuplicating(CallbackInfo ci) {
        if (!recalling) return;

        ThrownScytheEntity self = (ThrownScytheEntity) (Object) this;
        if (self.getWorld().isClient) return;

        Entity ownerEntity = self.getOwner();
        if (!(ownerEntity instanceof PlayerEntity owner)) return;

        double distance = owner.getEyePos().subtract(self.getPos()).length();
        if (distance >= 1.5D) return;

        ItemStack returningStack = self.getStack().copy();
        if (returningStack.isEmpty()) return;

        if (ScytheBackSlotHelper.isThrownDisabledStack(returningStack)) {
            boolean restoredOriginal = ScytheBackSlotHelper.returnToOriginalThrownSlot(owner, returningStack, returnHotbarSlot);
            if (!restoredOriginal) {
                ScytheBackSlotHelper.clearThrownMarker(returningStack);
                if (!owner.getInventory().insertStack(returningStack)) {
                    owner.dropItem(returningStack, false);
                }
            }

            self.getWorld().playSound(
                    null,
                    owner.getX(),
                    owner.getY(),
                    owner.getZ(),
                    SoundEvents.ITEM_TRIDENT_RETURN,
                    SoundCategory.PLAYERS,
                    1f,
                    1f
            );
            self.discard();
            ci.cancel();
        }
    }

    @Inject(method = "removeDeadPinnedEntities", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$removeDeadButRememberLoggedOutPinnedPlayers(CallbackInfo ci) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) return;

        boolean changed = false;
        for (LivingEntity entity : new ArrayList<>(pinnedEntities)) {
            if (entity == null) continue;

            UUID uuid = entity.getUuid();
            boolean loggedOutPinnedPlayer = entity instanceof ServerPlayerEntity && entity.isRemoved() && entity.getHealth() > 0.0F;
            if (loggedOutPinnedPlayer) {
                ScythePinnedPlayerPersistence.rememberOfflinePin(entity, scythe, pinnedEntityPosition);
                pinnedEntities.remove(entity);
                pinnedEscapeJumps.remove(uuid);
                if (!pinnedEntityUuids.contains(uuid)) {
                    pinnedEntityUuids.add(uuid);
                }
                changed = true;
                continue;
            }

            if (entity.isRemoved() || !entity.isAlive()) {
                ScythePinning.unregisterPinned(entity, scythe);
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

        if (!changed) return;

        if (pinnedEntities.isEmpty() && !pinnedEntityUuids.isEmpty()) {
            pendingPinnedResolveTicks = Math.max(pendingPinnedResolveTicks, 40);
            DataTracker tracker = scythe.getDataTracker();
            tracker.set(PINNED, true);
            tracker.set(PINNED_ENTITY_ID, -1);
            tracker.set(RENDER_STATE, RENDER_STATE_PINNED);
            cataclysm$invokeUpdatePinnedScythePositionFromConfig();
            cataclysm$invokeFreezeInPlace();
        }

        ci.cancel();
    }

    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Ljava/util/List;removeIf(Ljava/util/function/Predicate;)Z"),
            require = 0
    )
    private boolean cataclysm$keepOfflinePinnedUuidsUntilResolved(List<UUID> uuidList, Predicate<? super UUID> filter) {
        if (hasPinnedEntities()) {
            return false;
        }
        return uuidList.removeIf(filter);
    }

    @Inject(method = "startRecall", at = @At("HEAD"), require = 0)
    private void cataclysm$releaseOfflinePinnedPlayersWhenRecalled(CallbackInfo ci) {
        ScythePinnedPlayerPersistence.releaseOfflinePinsForScythe((ThrownScytheEntity) (Object) this);
    }

    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/Vec3d;multiply(D)Lnet/minecraft/util/math/Vec3d;"),
            require = 0
    )
    private Vec3d cataclysm$rampRecallVelocity(Vec3d direction, double requestedSpeed) {
        if (!recalling) {
            return direction.multiply(requestedSpeed);
        }

        double ramp = MathHelper.clamp((recallRenderTicks + 1) / 12.0D, 0.22D, 1.0D);
        double speed = Math.min(requestedSpeed, 0.55D + (1.45D * ramp));
        return direction.multiply(speed);
    }

    @Inject(method = "pinEntity", at = @At("TAIL"), require = 0)
    private void cataclysm$playPinImpactSound(LivingEntity entity, BlockPos wallPos, Direction wallFace, int wallHeight, CallbackInfo ci) {
        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        if (scythe.getWorld().isClient) return;

        scythe.getWorld().playSound(
                null,
                scythe.getX(),
                scythe.getY(),
                scythe.getZ(),
                SoundEvents.ITEM_TRIDENT_HIT_GROUND,
                SoundCategory.PLAYERS,
                0.9F,
                0.65F
        );
        scythe.getWorld().playSound(
                null,
                scythe.getX(),
                scythe.getY(),
                scythe.getZ(),
                SoundEvents.BLOCK_ANVIL_LAND,
                SoundCategory.PLAYERS,
                0.35F,
                1.6F
        );
    }

    @Inject(method = "recordPinnedJumpEscape", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$requireFreshJumpPress(PlayerEntity player, CallbackInfo ci) {
        if (player == null) return;

        UUID uuid = player.getUuid();
        int now = player.age;
        int last = cataclysm$escapeInputCooldowns.getOrDefault(uuid, -20);
        if (now - last < 4) {
            ci.cancel();
            return;
        }

        cataclysm$escapeInputCooldowns.put(uuid, now);
    }

    @Inject(method = "recordPinnedJumpEscape", at = @At("TAIL"), require = 0)
    private void cataclysm$makeBreakoutFeedbackProgressive(PlayerEntity player, CallbackInfo ci) {
        if (player == null) return;

        UUID uuid = player.getUuid();
        int jumps = pinnedEscapeJumps.getOrDefault(uuid, 0);
        if (jumps <= 0) return;

        ScytheHurlingConfig config = ScytheHurlingConfig.get();
        int jumpsToEscape = Math.max(1, config.escape.jumpsToEscape);
        double progress = MathHelper.clamp(jumps / (double) jumpsToEscape, 0.0D, 1.0D);

        scytheLoosenDistance = Math.max(scytheLoosenDistance, progress * progress * 0.55D);
        breakFreeJitterTicksRemaining = Math.max(breakFreeJitterTicksRemaining, 2 + (int) Math.round(progress * 7.0D));

        ThrownScytheEntity scythe = (ThrownScytheEntity) (Object) this;
        cataclysm$invokeUpdatePinnedScythePositionFromConfig();

        if (!scythe.getWorld().isClient && (jumps % 5 == 0 || jumps >= jumpsToEscape)) {
            scythe.getWorld().playSound(
                    null,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    jumps >= jumpsToEscape ? SoundEvents.ENTITY_ITEM_BREAK : SoundEvents.BLOCK_STONE_BREAK,
                    SoundCategory.PLAYERS,
                    jumps >= jumpsToEscape ? 1.0F : 0.75F,
                    jumps >= jumpsToEscape ? 0.7F : 1.15F
            );
        }
    }

    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;refreshPositionAndAngles(DDDFF)V",
                    remap = true
            ),
            require = 0
    )
    private void cataclysm$holdPinnedPositionWithoutLockingPlayerHead(LivingEntity entity, double x, double y, double z, float yaw, float pitch) {
        if (!(entity instanceof PlayerEntity player)) {
            entity.refreshPositionAndAngles(x, y, z, yaw, pitch);
            return;
        }

        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);

        player.refreshPositionAndAngles(x, y, z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;
    }

    @Redirect(
            method = "holdPinnedEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayNetworkHandler;requestTeleport(DDDFF)V",
                    remap = true
            ),
            require = 0
    )
    private void cataclysm$onlyTeleportPinnedPlayerWhenPositionActuallyDrifts(ServerPlayNetworkHandler handler, double x, double y, double z, float yaw, float pitch) {
        ServerPlayerEntity player = ((ServerPlayNetworkHandlerAccessor) handler).cataclysm$getPlayer();
        float clampedYaw = ScythePinning.clampPinnedHeadYaw(player, player.getYaw());
        float clampedPitch = ScythePinning.clampPinnedHeadPitch(player.getPitch());
        float bodyYaw = ScythePinning.getPinnedBodyYaw(player);

        double dx = player.getX() - x;
        double dy = player.getY() - y;
        double dz = player.getZ() - z;
        boolean drifted = (dx * dx) + (dy * dy) + (dz * dz) > 1.0E-4D;

        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.refreshPositionAndAngles(x, y, z, clampedYaw, clampedPitch);
        player.bodyYaw = bodyYaw;
        player.prevBodyYaw = bodyYaw;
        player.headYaw = clampedYaw;
        player.prevHeadYaw = clampedYaw;

        if (drifted) {
            handler.requestTeleport(x, y, z, clampedYaw, clampedPitch);
        }
    }
}
